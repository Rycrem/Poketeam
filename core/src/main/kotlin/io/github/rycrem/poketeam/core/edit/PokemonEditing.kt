package io.github.rycrem.poketeam.core.edit

import io.github.rycrem.poketeam.core.analysis.Stats
import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.core.model.PokemonData
import io.github.rycrem.poketeam.core.pkm.PidGenerator
import kotlin.random.Random

/** Opérations d'édition indépendantes du format (règles gen 4). */
object PokemonEditing {
    const val MAX_EV_TOTAL = 510
    const val MAX_EV = 255

    fun learnableMoves(game: GameData, species: Int, form: Int = 0): Set<Int> {
        val sp = game.speciesForm(species, form)
        val set = HashSet<Int>()
        sp.levelMoves.forEach { set += it.move }
        sp.machines.forEach { idx -> game.machines.getOrNull(idx)?.let { set += it } }
        // Les pré-évolutions transmettent leurs attaques
        game.species.filter { s -> s.evolutions.any { it.target == sp.baseSpecies } }.forEach { pre ->
            pre.levelMoves.forEach { set += it.move }
        }
        return set
    }

    fun abilitySlot(game: GameData, p: PokemonData): Int {
        val abs = game.speciesForm(p.species, p.form).abilities
        return if (abs.size > 1 && abs[1] != 0 && p.ability == abs[1] && abs[0] != abs[1]) 1 else 0
    }

    fun withLevel(game: GameData, p: PokemonData, level: Int): PokemonData {
        val growth = game.speciesForm(p.species, p.form).growthRate
        val lvl = level.coerceIn(1, 100)
        return p.copy(level = lvl, exp = Stats.expForLevel(growth, lvl))
    }

    /**
     * Change nature / chromatique / créneau de talent. Un nouveau PID est généré si nécessaire,
     * en gardant le genre (selon le taux de genre de l'espèce).
     */
    fun withPidTraits(
        game: GameData,
        p: PokemonData,
        nature: Int = p.nature,
        shiny: Boolean = p.isShiny,
        abilitySlot: Int = abilitySlot(game, p),
        random: Random = Random.Default,
    ): PokemonData {
        val sp = game.speciesForm(p.species, p.form)
        val currentSlot = (p.pid and 1).toInt()
        val needsSlot = sp.abilities.size > 1 && sp.abilities[1] != 0 && sp.abilities[0] != sp.abilities[1]
        val ok = p.nature == nature && p.isShiny == shiny && (!needsSlot || currentSlot == abilitySlot)
        val ability = sp.abilities.getOrElse(if (needsSlot) abilitySlot else 0) { p.ability }
        if (ok) return p.copy(ability = ability)
        val pid = PidGenerator.generate(
            nature = nature,
            gender = p.gender,
            genderRatio = sp.genderRatio,
            abilitySlot = if (needsSlot) abilitySlot else currentSlot,
            shiny = shiny,
            tid = p.tid,
            sid = p.sid,
            random = random,
        )
        return p.copy(pid = pid, ability = ability)
    }

    /** Recalcule genre, niveau, stats de combat (équipe) et remet les PV au maximum. */
    fun normalize(game: GameData, p: PokemonData, inParty: Boolean): PokemonData {
        if (p.species == 0) return p
        val sp = game.speciesForm(p.species, p.form)
        val gender = Stats.genderOf(p.pid, sp.genderRatio)
        val level = Stats.levelForExp(sp.growthRate, p.exp)
        val nick = if (!p.isNicknamed) game.speciesName(p.species) else p.nickname
        var out = p.copy(gender = gender, level = level, nickname = nick)
        if (inParty) {
            val stats = Stats.allStats(sp.baseStats, p.ivs, p.evs, level, p.nature, shedinja = sp.baseStats[0] == 1)
            out = out.copy(storedStats = stats, currentHp = stats[0])
        } else {
            out = out.copy(storedStats = null, currentHp = null)
        }
        return out
    }

    fun maxPp(game: GameData, move: Int, ppUps: Int): Int {
        val base = game.moves.getOrNull(move)?.pp ?: 0
        return base + base * ppUps.coerceIn(0, 3) / 5
    }
}

/** Avertissements non bloquants du mode « légalité ». */
object Legality {
    fun check(game: GameData, p: PokemonData): List<String> {
        if (p.species == 0) return emptyList()
        val sp = game.speciesForm(p.species, p.form)
        val out = ArrayList<String>()
        val learnable = PokemonEditing.learnableMoves(game, p.species, p.form)
        p.moves.filter { it != 0 && it !in learnable }.forEach {
            out += "${game.moveName(it)} n'est pas apprenable par niveau ou CT (peut venir d'un œuf ou d'un tuteur)."
        }
        if (p.moves.all { it == 0 }) out += "Aucune attaque."
        if (p.ability !in sp.abilities) out += "Le talent ${game.abilityName(p.ability)} n'existe pas pour ${sp.displayName}."
        val evTotal = p.evs.sum()
        if (evTotal > PokemonEditing.MAX_EV_TOTAL) out += "Total d'EV de $evTotal (> ${PokemonEditing.MAX_EV_TOTAL})."
        if (p.evs.any { it > PokemonEditing.MAX_EV }) out += "Un EV dépasse ${PokemonEditing.MAX_EV}."
        if (p.ivs.any { it !in 0..31 }) out += "Un IV sort de l'intervalle 0–31."
        if (p.metLevel > 0 && p.level < p.metLevel) out += "Niveau ${p.level} inférieur au niveau de rencontre ${p.metLevel}."
        if (p.ppUps.any { it > 3 }) out += "Plus de 3 PP Plus sur une attaque."
        if (p.heldItem >= game.items.size && game.items.isNotEmpty()) out += "Objet inconnu."
        val dup = p.moves.filter { it != 0 }.groupingBy { it }.eachCount().filter { it.value > 1 }
        if (dup.isNotEmpty()) out += "Attaque en double."
        return out
    }
}
