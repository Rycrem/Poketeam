package io.github.rycrem.poketeam.core.pkm

import io.github.rycrem.poketeam.core.io.u16
import io.github.rycrem.poketeam.core.io.put16
import io.github.rycrem.poketeam.core.io.u32

/**
 * Chiffrement des Pokémon gen 4 (136 octets en boîte, 236 dans l'équipe).
 * 0x00 PID, 0x04 u16, 0x06 checksum, 0x08–0x87 : 4 blocs de 32 octets mélangés selon le PID
 * et chiffrés par le PRNG X = X*0x41C64E6D + 0x6073 initialisé par le checksum.
 * Équipe : 100 octets de plus à 0x88, chiffrés par le PRNG initialisé par le PID.
 */
object Gen4Crypto {
    const val BOX_SIZE = 136
    const val PARTY_SIZE = 236

    private val ORDERS = listOf(
        "ABCD", "ABDC", "ACBD", "ACDB", "ADBC", "ADCB", "BACD", "BADC", "BCAD", "BCDA", "BDAC", "BDCA",
        "CABD", "CADB", "CBAD", "CBDA", "CDAB", "CDBA", "DABC", "DACB", "DBAC", "DBCA", "DCAB", "DCBA",
    )

    fun shuffleIndex(pid: Long): Int = (((pid ushr 13) and 31) % 24).toInt()

    private fun prngXor(data: ByteArray, from: Int, to: Int, seed: Long) {
        var x = seed and 0xFFFFFFFFL
        var o = from
        while (o < to) {
            x = (x * 0x41C64E6DL + 0x6073L) and 0xFFFFFFFFL
            data.put16(o, data.u16(o) xor (x ushr 16).toInt())
            o += 2
        }
    }

    fun checksum(decrypted: ByteArray): Int {
        var sum = 0
        var o = 8
        while (o < BOX_SIZE) { sum += decrypted.u16(o); o += 2 }
        return sum and 0xFFFF
    }

    /** Remet les blocs dans l'ordre ABCD. */
    private fun unshuffle(data: ByteArray, pid: Long): ByteArray {
        val order = ORDERS[shuffleIndex(pid)]
        val out = data.copyOf()
        for (pos in 0 until 4) {
            val block = order[pos] - 'A'
            System.arraycopy(data, 8 + pos * 32, out, 8 + block * 32, 32)
        }
        return out
    }

    /** Ordonne les blocs selon le PID. */
    private fun shuffle(data: ByteArray, pid: Long): ByteArray {
        val order = ORDERS[shuffleIndex(pid)]
        val out = data.copyOf()
        for (pos in 0 until 4) {
            val block = order[pos] - 'A'
            System.arraycopy(data, 8 + block * 32, out, 8 + pos * 32, 32)
        }
        return out
    }

    /** Déchiffre et remet en ordre ABCD. Le résultat a la même taille que l'entrée. */
    fun decrypt(stored: ByteArray): ByteArray {
        val data = stored.copyOf()
        val pid = data.u32(0)
        prngXor(data, 8, BOX_SIZE, data.u16(6).toLong())
        if (data.size >= PARTY_SIZE) prngXor(data, BOX_SIZE, PARTY_SIZE, pid)
        return unshuffle(data, pid)
    }

    /** Recalcule le checksum, mélange et chiffre. */
    fun encrypt(decrypted: ByteArray): ByteArray {
        val pid = decrypted.u32(0)
        val withSum = decrypted.copyOf()
        val sum = checksum(withSum)
        withSum.put16(6, sum)
        val data = shuffle(withSum, pid)
        prngXor(data, 8, BOX_SIZE, sum.toLong())
        if (data.size >= PARTY_SIZE) prngXor(data, BOX_SIZE, PARTY_SIZE, pid)
        return data
    }

    fun isChecksumValid(decrypted: ByteArray): Boolean = checksum(decrypted) == decrypted.u16(6)

    fun isEmpty(stored: ByteArray, size: Int = BOX_SIZE): Boolean {
        for (i in 0 until minOf(size, stored.size)) if (stored[i].toInt() != 0) return false
        return true
    }
}
