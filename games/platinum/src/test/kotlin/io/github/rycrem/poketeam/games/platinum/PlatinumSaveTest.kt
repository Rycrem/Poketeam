package io.github.rycrem.poketeam.games.platinum

import io.github.rycrem.poketeam.core.edit.PokemonEditing
import io.github.rycrem.poketeam.core.game.SaveFormatException
import io.github.rycrem.poketeam.core.io.u16
import io.github.rycrem.poketeam.games.platinum.PlatinumLayout as L
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlatinumSaveTest {
    private val game = SyntheticSave.game()
    private val bytes = SyntheticSave.build(game)

    @Test
    fun parsesTrainerPartyBoxesAndDex() {
        val s = PlatinumSaveFormat.parse(bytes, "game.sav", game)
        assertTrue(s.integrity.details.joinToString(), s.integrity.checksumsValid)
        assertEquals("Lucas", s.state.trainer.name)
        assertEquals(3000L, s.state.trainer.money)
        assertEquals(2, s.state.trainer.badgeCount)
        assertEquals(listOf(1, 2), s.state.party.map { it.species })
        assertEquals(15, s.state.party[0].level)
        assertEquals(3, s.state.boxes[0][5]!!.species)
        assertEquals(setOf(1, 2), s.state.caught)
        assertEquals(setOf(1, 2, 3), s.state.seen)
    }

    @Test
    fun picksMostRecentCopyPerBlock() {
        val b = bytes.copyOf()
        assertEquals(0, PlatinumSaveFormat.pick(b, PlatinumSaveFormat::general).start) // compteur 10 > 9
        assertEquals(L.COPY_OFFSET + L.STORAGE_OFFSET, PlatinumSaveFormat.pick(b, PlatinumSaveFormat::storage).start) // 5 > 4
    }

    @Test
    fun unchangedWriteIsByteIdentical() {
        val s = PlatinumSaveFormat.parse(bytes, "game.sav", game)
        val out = PlatinumSaveFormat.write(s, s.state, game)
        assertArrayEquals(bytes, out)
    }

    @Test
    fun editsSurviveRoundTrip() {
        val s = PlatinumSaveFormat.parse(bytes, "game.sav", game)
        val p0 = s.state.party[0]
        var edited = p0.copy(ivs = List(6) { 31 }, moves = listOf(2, 3, 0, 0))
        edited = PokemonEditing.withPidTraits(game, edited, nature = 17, random = Random(9))
        edited = PokemonEditing.normalize(game, edited, true)
        val boxMon = s.state.boxes[0][5]!!.copy(evs = listOf(10, 20, 30, 40, 50, 60))
        val newState = s.state.copy(
            trainer = s.state.trainer.copy(money = 123456, name = "Dawn"),
            party = listOf(edited, s.state.party[1]),
            boxes = s.state.boxes.mapIndexed { b, box -> box.mapIndexed { i, p -> if (b == 0 && i == 5) boxMon else p } },
            caught = s.state.caught + 7,
        )
        val out = PlatinumSaveFormat.write(s, newState, game)
        val re = PlatinumSaveFormat.parse(out, "game.sav", game)
        assertTrue(re.integrity.checksumsValid)
        assertEquals(123456L, re.state.trainer.money)
        assertEquals("Dawn", re.state.trainer.name)
        assertEquals(List(6) { 31 }, re.state.party[0].ivs)
        assertEquals(listOf(2, 3, 0, 0), re.state.party[0].moves)
        assertEquals(17, re.state.party[0].nature)
        assertEquals(edited.storedStats, re.state.party[0].storedStats)
        assertEquals(listOf(10, 20, 30, 40, 50, 60), re.state.boxes[0][5]!!.evs)
        assertTrue(7 in re.state.caught)
        // L'autre copie (la plus ancienne) n'est pas touchée
        assertArrayEquals(bytes.copyOfRange(L.COPY_OFFSET, L.COPY_OFFSET + L.GENERAL_SIZE), out.copyOfRange(L.COPY_OFFSET, L.COPY_OFFSET + L.GENERAL_SIZE))
        // Le compteur de sauvegarde n'est pas modifié
        val g = PlatinumSaveFormat.general(0)
        assertEquals(g.counter(bytes), g.counter(out))
    }

    @Test
    fun dsvFooterIsKept() {
        val footer = ByteArray(122) { (it * 7).toByte() }
        val dsv = bytes + footer
        val s = PlatinumSaveFormat.parse(dsv, "game.dsv", game)
        val out = PlatinumSaveFormat.write(s, s.state.copy(trainer = s.state.trainer.copy(money = 1)), game)
        assertEquals(dsv.size, out.size)
        assertArrayEquals(footer, out.copyOfRange(L.SAVE_SIZE, out.size))
    }

    @Test
    fun rejectsEmulatorStates() {
        for (name in listOf("game.ml1", "game.ml", "x.dss")) {
            try { PlatinumSaveFormat.parse(bytes, name, game); throw AssertionError(name) } catch (_: SaveFormatException) {}
        }
        try { PlatinumSaveFormat.parse(ByteArray(1000), "x.sav", game); throw AssertionError() } catch (_: SaveFormatException) {}
    }

    @Test
    fun corruptedChecksumBlocksWriting() {
        val b = bytes.copyOf()
        // Corrompre les deux copies du bloc général
        b[0x200] = (b[0x200] + 1).toByte()
        b[L.COPY_OFFSET + 0x200] = (b[L.COPY_OFFSET + 0x200] + 1).toByte()
        val s = PlatinumSaveFormat.parse(b, "game.sav", game)
        assertFalse(s.integrity.checksumsValid)
        try { PlatinumSaveFormat.write(s, s.state, game); throw AssertionError() } catch (_: IllegalStateException) {}
    }

    @Test
    fun fallsBackToValidOlderCopy() {
        val b = bytes.copyOf()
        b[0x200] = (b[0x200] + 1).toByte() // la copie la plus récente est abîmée
        val s = PlatinumSaveFormat.parse(b, "game.sav", game)
        assertTrue(s.integrity.checksumsValid)
        assertEquals(L.COPY_OFFSET, PlatinumSaveFormat.pick(b, PlatinumSaveFormat::general).start)
        assertEquals(b.u16(L.COPY_OFFSET + L.G_TID), s.state.trainer.tid)
    }
}
