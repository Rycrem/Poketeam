package io.github.rycrem.poketeam.games.odyssey

import io.github.rycrem.poketeam.core.analysis.TypeChartFallback
import io.github.rycrem.poketeam.core.edit.PokemonEditing
import io.github.rycrem.poketeam.core.edit.SaveVerification
import io.github.rycrem.poketeam.core.game.SaveFormatException
import io.github.rycrem.poketeam.core.io.put16
import io.github.rycrem.poketeam.core.io.put32
import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.core.model.LevelMove
import io.github.rycrem.poketeam.core.model.Move
import io.github.rycrem.poketeam.core.model.Species
import io.github.rycrem.poketeam.core.model.TrainerInfo
import io.github.rycrem.poketeam.core.text.Gen3Charset
import io.github.rycrem.poketeam.games.odyssey.OdysseyLayout as L
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Save synthétique : pas de ROM nécessaire. */
class OdysseySaveTest {
    private val game = GameData(
        profileId = "test", gameName = "Test", gameCode = "BPRE",
        types = TypeChartFallback.NAMES, typeChart = TypeChartFallback.build(TypeChartFallback.NAMES), typeChartFromRom = false,
        species = (0..10).map {
            Species(
                it, "MON$it", listOf(it), listOf(50, 60, 70, 80, 90, 100), listOf(10, 20), 45, 64, List(6) { 0 }, listOf(0, 0), 31, 20, 70, 3,
                listOf(1, 1), emptyList(), levelMoves = listOf(LevelMove(1, 1), LevelMove(7, 2)),
            )
        },
        moves = (0..5).map { Move(it, "MOVE$it", it, 0, 40, 100, 20, 0, 0, 0) },
        abilities = emptyList(), items = List(10) { "ITEM$it" }, natures = List(25) { "N$it" },
        machines = emptyList(), machineCountTm = 0, locations = emptyList(), zones = emptyList(), trainers = emptyList(), gymLeaders = emptyList(),
        // Numéros de Pokédex dans le désordre, comme en gen 3
        dexNumbers = listOf(0, 1, 2, 3, 9, 10, 8, 7, 6, 5, 4),
    )
    private val trainer = TrainerInfo("Nyx", 11502, 58904, 0, 0, 0, 0, 0)

    /** Save vierge : la copie 2 est la plus récente et ses secteurs sont décalés. */
    private fun blankSave(): ByteArray {
        val b = ByteArray(L.SAVE_SIZE) { 0xFF.toByte() }
        for (copy in 0..1) for (i in 0 until L.SECTOR_COUNT) {
            val o = (copy * L.SECTOR_COUNT + i) * L.SECTOR_SIZE
            b.fill(0, o, o + L.SECTOR_SIZE)
            b.put16(o + L.SECTOR_ID, (i + 5 * copy) % L.SECTOR_COUNT)
            b.put32(o + L.SECTOR_SIGNATURE, L.SIGNATURE)
            b.put32(o + L.SECTOR_COUNTER, 7L + copy)
        }
        SaveCopy.find(b, 1)!!.apply {
            player.write(L.NAME, Gen3Charset.encode("Nyx", 8))
            player.put32(L.SECURITY_KEY, 0x12345678)
            world.put32(L.MONEY, 10000L xor 0x12345678)
            updateChecksums()
        }
        return b
    }

    private fun mon(species: Int, level: Int, inParty: Boolean) =
        PokemonEditing.normalize(game, OdysseySaveFormat.newPokemon(species, level, trainer, game, Random(species)), inParty)

    @Test
    fun editsAreReadBack() {
        val bytes = blankSave()
        val loaded = OdysseySaveFormat.parse(bytes, "odyssey.sav", game)
        assertTrue(loaded.integrity.checksumsValid)
        assertEquals("Nyx", loaded.state.trainer.name)
        assertEquals(10000L, loaded.state.trainer.money)
        // La boîte 2 emplacement 21 est à cheval sur deux secteurs
        val straddling = (4 + 50 * 80) / L.SECTOR_DATA != (4 + 51 * 80 - 1) / L.SECTOR_DATA
        assertTrue(straddling)
        val edited = loaded.state.copy(
            trainer = loaded.state.trainer.copy(name = "Aimée", money = 424242, badges = 3, playHours = 12),
            party = listOf(mon(1, 15, true).copy(ppUps = listOf(3, 1, 0, 2), evs = listOf(1, 2, 3, 4, 5, 6)), mon(4, 20, true)),
            boxes = loaded.state.boxes.mapIndexed { b, box -> box.mapIndexed { i, p -> if (b == 1 && i == 20) mon(5, 30, false) else p } },
            caught = setOf(1, 4), seen = setOf(1, 4, 10),
        )
        val out = OdysseySaveFormat.write(loaded, edited, game)
        val reread = OdysseySaveFormat.parse(out, "odyssey.sav", game)
        assertTrue(reread.integrity.checksumsValid)
        assertEquals(emptyList<String>(), SaveVerification.mismatches(edited, reread.state))
        // L'autre copie n'est pas touchée
        assertArrayEquals(bytes.copyOf(L.SECTOR_COUNT * L.SECTOR_SIZE), out.copyOf(L.SECTOR_COUNT * L.SECTOR_SIZE))
        val seen = SaveCopy.latest(out)!!
        val expected = seen.player.read(L.DEX_SEEN, L.DEX_BYTES)
        assertArrayEquals(expected, seen.world.read(L.DEX_SEEN_COPY_1, L.DEX_BYTES))
        assertArrayEquals(expected, seen.world.read(L.DEX_SEEN_COPY_2, L.DEX_BYTES))
    }

    @Test
    fun movingFromBoxToPartyAddsCombatPart() {
        val p = PokemonEditing.normalize(game, mon(5, 30, false), true)
        val b = OdysseyPokemonCodec.encode(p, true, game)
        assertEquals(100, b.size)
        assertEquals(30, b[84].toInt())
        assertEquals(-1, b[85].toInt())
        assertEquals(p.storedStats, OdysseyPokemonCodec.decode(b, game)!!.storedStats)
    }

    @Test
    fun damagedCopyFallsBackToTheOther() {
        val b = blankSave()
        SaveCopy.find(b, 0)!!.apply { player.write(L.NAME, Gen3Charset.encode("Ancien", 8)); updateChecksums() }
        b[L.SECTOR_COUNT * L.SECTOR_SIZE + 0x10] = 0x55
        val loaded = OdysseySaveFormat.parse(b, null, game)
        assertTrue(loaded.integrity.checksumsValid)
        assertEquals("Ancien", loaded.state.trainer.name)
        b[0x10] = 0x55
        assertFalse(OdysseySaveFormat.parse(b, null, game).integrity.checksumsValid)
    }

    @Test
    fun wrongFilesAreRejected() {
        assertThrows(SaveFormatException::class.java) { OdysseySaveFormat.parse(blankSave(), "odyssey.ss1", game) }
        assertThrows(SaveFormatException::class.java) { OdysseySaveFormat.parse(ByteArray(100), "odyssey.sav", game) }
        assertThrows(SaveFormatException::class.java) { OdysseySaveFormat.parse(ByteArray(L.SAVE_SIZE), "odyssey.sav", game) }
    }
}
