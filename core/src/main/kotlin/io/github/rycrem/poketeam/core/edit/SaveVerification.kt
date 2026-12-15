package io.github.rycrem.poketeam.core.edit

import io.github.rycrem.poketeam.core.model.PokemonData
import io.github.rycrem.poketeam.core.model.SaveState

/** Contrôle après écriture : la save relue doit contenir exactement les modifications voulues. */
object SaveVerification {
    private fun PokemonData.key() = copy(raw = null, storedStats = if (storedStats == null) null else storedStats, currentHp = currentHp)

    fun mismatches(expected: SaveState, actual: SaveState): List<String> {
        val out = ArrayList<String>()
        if (expected.trainer != actual.trainer) out += "Dresseur"
        if (expected.party.size != actual.party.size) out += "Taille de l'équipe"
        expected.party.zip(actual.party).forEachIndexed { i, (a, b) -> if (a.key() != b.key()) out += "Équipe ${i + 1}" }
        expected.boxes.forEachIndexed { b, box ->
            box.forEachIndexed { i, p ->
                val q = actual.boxes.getOrNull(b)?.getOrNull(i)
                if (p?.key() != q?.key()) out += "Boîte ${b + 1} · ${i + 1}"
            }
        }
        if (expected.caught != actual.caught) out += "Pokédex (capturés)"
        if (expected.seen != actual.seen) out += "Pokédex (vus)"
        return out
    }
}
