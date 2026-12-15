package io.github.rycrem.poketeam.core

import io.github.rycrem.poketeam.core.analysis.Stats
import io.github.rycrem.poketeam.core.save.Crc16
import org.junit.Assert.assertEquals
import org.junit.Test

class StatsTest {
    @Test
    fun gen4StatFormula() {
        // Exemple classique : Carchacrok niv. 78, nature Rigide (3)
        val base = listOf(108, 130, 95, 102, 80, 85)
        val ivs = listOf(24, 12, 30, 5, 16, 23)
        val evs = listOf(74, 190, 91, 23, 48, 84)
        assertEquals(listOf(289, 278, 193, 171, 135, 171), Stats.allStats(base, ivs, evs, 78, 3))
    }

    @Test
    fun natures() {
        assertEquals(-1, Stats.natureUp(0)) // Hardi
        assertEquals(1, Stats.natureUp(3)); assertEquals(4, Stats.natureDown(3)) // Rigide +Atq −AtqSpé
        assertEquals(3, Stats.natureFor(1, 4))
        assertEquals(13, Stats.natureFor(3, 4)) // Jovial
    }

    @Test
    fun expCurves() {
        assertEquals(1_000_000L, Stats.expForLevel(0, 100))
        assertEquals(1_059_860L, Stats.expForLevel(3, 100))
        assertEquals(800_000L, Stats.expForLevel(4, 100))
        assertEquals(1_250_000L, Stats.expForLevel(5, 100))
        assertEquals(600_000L, Stats.expForLevel(1, 100))
        assertEquals(1_640_000L, Stats.expForLevel(2, 100))
        for (g in 0..5) for (l in listOf(1, 2, 15, 37, 50, 68, 99, 100)) assertEquals(l, Stats.levelForExp(g, Stats.expForLevel(g, l)))
    }

    @Test
    fun hiddenPower() {
        assertEquals("DARK", Stats.HIDDEN_POWER_TYPES[Stats.hiddenPowerIndex(List(6) { 31 })])
        assertEquals(70, Stats.hiddenPowerPower(List(6) { 31 }))
        assertEquals("FIGHTING", Stats.HIDDEN_POWER_TYPES[Stats.hiddenPowerIndex(List(6) { 30 })])
    }

    @Test
    fun crc16Ccitt() {
        assertEquals(0x29B1, Crc16.ccitt("123456789".toByteArray()))
    }
}
