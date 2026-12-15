package io.github.rycrem.poketeam.core

import io.github.rycrem.poketeam.core.analysis.TypeChartFallback
import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.core.model.LevelMove
import io.github.rycrem.poketeam.core.model.Move
import io.github.rycrem.poketeam.core.model.Species

/** Petit jeu synthétique pour les tests (aucune donnée tirée d'une ROM). */
object TestGame {
    val TYPES = TypeChartFallback.NAMES

    fun species(id: Int, name: String, types: List<Int>, stats: List<Int>, abilities: List<Int> = listOf(1, 2), genderRatio: Int = 31, growth: Int = 3) =
        Species(
            id = id, name = name, types = types, baseStats = stats, abilities = abilities, catchRate = 45, baseExp = 64,
            evYield = List(6) { 0 }, heldItems = listOf(0, 0), genderRatio = genderRatio, hatchCycles = 20, baseFriendship = 70,
            growthRate = growth, eggGroups = listOf(1, 1), machines = listOf(0),
            levelMoves = listOf(LevelMove(1, 1), LevelMove(5, 2), LevelMove(10, 3)),
        )

    fun game(): GameData = GameData(
        profileId = "test", gameName = "Test", gameCode = "TEST",
        types = TYPES, typeChart = TypeChartFallback.build(TYPES), typeChartFromRom = false,
        species = listOf(
            species(0, "-----", listOf(0), List(6) { 0 }),
            species(1, "GRASSY", listOf(12, 3), listOf(45, 49, 49, 45, 65, 65)),
            species(2, "FIERY", listOf(10), listOf(39, 52, 43, 65, 60, 50)),
            species(3, "WATERY", listOf(11), listOf(44, 48, 65, 43, 50, 64)),
            species(4, "ROCKY", listOf(5, 4), listOf(40, 80, 100, 20, 30, 30), genderRatio = 0),
            species(5, "DRAKE", listOf(16, 4), listOf(108, 130, 95, 102, 80, 85), growth = 5),
        ),
        moves = listOf(
            Move(0, "-", 0, 2, 0, 0, 0, 0, 0, 0),
            Move(1, "TACKLE", 0, 0, 35, 95, 35, 0, 0, 0),
            Move(2, "EMBER", 10, 1, 40, 100, 25, 0, 10, 0),
            Move(3, "WATER GUN", 11, 1, 40, 100, 25, 0, 0, 0),
            Move(4, "VINE WHIP", 12, 0, 35, 100, 15, 0, 0, 0),
            Move(5, "EARTHQUAKE", 4, 0, 100, 100, 10, 0, 0, 0),
        ),
        abilities = emptyList(), items = listOf("None", "Potion"), natures = List(25) { "N$it" },
        machines = listOf(5), machineCountTm = 1, locations = listOf("Route"), zones = emptyList(),
        trainers = emptyList(), gymLeaders = emptyList(),
    )
}
