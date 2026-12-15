package io.github.rycrem.poketeam.core.pkm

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
import io.github.rycrem.poketeam.core.text.Gen4Charset

/**
 * Conversion Pokémon gen 4 déchiffré (blocs en ordre ABCD) ↔ [PokemonData].
 * Offsets absolus : A = 0x08, B = 0x28, C = 0x48, D = 0x68, partie combat = 0x88.
 */
class Gen4PokemonCodec(private val platinumMetLocation: Boolean = true) {
    private val A = 0x08
    private val B = 0x28
    private val C = 0x48
    private val D = 0x68
    private val P = 0x88

    fun decode(dec: ByteArray, game: GameData?): PokemonData {
        val pid = dec.u32(0)
        val species = dec.u16(A)
        val ivWord = dec.u32(B + 16)
        val ivs = (0 until 6).map { ((ivWord ushr (5 * it)) and 31).toInt() }
        val flags = dec.u8(B + 24)
        val gender = when {
            flags and 4 != 0 -> 2
            flags and 2 != 0 -> 1
            else -> 0
        }
        val exp = dec.u32(A + 8)
        val inParty = dec.size >= Gen4Crypto.PARTY_SIZE
        val growth = game?.species?.getOrNull(species)?.growthRate
        val level = when {
            inParty && dec.u8(P + 4) in 1..100 -> dec.u8(P + 4)
            growth != null -> Stats.levelForExp(growth, exp)
            else -> 1
        }
        return PokemonData(
            pid = pid,
            species = species,
            form = flags ushr 3,
            nickname = readString(dec, C, 11),
            isNicknamed = (ivWord ushr 31) and 1L == 1L,
            level = level,
            exp = exp,
            heldItem = dec.u16(A + 2),
            ability = dec.u8(A + 13),
            friendship = dec.u8(A + 12),
            ivs = ivs,
            evs = (0 until 6).map { dec.u8(A + 16 + it) },
            moves = (0 until 4).map { dec.u16(B + it * 2) },
            pp = (0 until 4).map { dec.u8(B + 8 + it) },
            ppUps = (0 until 4).map { dec.u8(B + 12 + it) },
            isEgg = (ivWord ushr 30) and 1L == 1L,
            gender = gender,
            otName = readString(dec, D, 8),
            otGender = dec.u8(D + 28) ushr 7,
            tid = dec.u16(A + 4),
            sid = dec.u16(A + 6),
            metLocation = metLocationOf(dec),
            metLevel = dec.u8(D + 28) and 0x7F,
            ball = dec.u8(D + 27),
            storedStats = if (inParty) listOf(dec.u16(P + 8), dec.u16(P + 10), dec.u16(P + 12), dec.u16(P + 14), dec.u16(P + 16), dec.u16(P + 18)) else null,
            currentHp = if (inParty) dec.u16(P + 6) else null,
            raw = RawBytes(dec),
        )
    }

    /** Réécrit les champs de [p] dans une copie de ses octets d'origine (ou dans un Pokémon vierge). */
    fun encode(p: PokemonData, inParty: Boolean): ByteArray {
        val size = if (inParty) Gen4Crypto.PARTY_SIZE else Gen4Crypto.BOX_SIZE
        val base = p.raw?.bytes() ?: ByteArray(size)
        val dec = ByteArray(size)
        System.arraycopy(base, 0, dec, 0, minOf(size, base.size))
        dec.put32(0, p.pid)
        dec.put16(A, p.species)
        dec.put16(A + 2, p.heldItem)
        dec.put16(A + 4, p.tid)
        dec.put16(A + 6, p.sid)
        dec.put32(A + 8, p.exp)
        dec.put8(A + 12, p.friendship)
        dec.put8(A + 13, p.ability)
        for (i in 0 until 6) dec.put8(A + 16 + i, p.evs[i].coerceIn(0, 255))
        for (i in 0 until 4) {
            dec.put16(B + i * 2, p.moves[i])
            dec.put8(B + 8 + i, p.pp[i])
            dec.put8(B + 12 + i, p.ppUps[i])
        }
        var ivWord = 0L
        for (i in 0 until 6) ivWord = ivWord or (p.ivs[i].coerceIn(0, 31).toLong() shl (5 * i))
        if (p.isEgg) ivWord = ivWord or (1L shl 30)
        if (p.isNicknamed) ivWord = ivWord or (1L shl 31)
        dec.put32(B + 16, ivWord)
        var flags = dec.u8(B + 24) and 1
        if (p.gender == 1) flags = flags or 2
        if (p.gender == 2) flags = flags or 4
        flags = flags or ((p.form and 31) shl 3)
        dec.put8(B + 24, flags)
        if (metLocationOf(dec) != p.metLocation) {
            if (platinumMetLocation) dec.put16(B + 30, p.metLocation) else dec.put16(D + 24, p.metLocation)
        }
        writeString(dec, C, 11, p.nickname)
        writeString(dec, D, 8, p.otName)
        dec.put8(D + 27, p.ball)
        dec.put8(D + 28, (p.metLevel and 0x7F) or ((p.otGender and 1) shl 7))
        if (inParty) {
            dec.put8(P + 4, p.level)
            p.storedStats?.let { s -> for (i in 0 until 6) dec.put16(P + 8 + i * 2, s[i]) }
            p.currentHp?.let { dec.put16(P + 6, it) }
        }
        return dec
    }

    private fun metLocationOf(dec: ByteArray): Int {
        val metPt = dec.u16(B + 30)
        return if (platinumMetLocation && metPt != 0) metPt else dec.u16(D + 24)
    }

    /** Lit une chaîne gen 4 sans l'altérer si elle n'a pas changé (les octets d'origine sont gardés à l'encodage). */
    private fun readString(b: ByteArray, o: Int, len: Int): String =
        Gen4Charset.decode(IntArray(len) { b.u16(o + it * 2) })

    private fun writeString(b: ByteArray, o: Int, len: Int, text: String) {
        if (readString(b, o, len) == text) return // inchangée : on garde les octets exacts
        val codes = Gen4Charset.encode(text, len)
        for (i in 0 until len) b.put16(o + i * 2, codes[i])
    }
}
