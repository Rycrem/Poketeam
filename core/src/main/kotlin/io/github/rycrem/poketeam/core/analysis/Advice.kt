package io.github.rycrem.poketeam.core.analysis

import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.core.model.Trainer

data class Candidate(val species: Int, val score: Double, val reasons: List<String>, val where: List<String>)

data class MemberNote(val member: TeamMember, val lines: List<String>, val warnings: List<String>)

data class MemberMatchup(val member: TeamMember, val offense: Double, val defense: Double) {
    val score: Double get() = offense - defense * 0.7
}

data class GymAnalysis(
    val leader: Trainer,
    val gymNumber: Int,
    val leaderTypes: List<Int>,
    val matchups: List<MemberMatchup>,
) {
    val recommended: List<MemberMatchup> get() = matchups.sortedByDescending { it.score }.take(3)
}

data class AdviceReport(
    val sharedWeaknesses: List<DefenseRow>,
    val missingCoverage: List<Int>,
    val candidates: List<Candidate>,
    val members: List<MemberNote>,
    val nextGym: GymAnalysis?,
)

object AdviceEngine {
    fun build(
        game: GameData,
        team: List<TeamMember>,
        badgeCount: Int?,
        caught: Set<Int>? = null,
        uncaughtOnly: Boolean = false,
    ): AdviceReport {
        val weak = TeamAnalysis.sharedWeaknesses(game, team)
        val missing = TeamAnalysis.missingCoverage(game, team)
        return AdviceReport(
            sharedWeaknesses = weak,
            missingCoverage = missing,
            candidates = candidates(game, team, weak.map { it.attackType }, missing, caught, uncaughtOnly),
            members = team.map { memberNote(game, it) },
            nextGym = badgeCount?.let { gym(game, team, it) },
        )
    }

    /** Où trouver chaque espèce : espèce → libellés de zones. */
    fun locationsBySpecies(game: GameData): Map<Int, List<String>> {
        val map = HashMap<Int, LinkedHashSet<String>>()
        game.zones.forEach { z -> z.allEncounters.forEach { e -> map.getOrPut(e.species) { LinkedHashSet() }.add(z.name) } }
        return map.mapValues { it.value.toList() }
    }

    fun candidates(
        game: GameData,
        team: List<TeamMember>,
        weakTypes: List<Int>,
        missing: List<Int>,
        caught: Set<Int>?,
        uncaughtOnly: Boolean,
        limit: Int = 12,
    ): List<Candidate> {
        if (weakTypes.isEmpty() && missing.isEmpty()) return emptyList()
        val teamSpecies = team.map { it.species }.toSet()
        val chart = game.typeChart
        return locationsBySpecies(game).mapNotNull { (id, where) ->
            if (id in teamSpecies) return@mapNotNull null
            if (uncaughtOnly && caught != null && id in caught) return@mapNotNull null
            val sp = game.species.getOrNull(id) ?: return@mapNotNull null
            val reasons = ArrayList<String>()
            var score = 0.0
            weakTypes.forEach { t ->
                val m = chart.against(t, sp.types)
                if (m < 1.0) { score += 2; reasons += "résiste à ${game.typeName(t)} (×${fmt(m)})" }
                else if (m > 1.0) score -= 1
            }
            val moveTypes = sp.levelMoves.mapNotNull { game.moves.getOrNull(it.move) }.filter { it.isDamaging }.map { it.type }.toSet()
            missing.forEach { d ->
                when {
                    sp.types.any { chart.multiplier(it, d) > 1.0 } -> { score += 2; reasons += "STAB efficace contre ${game.typeName(d)}" }
                    moveTypes.any { chart.multiplier(it, d) > 1.0 } -> { score += 1; reasons += "apprend une attaque efficace contre ${game.typeName(d)}" }
                }
            }
            if (score <= 0) return@mapNotNull null
            score += sp.bst / 200.0
            Candidate(id, score, reasons, where.take(4))
        }.sortedByDescending { it.score }.take(limit)
    }

    fun memberNote(game: GameData, m: TeamMember): MemberNote {
        val sp = m.speciesData(game)
        val lines = ArrayList<String>()
        val warnings = ArrayList<String>()
        val p = m.pokemon
        if (p != null) {
            val ivTotal = p.ivs.sum()
            lines += "IV : ${p.ivs.joinToString("/")} (total $ivTotal/186)"
            val up = Stats.natureUp(p.nature)
            val down = Stats.natureDown(p.nature)
            val natureLabel = if (up < 0) "neutre" else "+${Stats.STAT_NAMES[up]} −${Stats.STAT_NAMES[down]}"
            lines += "Nature : ${game.natureName(p.nature)} ($natureLabel)"
            val physical = sp.baseStats[1] >= sp.baseStats[4]
            val mainAtk = if (physical) 1 else 4
            when {
                down == mainAtk -> warnings += "La nature baisse ${Stats.STAT_NAMES[mainAtk]}, sa stat offensive principale."
                up == mainAtk || (up == 3 && down != mainAtk) -> lines += "Nature adaptée à ce Pokémon."
            }
            val ab = game.abilities.getOrNull(p.ability)
            if (ab != null) lines += "Talent : ${ab.name} — ${ab.description.replace('\n', ' ')}"
            if (p.ability !in sp.abilities) warnings += "Talent inhabituel pour cette espèce."
            val hp = Stats.HIDDEN_POWER_TYPES[Stats.hiddenPowerIndex(p.ivs)]
            // Les noms de types de la ROM peuvent être traduits : on passe par l'index standard.
            lines += "Puissance Cachée : ${game.typeName(TypeChartFallback.NAMES.indexOf(hp))} (${Stats.hiddenPowerPower(p.ivs)})"
            val weakIvs = p.ivs.withIndex().filter { it.value < 10 && it.index != 0 }.map { Stats.STAT_NAMES[it.index] }
            if (weakIvs.isNotEmpty()) warnings += "IV faibles en ${weakIvs.joinToString(", ")}."
        } else {
            lines += "Talents possibles : ${sp.distinctAbilities.joinToString(" / ") { game.abilityName(it) }}"
        }
        if (m.moves.isNotEmpty() && m.moves.none { game.moves.getOrNull(it)?.let { mv -> mv.isDamaging && mv.type in sp.types } == true }) {
            warnings += "Aucune attaque STAB."
        }
        return MemberNote(m, lines, warnings)
    }

    fun gym(game: GameData, team: List<TeamMember>, badgeCount: Int): GymAnalysis? {
        val leaderId = game.gymLeaders.getOrNull(badgeCount) ?: return null
        val leader = game.trainers.firstOrNull { it.id == leaderId } ?: return null
        val chart = game.typeChart
        val leaderTypes = leader.pokemon.flatMap { game.speciesForm(it.species, it.form).types }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }
        val matchups = team.map { m ->
            val atkTypes = TeamAnalysis.attackTypes(game, m).keys
            val myTypes = m.speciesData(game).types
            var off = 0.0; var def = 0.0
            leader.pokemon.forEach { lp ->
                val lsp = game.speciesForm(lp.species, lp.form)
                off += atkTypes.maxOfOrNull { chart.against(it, lsp.types) } ?: 1.0
                val threats = lp.moves.mapNotNull { game.moves.getOrNull(it) }.filter { it.isDamaging }.map { it.type }
                    .ifEmpty { lsp.types }
                def += threats.maxOf { chart.against(it, myTypes) }
            }
            val n = leader.pokemon.size.coerceAtLeast(1)
            MemberMatchup(m, off / n, def / n)
        }
        return GymAnalysis(leader, badgeCount + 1, leaderTypes, matchups)
    }

    fun fmt(m: Double): String = when (m) {
        0.25 -> "¼"; 0.5 -> "½"; 0.0 -> "0"; 1.0 -> "1"; 2.0 -> "2"; 4.0 -> "4"
        else -> "%.2f".format(m)
    }
}
