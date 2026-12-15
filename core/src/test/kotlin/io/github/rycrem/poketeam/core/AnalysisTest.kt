package io.github.rycrem.poketeam.core

import io.github.rycrem.poketeam.core.analysis.TeamAnalysis
import io.github.rycrem.poketeam.core.analysis.TeamMember
import io.github.rycrem.poketeam.core.edit.BoxOperationException
import io.github.rycrem.poketeam.core.edit.BoxOperations
import io.github.rycrem.poketeam.core.edit.Legality
import io.github.rycrem.poketeam.core.edit.SaveEditSession
import io.github.rycrem.poketeam.core.edit.Slot
import io.github.rycrem.poketeam.core.model.PokemonData
import io.github.rycrem.poketeam.core.model.SaveState
import io.github.rycrem.poketeam.core.model.TrainerInfo
import io.github.rycrem.poketeam.core.nds.Blz
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisTest {
    private val game = TestGame.game()

    @Test
    fun defensiveTable() {
        val team = listOf(TeamMember(1), TeamMember(2), TeamMember(4))
        val rows = TeamAnalysis.defense(game, team)
        val fire = rows.first { it.attackType == 10 }
        assertEquals(1, fire.weak) // Plante/Poison faible ; Feu et Roche/Sol résistent
        assertEquals(2, fire.resist)
        val electric = rows.first { it.attackType == 13 }
        assertEquals(1, electric.immune)
        val water = rows.first { it.attackType == 11 }
        assertEquals(listOf(0.5, 2.0, 4.0), water.multipliers)
    }

    @Test
    fun coverageUsesMoves() {
        val team = listOf(TeamMember(2, moves = listOf(2)), TeamMember(3, moves = listOf(3)))
        val cov = TeamAnalysis.coverage(game, team).associateBy { it.defendType }
        assertEquals(2.0, cov[12]!!.best, 0.0) // Feu bat Plante
        assertEquals(2.0, cov[5]!!.best, 0.0) // Eau bat Roche
        assertTrue(TeamAnalysis.missingCoverage(game, team).contains(16))
    }

    @Test
    fun legalityWarnings() {
        val p = PokemonData(pid = 1, species = 1, ability = 9, moves = listOf(1, 3, 0, 0), evs = listOf(255, 255, 10, 0, 0, 0), level = 5, metLevel = 10)
        val w = Legality.check(game, p)
        assertTrue(w.any { "talent" in it.lowercase() })
        assertTrue(w.any { "EV" in it })
        assertTrue(w.any { "rencontre" in it })
    }

    @Test
    fun boxOperationsKeepPartyBounds() {
        val mon = PokemonData(pid = 1, species = 1)
        val state = SaveState(TrainerInfo("A", 1, 2, 0, 0, 0, 0, 0), listOf(mon), List(2) { List<PokemonData?>(30) { null } }, emptySet(), emptySet())
        val norm = { p: PokemonData, _: Boolean -> p }
        try { BoxOperations.move(state, Slot.party(0), Slot(0, 0), norm); throw AssertionError() } catch (_: BoxOperationException) {}
        val s2 = BoxOperations.copy(state, Slot.party(0), Slot(0, 3), norm)
        assertEquals(mon, s2.boxes[0][3])
        val s3 = BoxOperations.move(s2, Slot(0, 3), Slot.party(1), norm)
        assertEquals(2, s3.party.size)
        val session = SaveEditSession(state)
        session.apply { s3 }
        session.undo()
        assertEquals(state, session.current)
        session.redo()
        assertEquals(s3, session.current)
    }

    @Test
    fun blzLiteralsAndBackReference() {
        // "ABC" × 6, compressé à la main : 3 littéraux (lus depuis la fin) puis une copie de 15 octets à distance 3.
        val pak = byteArrayOf(0x00, 0xC0.toByte(), 'A'.code.toByte(), 'B'.code.toByte(), 'C'.code.toByte(), 0x10)
        val hdr = 8
        val encLen = pak.size + hdr
        val data = ByteArray(encLen)
        System.arraycopy(pak, 0, data, 0, pak.size)
        data[6] = encLen.toByte(); data[9] = hdr.toByte()
        data[10] = 4 // octets gagnés : 18 - 14
        val out = Blz.decompress(data)
        assertArrayEquals("ABCABCABCABCABCABC".toByteArray(), out)
    }
}
