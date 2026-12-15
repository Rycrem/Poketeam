package io.github.rycrem.poketeam.core.text

/** Table de caractères gen 4 (versions occidentales). */
object Gen4Charset {
    const val END = 0xFFFF
    const val VAR = 0xFFFE
    const val NEWLINE = 0xE000
    const val SPACE = 0x1DE

    private val decode = HashMap<Int, String>()
    private val encode = HashMap<Char, Int>()

    private fun put(code: Int, s: String, encodable: Boolean = true) {
        decode[code] = s
        if (encodable && s.length == 1 && !encode.containsKey(s[0])) encode[s[0]] = code
    }

    init {
        for (i in 0..9) put(0x121 + i, ('0' + i).toString())
        for (i in 0..25) put(0x12B + i, ('A' + i).toString())
        for (i in 0..25) put(0x145 + i, ('a' + i).toString())
        val accents = "ÀÁÂÃÄÅÆÇÈÉÊËÌÍÎÏÐÑÒÓÔÕÖ×ØÙÚÛÜÝÞßàáâãäåæçèéêëìíîïðñòóôõö÷øùúûüýþÿŒœŞşªº"
        accents.forEachIndexed { i, c -> put(0x15F + i, c.toString()) }
        put(0x1A5, "er", false); put(0x1A6, "re", false); put(0x1A7, "r", false)
        val punct = mapOf(
            0x1A8 to "$", 0x1A9 to "¡", 0x1AA to "¿", 0x1AB to "!", 0x1AC to "?", 0x1AD to ",",
            0x1AE to ".", 0x1AF to "…", 0x1B0 to "·", 0x1B1 to "/", 0x1B2 to "‘", 0x1B3 to "'",
            0x1B4 to "“", 0x1B5 to "”", 0x1B6 to "„", 0x1B7 to "«", 0x1B8 to "»", 0x1B9 to "(",
            0x1BA to ")", 0x1BB to "♂", 0x1BC to "♀", 0x1BD to "+", 0x1BE to "-", 0x1BF to "*",
            0x1C0 to "#", 0x1C1 to "=", 0x1C2 to "&", 0x1C3 to "~", 0x1C4 to ":", 0x1C5 to ";",
            0x1C6 to "♠", 0x1C7 to "♣", 0x1C8 to "♥", 0x1C9 to "♦", 0x1CA to "★", 0x1CB to "◎",
            0x1CC to "○", 0x1CD to "□", 0x1CE to "△", 0x1CF to "◇", 0x1D0 to "@", 0x1D1 to "♪",
            0x1D2 to "%", 0x1D3 to "☀", 0x1D4 to "☁", 0x1D5 to "☂", 0x1D6 to "☃",
            0x1DE to " ", 0x1E0 to "Pk", 0x1E1 to "Mn",
        )
        punct.forEach { (k, v) -> put(k, v, v.length == 1) }
        // Variantes pleine largeur (0x0A2–0x0AB = chiffres, 0x0AC–0x0DF = lettres)
        for (i in 0..9) put(0xA2 + i, ('0' + i).toString(), false)
        for (i in 0..25) put(0xAC + i, ('A' + i).toString(), false)
        for (i in 0..25) put(0xC6 + i, ('a' + i).toString(), false)
        put(0xE1, "!", false); put(0xE2, "?", false); put(0xE3, ",", false); put(0xE4, ".", false)
        put(0x25BC, "\n", false); put(0x25BD, "\n", false)
        put(NEWLINE, "\n", false)
        put(0x0001, " ", false)
        put(0x0000, " ", false)
    }

    fun charOf(code: Int): String = decode[code] ?: "?"

    fun codeOf(c: Char): Int? = encode[c]

    /** Décode une suite de codes (sans chiffrement) jusqu'à 0xFFFF. */
    fun decode(codes: IntArray): String {
        val sb = StringBuilder()
        var i = 0
        while (i < codes.size) {
            val c = codes[i]
            when (c) {
                END -> break
                VAR -> {
                    val n = if (i + 2 < codes.size) codes[i + 2] else 0
                    sb.append("[…]")
                    i += 3 + n
                    continue
                }
                else -> sb.append(charOf(c))
            }
            i++
        }
        return sb.toString()
    }

    /** Encode une chaîne en codes gen 4, terminée par 0xFFFF et complétée à [length] mots. */
    fun encode(text: String, length: Int): IntArray {
        val out = IntArray(length) { END }
        var j = 0
        for (ch in text) {
            if (j >= length - 1) break
            out[j++] = codeOf(ch) ?: throw IllegalArgumentException("Caractère non pris en charge : '$ch'")
        }
        out[j] = END
        return out
    }

    fun canEncode(text: String) = text.all { codeOf(it) != null }
}
