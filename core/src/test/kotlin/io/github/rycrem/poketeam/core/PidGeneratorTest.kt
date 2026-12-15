package io.github.rycrem.poketeam.core

import io.github.rycrem.poketeam.core.analysis.Stats
import io.github.rycrem.poketeam.core.edit.PokemonEditing
import io.github.rycrem.poketeam.core.model.PokemonData
import io.github.rycrem.poketeam.core.pkm.PidGenerator
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class PidGeneratorTest {
    @Test
    fun generatesRequestedTraits() {
        val rnd = Random(42)
        val tid = 12345; val sid = 54321
        for (nature in 0 until 25) for (gender in 0..1) for (slot in 0..1) for (shiny in listOf(false, true)) {
            val ratio = 127
            val pid = PidGenerator.generate(nature, gender, ratio, slot, shiny, tid, sid, rnd)
            assertEquals(nature, (pid % 25).toInt())
            assertEquals(gender, Stats.genderOf(pid, ratio))
            assertEquals(slot, (pid and 1).toInt())
            assertEquals(shiny, PokemonData.isShiny(pid, tid, sid))
        }
    }

    @Test
    fun genderlessAndFixedRatios() {
        val rnd = Random(7)
        for (ratio in listOf(0, 254, 255)) {
            val pid = PidGenerator.generate(10, 0, ratio, 1, true, 1, 2, rnd)
            assertEquals(10, (pid % 25).toInt())
            assertEquals(true, PokemonData.isShiny(pid, 1, 2))
        }
    }

    @Test
    fun editingKeepsGenderAndChangesNature() {
        val game = TestGame.game()
        val p = PokemonData(pid = 0x12345678L, species = 1, ability = 1, tid = 100, sid = 200, gender = Stats.genderOf(0x12345678L, 31))
        val edited = PokemonEditing.withPidTraits(game, p, nature = 7, shiny = true, abilitySlot = 1, random = Random(1))
        assertEquals(7, edited.nature)
        assertEquals(true, edited.isShiny)
        assertEquals(p.gender, Stats.genderOf(edited.pid, 31))
        assertEquals(1, (edited.pid and 1).toInt())
        assertEquals(2, edited.ability)
    }
}
