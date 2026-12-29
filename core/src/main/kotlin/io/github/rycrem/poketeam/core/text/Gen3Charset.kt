package io.github.rycrem.poketeam.core.text

import io.github.rycrem.poketeam.core.io.u8

/** Table de caractères gen 3 (versions occidentales, un octet par caractère). */
object Gen3Charset {
    const val END = 0xFF

    private val decode = HashMap<Int, String>()
    private val encode = HashMap<Char, Int>()

    private fun put(code: Int, s: String) {
        decode[code] = s
        if (s.length == 1) encode.putIfAbsent(s[0], code)
    }

    init {
        put(0x00, " ")
        val accents = mapOf(
            0x01 to "ÀÁÂÇÈÉÊËÌ", 0x0B to "ÎÏÒÓÔŒÙÚÛÑßàá", 0x19 to "çèéêëì", 0x20 to "îïòóôœùúûñºª",
            0x5A to "Í", 0x68 to "â", 0x6F to "í",
        )
        accents.forEach { (start, chars) -> chars.forEachIndexed { i, c -> put(start + i, c.toString()) } }
        put(0x2C, "er"); put(0x2D, "&"); put(0x2E, "+"); put(0x34, "Lv"); put(0x35, "="); put(0x36, ";")
        put(0x51, "¿"); put(0x52, "¡"); put(0x53, "Pk"); put(0x54, "Mn")
        listOf("Po", "Ké", "BL", "OC", "K").forEachIndexed { i, s -> decode[0x55 + i] = s }
        put(0x5B, "%"); put(0x5C, "("); put(0x5D, ")"); put(0x85, "<"); put(0x86, ">")
        "0123456789!?.-·…“”‘’♂♀$,×/".forEachIndexed { i, c -> put(0xA1 + i, c.toString()) }
        for (i in 0..25) put(0xBB + i, ('A' + i).toString())
        for (i in 0..25) put(0xD5 + i, ('a' + i).toString())
        put(0xF0, ":")
        "ÄÖÜäöü".forEachIndexed { i, c -> put(0xF1 + i, c.toString()) }
        encode['\''] = 0xB4
    }

    /** Décode [max] octets au plus à partir de [offset], jusqu'à 0xFF. */
    fun decode(b: ByteArray, offset: Int, max: Int): String {
        val sb = StringBuilder()
        var i = offset
        val end = minOf(b.size, offset + max)
        while (i < end) {
            when (val c = b.u8(i)) {
                END -> break
                0xFA, 0xFB, 0xFE -> sb.append('\n')
                0xFC, 0xFD -> i++ // code de contrôle ou variable, suivi d'un octet
                else -> sb.append(decode[c] ?: "?")
            }
            i++
        }
        return sb.toString()
    }

    /** Encode [text] sur [length] octets, complété par 0xFF. */
    fun encode(text: String, length: Int): ByteArray {
        val out = ByteArray(length) { END.toByte() }
        text.take(length).forEachIndexed { i, ch ->
            out[i] = (encode[ch] ?: throw IllegalArgumentException("Caractère non pris en charge : '$ch'")).toByte()
        }
        return out
    }

    fun canEncode(text: String) = text.all { it in encode }
}
