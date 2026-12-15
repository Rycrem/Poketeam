package io.github.rycrem.poketeam.core.analysis

import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.core.model.PokemonData
import io.github.rycrem.poketeam.core.model.Species
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** Membre d'équipe : importé de la save ([pokemon] non nul) ou saisi à la main. */
@Serializable
data class TeamMember(
    val species: Int,
    val form: Int = 0,
    val moves: List<Int> = emptyList(),
    val level: Int = 0,
    val nickname: String? = null,
    @Transient val pokemon: PokemonData? = null,
) {
    fun speciesData(game: GameData): Species = game.speciesForm(species, form)
    fun label(game: GameData): String = nickname?.takeIf { it.isNotBlank() } ?: game.speciesName(species)

    companion object {
        fun from(p: PokemonData) = TeamMember(p.species, p.form, p.moves.filter { it != 0 }, p.level, p.nickname, p)
    }
}

data class DefenseRow(val attackType: Int, val multipliers: List<Double>) {
    val weak: Int get() = multipliers.count { it > 1.0 }
    val resist: Int get() = multipliers.count { it > 0.0 && it < 1.0 }
    val immune: Int get() = multipliers.count { it == 0.0 }
}

data class CoverageRow(val defendType: Int, val best: Double, val sources: List<String>)

object TeamAnalysis {
    /** Types réellement utilisés (on écarte « ??? » des ROM sans type Fée). */
    fun usableTypes(game: GameData): List<Int> =
        game.types.indices.filter { game.types[it].trim() != "???" && game.types[it].isNotBlank() }

    fun defense(game: GameData, team: List<TeamMember>): List<DefenseRow> =
        usableTypes(game).map { atk ->
            DefenseRow(atk, team.map { game.typeChart.against(atk, it.speciesData(game).types) })
        }

    /** Types d'attaque offensifs d'un membre : ses attaques offensives, ou à défaut ses types (STAB). */
    fun attackTypes(game: GameData, member: TeamMember): Map<Int, String> {
        val result = LinkedHashMap<Int, String>()
        member.moves.mapNotNull { game.moves.getOrNull(it) }.filter { it.isDamaging }.forEach {
            result.putIfAbsent(it.type, "${member.label(game)} · ${it.name}")
        }
        if (member.moves.isEmpty()) member.speciesData(game).types.forEach {
            result.putIfAbsent(it, "${member.label(game)} · STAB")
        }
        return result
    }

    fun coverage(game: GameData, team: List<TeamMember>): List<CoverageRow> {
        val sources = team.flatMap { attackTypes(game, it).entries }
        return usableTypes(game).map { def ->
            val best = sources.maxOfOrNull { game.typeChart.multiplier(it.key, def) } ?: 0.0
            CoverageRow(def, best, sources.filter { game.typeChart.multiplier(it.key, def) == best && best > 1.0 }.map { it.value })
        }
    }

    /** Faiblesses partagées : au moins 2 membres faibles et plus de faibles que de résistants. */
    fun sharedWeaknesses(game: GameData, team: List<TeamMember>): List<DefenseRow> =
        defense(game, team).filter { it.weak >= 2 && it.weak > it.resist + it.immune }.sortedByDescending { it.weak }

    fun missingCoverage(game: GameData, team: List<TeamMember>): List<Int> =
        coverage(game, team).filter { it.best <= 1.0 }.map { it.defendType }
}
