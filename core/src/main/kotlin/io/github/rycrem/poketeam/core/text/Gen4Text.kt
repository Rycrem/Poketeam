package io.github.rycrem.poketeam.core.text

import io.github.rycrem.poketeam.core.io.u16
import io.github.rycrem.poketeam.core.io.u32

/**
 * Fichier de texte gen 4 (une entrée de msgdata/pl_msg.narc).
 * En-tête : u16 nombre d'entrées, u16 graine. Table (offset, taille) chiffrée par XOR,
 * caractères chiffrés par une clé qui avance de 0x493D par caractère.
 */
object Gen4Text {
    fun entryCount(file: ByteArray): Int = file.u16(0)

    fun decryptRaw(file: ByteArray): List<IntArray> {
        val count = file.u16(0)
        val seed = file.u16(2)
        val result = ArrayList<IntArray>(count)
        for (i in 0 until count) {
            val k = (seed * 0x2FD * (i + 1)) and 0xFFFF
            val key = (k.toLong() or (k.toLong() shl 16))
            val offset = (file.u32(4 + i * 8) xor key).toInt()
            val length = (file.u32(8 + i * 8) xor key).toInt()
            var ckey = (0x91BD3 * (i + 1)) and 0xFFFF
            val chars = IntArray(length.coerceAtLeast(0))
            for (j in 0 until length) {
                val p = offset + j * 2
                if (p + 1 >= file.size) break
                chars[j] = file.u16(p) xor ckey
                ckey = (ckey + 0x493D) and 0xFFFF
            }
            result.add(chars)
        }
        return result
    }

    fun decode(file: ByteArray): List<String> = decryptRaw(file).map { decodeEntry(it) }

    /** Décode une entrée déchiffrée, y compris les chaînes compressées (0xF100). */
    fun decodeEntry(chars: IntArray): String =
        if (chars.isNotEmpty() && chars[0] == 0xF100) Gen4Charset.decode(decompress(chars)) else Gen4Charset.decode(chars)

    /** Flux de 15 bits utiles par mot (LSB d'abord), découpé en caractères de 9 bits ; 0x1FF = fin. */
    fun decompress(chars: IntArray): IntArray {
        val out = ArrayList<Int>()
        var container = 0L
        var bits = 0
        loop@ for (i in 1 until chars.size) {
            container = container or ((chars[i] and 0x7FFF).toLong() shl bits)
            bits += 15
            while (bits >= 9) {
                val c = (container and 0x1FF).toInt()
                container = container ushr 9
                bits -= 9
                if (c == 0x1FF) break@loop
                out.add(c)
            }
        }
        out.add(Gen4Charset.END)
        return out.toIntArray()
    }

    /** Opération inverse (utilisée par les tests) : produit un fichier chiffré. */
    fun encrypt(entries: List<IntArray>, seed: Int): ByteArray {
        val count = entries.size
        val tableSize = 4 + count * 8
        var total = tableSize
        entries.forEach { total += it.size * 2 }
        val out = ByteArray(total)
        out[0] = count.toByte(); out[1] = (count shr 8).toByte()
        out[2] = seed.toByte(); out[3] = (seed shr 8).toByte()
        var offset = tableSize
        entries.forEachIndexed { i, chars ->
            val k = (seed * 0x2FD * (i + 1)) and 0xFFFF
            val key = (k.toLong() or (k.toLong() shl 16))
            writeU32(out, 4 + i * 8, offset.toLong() xor key)
            writeU32(out, 8 + i * 8, chars.size.toLong() xor key)
            var ckey = (0x91BD3 * (i + 1)) and 0xFFFF
            chars.forEachIndexed { j, c ->
                val v = c xor ckey
                out[offset + j * 2] = v.toByte(); out[offset + j * 2 + 1] = (v shr 8).toByte()
                ckey = (ckey + 0x493D) and 0xFFFF
            }
            offset += chars.size * 2
        }
        return out
    }

    /** Compression 9 bits (utilisée par les tests). */
    fun compress(codes: IntArray): IntArray {
        val out = arrayListOf(0xF100)
        var container = 0L
        var bits = 0
        val all = codes.filter { it != Gen4Charset.END } + 0x1FF
        for (c in all) {
            container = container or ((c and 0x1FF).toLong() shl bits)
            bits += 9
            while (bits >= 15) {
                out.add((container and 0x7FFF).toInt())
                container = container ushr 15
                bits -= 15
            }
        }
        if (bits > 0) out.add((container and 0x7FFF).toInt() or (0x7FFF shl bits and 0x7FFF))
        out.add(Gen4Charset.END)
        return out.toIntArray()
    }

    private fun writeU32(b: ByteArray, o: Int, v: Long) {
        for (k in 0 until 4) b[o + k] = (v ushr (8 * k)).toByte()
    }
}
