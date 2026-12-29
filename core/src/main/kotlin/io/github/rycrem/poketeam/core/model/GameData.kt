package io.github.rycrem.poketeam.core.model

import kotlinx.serialization.Serializable

/**
 * Modèle de données commun, indépendant du jeu. Tout est extrait de la ROM de l'utilisateur ;
 * l'UI ne dépend que de ce modèle.
 */
@Serializable
data class GameData(
    val formatVersion: Int = FORMAT_VERSION,
    val profileId: String,
    val gameName: String,
    val gameCode: String,
    val types: List<String>,
    val typeChart: TypeChart,
    /** false si la table des types n'a pas pu être extraite (table gen 6 de secours). */
    val typeChartFromRom: Boolean,
    /** Index = numéro d'espèce (0 = vide). */
    val species: List<Species>,
    /** Formes alternatives (Deoxys Attaque…), référencées par [Species.forms]. */
    val forms: List<Species> = emptyList(),
    val moves: List<Move>,
    val abilities: List<Ability>,
    val items: List<String>,
    val natures: List<String>,
    /** Attaques des CT puis des CS (ids d'attaques), dans l'ordre de la ROM. */
    val machines: List<Int>,
    val machineCountTm: Int,
    val locations: List<String>,
    val zones: List<Zone>,
    val trainers: List<Trainer>,
    /** Ids des dresseurs « Leader », premier combat de chaque champion, dans l'ordre de progression. */
    val gymLeaders: List<Int>,
    val iconColumns: Int = 32,
    val iconSize: Int = 32,
    val hasIcons: Boolean = false,
    val warnings: List<String> = emptyList(),
    /** Numéro de Pokédex de chaque espèce, si différent de son index (gen 3) ; vide sinon. */
    val dexNumbers: List<Int> = emptyList(),
) {
    val speciesCount: Int get() = species.size

    fun speciesName(id: Int): String = species.getOrNull(id)?.name ?: "#$id"
    fun moveName(id: Int): String = if (id == 0) "—" else moves.getOrNull(id)?.name ?: "#$id"
    fun abilityName(id: Int): String = abilities.getOrNull(id)?.name ?: "#$id"
    fun itemName(id: Int): String = if (id == 0) "—" else items.getOrNull(id) ?: "#$id"
    fun typeName(id: Int): String = types.getOrNull(id) ?: "?"
    fun natureName(id: Int): String = natures.getOrNull(id) ?: "#$id"
    fun locationName(id: Int): String = locations.getOrNull(id) ?: "#$id"

    /** Espèce ou forme alternative correspondant au couple (espèce, forme). */
    fun speciesForm(species: Int, form: Int): Species {
        val base = this.species.getOrNull(species) ?: return this.species[0]
        if (form == 0) return base
        val idx = base.forms.getOrNull(form - 1) ?: return base
        return forms.getOrNull(idx) ?: base
    }

    companion object { const val FORMAT_VERSION = 1 }
}

@Serializable
data class TypeChart(val size: Int, val cells: List<Int>) {
    /** Multiplicateur ×10 : 0, 5, 10 ou 20. */
    fun factor(attack: Int, defend: Int): Int =
        if (attack !in 0 until size || defend !in 0 until size) 10 else cells[attack * size + defend]

    fun multiplier(attack: Int, defend: Int): Double = factor(attack, defend) / 10.0

    fun against(attack: Int, defTypes: List<Int>): Double =
        defTypes.distinct().fold(1.0) { acc, t -> acc * multiplier(attack, t) }

    companion object {
        fun neutral(size: Int) = TypeChart(size, List(size * size) { 10 })
    }
}

@Serializable
data class Species(
    val id: Int,
    val name: String,
    val types: List<Int>,
    /** PV, Atq, Déf, Vit, AtqSpé, DéfSpé. */
    val baseStats: List<Int>,
    val abilities: List<Int>,
    val catchRate: Int,
    val baseExp: Int,
    val evYield: List<Int>,
    val heldItems: List<Int>,
    val genderRatio: Int,
    val hatchCycles: Int,
    val baseFriendship: Int,
    val growthRate: Int,
    val eggGroups: List<Int>,
    /** Index (0 = CT01) des machines compatibles. */
    val machines: List<Int>,
    val evolutions: List<Evolution> = emptyList(),
    val levelMoves: List<LevelMove> = emptyList(),
    /** Index dans [GameData.forms] des formes 1, 2… */
    val forms: List<Int> = emptyList(),
    val baseSpecies: Int = id,
    val form: Int = 0,
    val formName: String? = null,
) {
    val bst: Int get() = baseStats.sum()
    val displayName: String get() = if (formName != null) "$name ($formName)" else name
    val distinctAbilities: List<Int> get() = abilities.filter { it != 0 }.distinct()
}

@Serializable
data class Evolution(val method: Int, val param: Int, val target: Int)

@Serializable
data class LevelMove(val level: Int, val move: Int)

@Serializable
data class Move(
    val id: Int,
    val name: String,
    val type: Int,
    /** 0 physique, 1 spéciale, 2 statut. */
    val category: Int,
    val power: Int,
    val accuracy: Int,
    val pp: Int,
    val priority: Int,
    val effectChance: Int,
    val effect: Int,
) {
    val isDamaging: Boolean get() = category != 2 && power > 0
}

@Serializable
data class Ability(val id: Int, val name: String, val description: String)

@Serializable
data class Zone(val locationId: Int, val name: String, val subZones: List<SubZone>) {
    val allEncounters: List<Encounter> get() = subZones.flatMap { it.encounters }
}

@Serializable
data class SubZone(val encounterId: Int, val label: String, val encounters: List<Encounter>)

@Serializable
data class Encounter(
    val species: Int,
    val minLevel: Int,
    val maxLevel: Int,
    val method: EncounterMethod,
    val rate: Int,
)

@Serializable
enum class EncounterMethod(val label: String) {
    GRASS("Herbes"), SWARM("Essaim"), DAY("Jour"), NIGHT("Nuit"), RADAR("Poké Radar"),
    GBA_RUBY("Rubis (GBA)"), GBA_SAPPHIRE("Saphir (GBA)"), GBA_EMERALD("Émeraude (GBA)"),
    GBA_FIRERED("Rouge Feu (GBA)"), GBA_LEAFGREEN("Vert Feuille (GBA)"),
    SURF("Surf"), OLD_ROD("Canne"), GOOD_ROD("Super Canne"), SUPER_ROD("Méga Canne"), ROCK_SMASH("Éclate-Roc"),
}

@Serializable
data class Trainer(
    val id: Int,
    val name: String,
    val trainerClass: Int,
    val className: String,
    val double: Boolean,
    val items: List<Int>,
    val pokemon: List<TrainerPokemon>,
) {
    val maxLevel: Int get() = pokemon.maxOfOrNull { it.level } ?: 0
}

@Serializable
data class TrainerPokemon(
    val species: Int,
    val form: Int,
    val level: Int,
    /** IV « difficulté » 0–255 → IV = valeur × 31 / 255. */
    val difficulty: Int,
    val item: Int,
    val moves: List<Int>,
) {
    val iv: Int get() = difficulty * 31 / 255
}
