package io.github.rycrem.poketeam.games.odyssey

import io.github.rycrem.poketeam.core.analysis.Stats
import io.github.rycrem.poketeam.core.game.ExtractionResult
import io.github.rycrem.poketeam.core.game.GameRegistry
import io.github.rycrem.poketeam.core.game.LoadedSave
import io.github.rycrem.poketeam.core.io.FileChannelSource
import io.github.rycrem.poketeam.core.io.GameRom
import io.github.rycrem.poketeam.core.model.GameData
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

/** Tests sur la vraie ROM française / une vraie save, ignorés si ODYSSEY_ROM (et ODYSSEY_SAV) ne sont pas définies. */
class RealRomIntegrationTest {
    companion object {
        private var result: ExtractionResult? = null

        @BeforeClass @JvmStatic
        fun load() {
            val path = System.getenv("ODYSSEY_ROM")?.takeIf { it.isNotBlank() } ?: return
            GameRom.open(FileChannelSource.open(File(path))).use { rom ->
                val profile = GameRegistry.detect(rom) ?: error("ROM non reconnue")
                result = profile.extract(rom)
            }
        }
    }

    private fun g(): GameData { assumeTrue("ODYSSEY_ROM non définie", result != null); return result!!.data }

    private fun save(): Pair<ByteArray, LoadedSave> {
        val path = System.getenv("ODYSSEY_SAV")?.takeIf { it.isNotBlank() }
        assumeTrue("ODYSSEY_SAV non définie", path != null)
        val bytes = File(path!!).readBytes()
        return bytes to OdysseySaveFormat.parse(bytes, File(path).name, g())
    }

    @Test
    fun everythingIsExtracted() {
        val g = g()
        assertEquals("odyssey", g.profileId)
        assertEquals(emptyList<String>(), g.warnings)
        assertTrue(g.typeChartFromRom)
        assertTrue(result!!.icons!!.pixels.any { it != 0 })
        assertEquals("Éther", g.types[9])
        assertEquals(0, g.typeChart.factor(0, 7)) // Normal contre Spectre
        assertEquals(5, g.typeChart.factor(4, 9)) // propre à Odyssey : Sol peu efficace contre Éther
        assertEquals("Rigide", g.natures[3])
        assertTrue(g.species.all { s -> s.types.all { it < g.types.size } && s.levelMoves.all { it.move in g.moves.indices } && s.evolutions.all { it.target in g.species.indices } })
        assertTrue(g.moves.all { it.category in 0..2 && it.type in g.types.indices })
        assertTrue(g.machines.all { it in 1 until g.moves.size })
        assertTrue(g.trainers.all { t -> t.pokemon.all { it.species in g.species.indices && it.level in 1..100 && it.item in g.items.indices && it.moves.all { m -> m in g.moves.indices } } })
        assertEquals((1 until g.species.size).toSet(), g.dexNumbers.drop(1).toSet())
    }

    @Test
    fun knownPokemonAndZone() {
        val g = g()
        val pikachu = g.species[25]
        assertEquals("Pikachu", pikachu.name)
        assertEquals("Électr", g.typeName(pikachu.types.single()))
        assertEquals(listOf("Raichu"), pikachu.evolutions.map { g.speciesName(it.target) })
        val first = g.zones.first { it.name == "Première Strate" }
        assertTrue(first.allEncounters.any { g.speciesName(it.species) == "Nirondelle" })
        val general = g.trainers.first { it.id == 57 }
        assertEquals("Aimée", general.name)
        assertEquals(6, general.pokemon.size)
    }

    @Test
    fun saveStatsMatchFormulas() {
        val (_, s) = save()
        assertTrue(s.integrity.checksumsValid)
        assertTrue(s.state.party.isNotEmpty())
        s.state.party.forEach { p ->
            val sp = g().species[p.species]
            assertEquals(sp.name, Stats.allStats(sp.baseStats, p.ivs, p.evs, p.level, p.nature, sp.baseStats[0] == 1), p.storedStats)
            assertEquals(p.level, Stats.levelForExp(sp.growthRate, p.exp))
        }
        assertTrue(s.state.party.all { it.species in s.state.caught && it.species in s.state.seen })
    }

    @Test
    fun saveUnchangedRewriteIsIdentical() {
        val (bytes, s) = save()
        assertArrayEquals(bytes, OdysseySaveFormat.write(s, s.state, g()))
        s.state.party.forEach { assertArrayEquals(it.raw!!.bytes(), OdysseyPokemonCodec.encode(it, true, g())) }
    }
}
