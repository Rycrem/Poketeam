package io.github.rycrem.poketeam.core.pkm

import io.github.rycrem.poketeam.core.analysis.Stats
import io.github.rycrem.poketeam.core.model.PokemonData
import kotlin.random.Random

/**
 * Génère un PID gen 4 donnant la nature voulue, en gardant le genre (selon le taux de
 * genre de l'espèce), le créneau de talent (bit 0) et le statut chromatique voulu.
 */
object PidGenerator {
    fun generate(
        nature: Int,
        gender: Int,
        genderRatio: Int,
        abilitySlot: Int,
        shiny: Boolean,
        tid: Int,
        sid: Int,
        random: Random = Random.Default,
        maxTries: Int = 5_000_000,
    ): Long {
        require(nature in 0..24)
        repeat(maxTries) {
            val low = randomLow(gender, genderRatio, abilitySlot, random) ?: return@repeat
            val high = if (shiny) {
                (tid xor sid xor low xor random.nextInt(8)) and 0xFFFF
            } else random.nextInt(0x10000)
            val pid = (high.toLong() shl 16) or low.toLong()
            if (matches(pid, nature, gender, genderRatio, abilitySlot, shiny, tid, sid)) return pid
        }
        throw IllegalStateException("Impossible de générer un PID correspondant")
    }

    private fun randomLow(gender: Int, ratio: Int, abilitySlot: Int, random: Random): Int? {
        var low = random.nextInt(0x10000)
        low = (low and 0xFFFE) or (abilitySlot and 1)
        val lowByte = low and 0xFF
        if (ratio in 1..253) {
            val female = lowByte < ratio
            if ((gender == 1) != female) return null
        }
        return low
    }

    fun matches(pid: Long, nature: Int, gender: Int, genderRatio: Int, abilitySlot: Int, shiny: Boolean, tid: Int, sid: Int): Boolean =
        (pid % 25).toInt() == nature &&
            (pid and 1).toInt() == (abilitySlot and 1) &&
            (genderRatio !in 1..253 || Stats.genderOf(pid, genderRatio) == gender) &&
            PokemonData.isShiny(pid, tid, sid) == shiny
}
