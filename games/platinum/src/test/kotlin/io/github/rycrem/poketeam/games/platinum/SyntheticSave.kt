package io.github.rycrem.poketeam.games.platinum

import io.github.rycrem.poketeam.core.analysis.TypeChartFallback
import io.github.rycrem.poketeam.core.io.put16
import io.github.rycrem.poketeam.core.io.put32
import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.core.model.LevelMove
import io.github.rycrem.poketeam.core.model.Move
import io.github.rycrem.poketeam.core.model.PokemonData
import io.github.rycrem.poketeam.core.model.Species
import io.github.rycrem.poketeam.core.model.TrainerInfo
import io.github.rycrem.poketeam.core.pkm.Gen4Crypto
import io.github.rycrem.poketeam.core.text.Gen4Charset
import io.github.rycrem.poketeam.games.platinum.PlatinumLayout as L
import kotlin.random.Random

object SyntheticSave {
    fun game(): GameData {
        fun sp(id: Int, name: String, types: List<Int>, stats: List<Int>) = Species(
            id, name, types, stats, listOf(10, 20), 45, 64, List(6) { 0 }, listOf(0, 0), 31, 20, 70, 3, listOf(1, 1),
            listOf(0), levelMoves = listOf(LevelMove(1, 1), LevelMove(7, 2)),
        )
        return GameData(
            profileId = "test", gameName = "Test", gameCode = "CPUE",
            types = TypeChartFallback.NAMES, typeChart = TypeChartFallback.build(TypeChartFallback.NAMES), typeChartFromRom = false,
            species = listOf(sp(0, "-----", listOf(0), List(6) { 0 })) + (1..10).map { sp(it, "MON$it", listOf(it % 18), listOf(50, 60, 70, 80, 90, 100)) },
            moves = (0..5).map { Move(it, "MOVE$it", it, 0, 40, 100, 20, 0, 0, 0) },
            abilities = emptyList(), items = List(10) { "ITEM$it" }, natures = List(25) { "N$it" },
            machines = listOf(3), machineCountTm = 1, locations = listOf("Twinleaf"), zones = emptyList(), trainers = emptyList(), gymLeaders = emptyList(),
        )
    }

    /** Construit une save Platine de 512 Ko cohérente (deux copies, checksums valides). */
    fun build(game: GameData, random: Random = Random(3)): ByteArray {
        val out = ByteArray(L.SAVE_SIZE)
        val trainer = TrainerInfo("Lucas", 12345, 54321, 3000, 0b0000_0011, 12, 34, 56)
        val party = listOf(
            PlatinumSaveFormat.newPokemon(1, 15, trainer, game, random),
            PlatinumSaveFormat.newPokemon(2, 20, trainer, game, random),
        ).map { io.github.rycrem.poketeam.core.edit.PokemonEditing.normalize(game, it, true) }
        val boxed = PlatinumSaveFormat.newPokemon(3, 10, trainer, game, random)
        for (copy in 0..1) {
            val g = PlatinumSaveFormat.general(copy)
            val gs = g.start
            val name = Gen4Charset.encode(trainer.name, 8)
            for (i in 0 until 8) out.put16(gs + L.G_NAME + i * 2, name[i])
            out.put16(gs + L.G_TID, trainer.tid); out.put16(gs + L.G_SID, trainer.sid)
            out.put32(gs + L.G_MONEY, trainer.money)
            out[gs + L.G_BADGES] = trainer.badges.toByte()
            out.put16(gs + L.G_HOURS, trainer.playHours); out[gs + L.G_MINUTES] = trainer.playMinutes.toByte(); out[gs + L.G_SECONDS] = trainer.playSeconds.toByte()
            out[gs + L.G_PARTY_COUNT] = party.size.toByte()
            party.forEachIndexed { i, p ->
                val enc = Gen4Crypto.encrypt(PlatinumSaveFormat.codec.encode(p, true))
                System.arraycopy(enc, 0, out, gs + L.G_PARTY + i * Gen4Crypto.PARTY_SIZE, enc.size)
            }
            out.put32(gs + L.G_DEX_MAGIC, L.DEX_MAGIC)
            out[gs + L.G_DEX_CAUGHT] = 0b0000_0011 // espèces 1 et 2
            out[gs + L.G_DEX_SEEN] = 0b0000_0111
            out.put32(g.end - L.COUNTER_FROM_END, if (copy == 0) 10L else 9L)
            g.updateChecksum(out)
            val s = PlatinumSaveFormat.storage(copy)
            val enc = Gen4Crypto.encrypt(PlatinumSaveFormat.codec.encode(boxed, false))
            System.arraycopy(enc, 0, out, s.start + 4 + 5 * Gen4Crypto.BOX_SIZE, enc.size)
            out.put32(s.end - L.COUNTER_FROM_END, if (copy == 0) 4L else 5L)
            s.updateChecksum(out)
        }
        return out
    }

    fun mon(p: PokemonData?) = p!!
}
