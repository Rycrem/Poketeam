package io.github.rycrem.poketeam.core.nds

import io.github.rycrem.poketeam.core.io.u32
import io.github.rycrem.poketeam.core.io.u8

/**
 * Décompression « BLZ » (LZ inversé) utilisée pour l'ARM9 et les overlays DS.
 * Les 8 derniers octets décrivent la compression :
 *  - u32 à fin-8 : bits 0–23 = longueur de la partie compressée (en-tête inclus), bits 24–31 = taille de l'en-tête ;
 *  - u32 à fin-4 : nombre d'octets gagnés à la décompression.
 */
object Blz {
    fun isCompressed(data: ByteArray): Boolean {
        if (data.size < 8) return false
        val inc = data.u32(data.size - 4)
        val hdr = data.u8(data.size - 5)
        val enc = data.u32(data.size - 8) and 0xFFFFFF
        return inc != 0L && hdr in 8..11 && enc in hdr.toLong()..data.size.toLong()
    }

    fun decompress(data: ByteArray): ByteArray {
        val len = data.size
        val incLen = data.u32(len - 4).toInt()
        if (incLen == 0) return data.copyOf()
        val hdrLen = data.u8(len - 5)
        val encLen = (data.u32(len - 8) and 0xFFFFFF).toInt()
        require(hdrLen in 8..11 && encLen in hdrLen..len) { "En-tête BLZ invalide" }
        val decLen = len - encLen
        val pakLen = encLen - hdrLen
        val rawLen = decLen + encLen + incLen
        val raw = ByteArray(rawLen)
        System.arraycopy(data, 0, raw, 0, decLen)
        var p = decLen + pakLen // pointeur de lecture (décroissant)
        var r = rawLen // pointeur d'écriture (décroissant)
        while (r > decLen && p > decLen) {
            val flags = data.u8(--p)
            var mask = 0x80
            while (mask != 0 && r > decLen) {
                if (flags and mask == 0) {
                    if (p <= decLen) break
                    raw[--r] = data[--p]
                } else {
                    if (p - 2 < decLen) break
                    val hi = data.u8(--p)
                    val lo = data.u8(--p)
                    val pos0 = (hi shl 8) or lo
                    var n = (pos0 ushr 12) + 3
                    val disp = (pos0 and 0xFFF) + 3
                    if (r - n < decLen) n = r - decLen
                    repeat(n) {
                        r--
                        raw[r] = raw[r + disp]
                    }
                }
                mask = mask ushr 1
            }
        }
        return raw
    }
}
