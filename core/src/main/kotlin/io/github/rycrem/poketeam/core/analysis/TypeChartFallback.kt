package io.github.rycrem.poketeam.core.analysis

import io.github.rycrem.poketeam.core.model.TypeChart

/**
 * Table gen 6 de secours, utilisée uniquement si l'extraction depuis la ROM échoue
 * (un avertissement est alors affiché).
 */
object TypeChartFallback {
    val NAMES = listOf(
        "NORMAL", "FIGHTING", "FLYING", "POISON", "GROUND", "ROCK", "BUG", "GHOST", "STEEL",
        "FAIRY", "FIRE", "WATER", "GRASS", "ELECTRIC", "PSYCHIC", "ICE", "DRAGON", "DARK",
    )

    private val RULES = mapOf(
        "NORMAL" to Triple(listOf(), listOf("ROCK", "STEEL"), listOf("GHOST")),
        "FIGHTING" to Triple(listOf("NORMAL", "ROCK", "STEEL", "ICE", "DARK"), listOf("FLYING", "POISON", "BUG", "PSYCHIC", "FAIRY"), listOf("GHOST")),
        "FLYING" to Triple(listOf("FIGHTING", "BUG", "GRASS"), listOf("ROCK", "STEEL", "ELECTRIC"), listOf()),
        "POISON" to Triple(listOf("GRASS", "FAIRY"), listOf("POISON", "GROUND", "ROCK", "GHOST"), listOf("STEEL")),
        "GROUND" to Triple(listOf("POISON", "ROCK", "STEEL", "FIRE", "ELECTRIC"), listOf("BUG", "GRASS"), listOf("FLYING")),
        "ROCK" to Triple(listOf("FLYING", "BUG", "FIRE", "ICE"), listOf("FIGHTING", "GROUND", "STEEL"), listOf()),
        "BUG" to Triple(listOf("GRASS", "PSYCHIC", "DARK"), listOf("FIGHTING", "FLYING", "POISON", "GHOST", "STEEL", "FIRE", "FAIRY"), listOf()),
        "GHOST" to Triple(listOf("GHOST", "PSYCHIC"), listOf("DARK"), listOf("NORMAL")),
        "STEEL" to Triple(listOf("ROCK", "ICE", "FAIRY"), listOf("STEEL", "FIRE", "WATER", "ELECTRIC"), listOf()),
        "FIRE" to Triple(listOf("BUG", "STEEL", "GRASS", "ICE"), listOf("ROCK", "FIRE", "WATER", "DRAGON"), listOf()),
        "WATER" to Triple(listOf("GROUND", "ROCK", "FIRE"), listOf("WATER", "GRASS", "DRAGON"), listOf()),
        "GRASS" to Triple(listOf("GROUND", "ROCK", "WATER"), listOf("FLYING", "POISON", "BUG", "STEEL", "FIRE", "GRASS", "DRAGON"), listOf()),
        "ELECTRIC" to Triple(listOf("FLYING", "WATER"), listOf("GRASS", "ELECTRIC", "DRAGON"), listOf("GROUND")),
        "PSYCHIC" to Triple(listOf("FIGHTING", "POISON"), listOf("STEEL", "PSYCHIC"), listOf("DARK")),
        "ICE" to Triple(listOf("FLYING", "GROUND", "GRASS", "DRAGON"), listOf("STEEL", "FIRE", "WATER", "ICE"), listOf()),
        "DRAGON" to Triple(listOf("DRAGON"), listOf("STEEL"), listOf("FAIRY")),
        "DARK" to Triple(listOf("GHOST", "PSYCHIC"), listOf("FIGHTING", "DARK", "FAIRY"), listOf()),
        "FAIRY" to Triple(listOf("FIGHTING", "DRAGON", "DARK"), listOf("POISON", "STEEL", "FIRE"), listOf()),
    )

    /**
     * Construit la table dans l'ordre des types de la ROM ([romTypeNames]). Les noms sont
     * comparés sans tenir compte de la casse ; à défaut, l'ordre de Renegade Platinum est supposé.
     */
    fun build(romTypeNames: List<String>): TypeChart {
        val upper = romTypeNames.map { it.uppercase().trim() }
        val byName = NAMES.all { it in upper }
        val index: (String) -> Int = if (byName) { n -> upper.indexOf(n) } else { n -> NAMES.indexOf(n) }
        val size = if (byName) upper.size else NAMES.size
        val cells = MutableList(size * size) { 10 }
        RULES.forEach { (atk, r) ->
            val a = index(atk)
            r.first.forEach { cells[a * size + index(it)] = 20 }
            r.second.forEach { cells[a * size + index(it)] = 5 }
            r.third.forEach { cells[a * size + index(it)] = 0 }
        }
        return TypeChart(size, cells)
    }
}
