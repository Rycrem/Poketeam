package io.github.rycrem.poketeam.games.odyssey

import io.github.rycrem.poketeam.core.analysis.Stats
import io.github.rycrem.poketeam.core.io.put16
import io.github.rycrem.poketeam.core.io.put32
import io.github.rycrem.poketeam.core.io.put8
import io.github.rycrem.poketeam.core.io.u16
import io.github.rycrem.poketeam.core.io.u32
import io.github.rycrem.poketeam.core.io.u8
import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.core.model.PokemonData
import io.github.rycrem.poketeam.core.model.RawBytes
import io.github.rycrem.poketeam.core.text.Gen3Charset

/**
 * Pokémon gen 3 (80 octets en boîte, 100 dans l'équipe). Dans Odyssey, contrairement à Rouge Feu, les
 * 48 octets de données ne sont ni chiffrés ni mélangés, et leur checksum reste à zéro : l'ordre est
 * toujours croissance (0x20), attaques (0x2C), EV (0x38), divers (0x44).
 */
object OdysseyPokemonCodec {
    const val BOX_BYTES = 80
    const val PARTY_BYTES = 100
    private const val G = 0x20
    private const val A = 0x2C
    private const val E = 0x38
    private const val M = 0x44

    fun decode(b: ByteArray, game: GameData): PokemonData? {
        val species = b.u16(G)
        if (species == 0) return null
        val pid = b.u32(0)
        val sp = game.species.getOrElse(species) { game.species[0] }
        val ivWord = b.u32(M + 4)
        val met = b.u16(M + 2)
        val exp = b.u32(G + 4)
        val inParty = b.size >= PARTY_BYTES
        val nickname = Gen3Charset.decode(b, 8, 10)
        val slot = (ivWord ushr 31).toInt()
        return PokemonData(
            pid = pid,
            species = species,
            nickname = nickname,
            isNicknamed = nickname != sp.name,
            level = if (inParty) b.u8(84) else Stats.levelForExp(sp.growthRate, exp),
            exp = exp,
            heldItem = b.u16(G + 2),
            ability = sp.abilities[slot].takeIf { it != 0 } ?: sp.abilities[0],
            friendship = b.u8(G + 9),
            ivs = List(6) { ((ivWord ushr (5 * it)) and 31).toInt() },
            evs = List(6) { b.u8(E + it) },
            moves = List(4) { b.u16(A + it * 2) },
            pp = List(4) { b.u8(A + 8 + it) },
            ppUps = List(4) { (b.u8(G + 8) shr (it * 2)) and 3 },
            isEgg = (ivWord ushr 30) and 1L == 1L,
            gender = Stats.genderOf(pid, sp.genderRatio),
            otName = Gen3Charset.decode(b, 20, 7),
            otGender = met ushr 15,
            tid = b.u16(4),
            sid = b.u16(6),
            metLocation = b.u8(M + 1),
            metLevel = met and 0x7F,
            ball = (met ushr 11) and 0xF,
            storedStats = if (inParty) List(6) { b.u16(88 + it * 2) } else null,
            currentHp = if (inParty) b.u16(86) else null,
            raw = RawBytes(b),
        )
    }

    /** Réécrit les champs de [p] dans une copie de ses octets d'origine ; le reste n'est pas touché. */
    fun encode(p: PokemonData, inParty: Boolean, game: GameData): ByteArray {
        val raw = p.raw!!.bytes()
        val b = raw.copyOf(if (inParty) PARTY_BYTES else BOX_BYTES)
        val before = decode(raw, game)
        b.put32(0, p.pid)
        b.put16(4, p.tid)
        b.put16(6, p.sid)
        if (p.nickname != before?.nickname) Gen3Charset.encode(p.nickname, 10).copyInto(b, 8)
        if (p.otName != before?.otName) Gen3Charset.encode(p.otName, 7).copyInto(b, 20)
        b.put16(G, p.species)
        b.put16(G + 2, p.heldItem)
        b.put32(G + 4, p.exp)
        b.put8(G + 8, p.ppUps.foldIndexed(0) { i, acc, n -> acc or ((n and 3) shl (i * 2)) })
        b.put8(G + 9, p.friendship)
        for (i in 0 until 4) {
            b.put16(A + i * 2, p.moves[i])
            b.put8(A + 8 + i, p.pp[i])
        }
        for (i in 0 until 6) b.put8(E + i, p.evs[i].coerceIn(0, 255))
        b.put8(M + 1, p.metLocation)
        b.put16(M + 2, (p.metLevel and 0x7F) or (b.u16(M + 2) and 0x780) or ((p.ball and 0xF) shl 11) or ((p.otGender and 1) shl 15))
        val abilities = game.species[p.species].abilities
        val slot = when {
            p.species == before?.species && p.ability == before.ability -> b.u32(M + 4) ushr 31
            p.ability != abilities[0] && p.ability == abilities[1] -> 1L
            else -> 0L
        }
        var ivWord = (slot shl 31) or (b.u32(M + 4) and (1L shl 30))
        for (i in 0 until 6) ivWord = ivWord or (p.ivs[i].coerceIn(0, 31).toLong() shl (5 * i))
        b.put32(M + 4, ivWord)
        if (inParty) {
            if (raw.size < PARTY_BYTES) b.put8(85, 0xFF) // pas de lettre
            b.put8(84, p.level)
            p.currentHp?.let { b.put16(86, it) }
            p.storedStats?.forEachIndexed { i, v -> b.put16(88 + i * 2, v) }
        }
        return b
    }

    /** Octets d'un Pokémon neuf, à compléter par [encode] : langue anglaise, espèce présente, origine Rouge Feu. */
    fun blank(): ByteArray = ByteArray(BOX_BYTES).also {
        it.fill(0xFF.toByte(), 8, 18)
        it.fill(0xFF.toByte(), 20, 27)
        it.put8(18, 2)
        it.put8(19, 2)
        it.put16(M + 2, 4 shl 7)
    }
}
