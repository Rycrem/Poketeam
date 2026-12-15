package io.github.rycrem.poketeam.games.platinum

import io.github.rycrem.poketeam.core.analysis.Stats
import io.github.rycrem.poketeam.core.edit.PokemonEditing
import io.github.rycrem.poketeam.core.game.GameRegistry
import io.github.rycrem.poketeam.core.io.FileChannelSource
import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.core.nds.NdsRom
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * Tests sur une vraie ROM / save. Ignorés si POKE_ROM (et POKE_SAV pour la save) ne sont pas définies :
 * ils ne tournent qu'en local, la ROM n'étant jamais dans le dépôt.
 */
class RealRomIntegrationTest {
    companion object {
        private var game: GameData? = null

        @BeforeClass @JvmStatic
        fun load() {
            val path = System.getenv("POKE_ROM")?.takeIf { it.isNotBlank() } ?: return
            NdsRom(FileChannelSource.open(File(path))).use { rom ->
                val profile = GameRegistry.detect(rom) ?: error("ROM non reconnue")
                game = profile.extract(rom).data
            }
        }

        private fun savePath(): String? = System.getenv("POKE_SAV")?.takeIf { it.isNotBlank() }
    }

    private fun g(): GameData { assumeTrue("POKE_ROM non définie", game != null); return game!! }

    @Test
    fun type9IsFairy() {
        assertEquals("FAIRY", g().types[9].uppercase())
        assertTrue("table des types extraite de la ROM", g().typeChartFromRom)
    }

    @Test
    fun bulbasaurAbilities() {
        val bulba = g().species[1]
        val names = bulba.distinctAbilities.map { g().abilityName(it) }.toSet()
        assertEquals(setOf("Chlorophyll", "Overgrow"), names)
    }

    @Test
    fun roarkFirstTeam() {
        val game = g()
        val roark = game.trainers.first { it.id == game.gymLeaders.first() }
        assertEquals("Roark", roark.name)
        val names = roark.pokemon.map { game.speciesName(it.species).uppercase() }.toSet()
        assertEquals(setOf("NOSEPASS", "BONSLY", "GEODUDE", "ONIX", "LARVITAR", "CRANIDOS"), names)
        assertTrue(roark.pokemon.all { it.level in 15..16 })
    }

    @Test
    fun saveChecksumsAndStats() {
        val game = g(); val path = savePath(); assumeTrue(path != null)
        val bytes = File(path!!).readBytes()
        val s = PlatinumSaveFormat.parse(bytes, File(path).name, game)
        assertTrue(s.integrity.details.joinToString(), s.integrity.checksumsValid)
        s.state.party.forEach { p ->
            val sp = game.speciesForm(p.species, p.form)
            val calc = Stats.allStats(sp.baseStats, p.ivs, p.evs, p.level, p.nature, sp.baseStats[0] == 1)
            calc.zip(p.storedStats!!).forEachIndexed { i, (c, st) -> assertTrue("${sp.name} stat $i : $c vs $st", kotlin.math.abs(c - st) <= 1) }
        }
    }

    @Test
    fun saveUnchangedRewriteIsIdentical() {
        val game = g(); val path = savePath(); assumeTrue(path != null)
        val bytes = File(path!!).readBytes()
        val s = PlatinumSaveFormat.parse(bytes, File(path).name, game)
        assertArrayEquals(bytes, PlatinumSaveFormat.write(s, s.state, game))
    }

    @Test
    fun saveEditsAreApplied() {
        val game = g(); val path = savePath(); assumeTrue(path != null)
        val bytes = File(path!!).readBytes()
        val s = PlatinumSaveFormat.parse(bytes, File(path).name, game)
        var p = s.state.party[0].copy(ivs = List(6) { 31 }, moves = s.state.party[0].moves.toMutableList().also { it[3] = 33 })
        p = PokemonEditing.withPidTraits(game, p, nature = (p.nature + 1) % 25, random = Random(1))
        p = PokemonEditing.normalize(game, p, true)
        val edited = s.state.copy(party = listOf(p) + s.state.party.drop(1), trainer = s.state.trainer.copy(money = 424242))
        val re = PlatinumSaveFormat.parse(PlatinumSaveFormat.write(s, edited, game), File(path).name, game)
        assertTrue(re.integrity.checksumsValid)
        assertEquals(List(6) { 31 }, re.state.party[0].ivs)
        assertEquals(33, re.state.party[0].moves[3])
        assertEquals(p.nature, re.state.party[0].nature)
        assertEquals(424242L, re.state.trainer.money)
    }
}
