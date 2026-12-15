package io.github.rycrem.poketeam.core.io

/** Lecture/écriture little-endian sur des tableaux d'octets. */
fun ByteArray.u8(o: Int): Int = this[o].toInt() and 0xFF
fun ByteArray.s8(o: Int): Int = this[o].toInt()
fun ByteArray.u16(o: Int): Int = u8(o) or (u8(o + 1) shl 8)
fun ByteArray.u32(o: Int): Long = (u16(o).toLong()) or (u16(o + 2).toLong() shl 16)
fun ByteArray.i32(o: Int): Int = u16(o) or (u16(o + 2) shl 16)

fun ByteArray.put8(o: Int, v: Int) { this[o] = v.toByte() }
fun ByteArray.put16(o: Int, v: Int) {
    this[o] = v.toByte(); this[o + 1] = (v ushr 8).toByte()
}
fun ByteArray.put32(o: Int, v: Long) {
    put16(o, (v and 0xFFFF).toInt()); put16(o + 2, ((v ushr 16) and 0xFFFF).toInt())
}

fun ByteArray.ascii(o: Int, len: Int): String =
    String(CharArray(len) { (this[o + it].toInt() and 0xFF).toChar() })

/** Cherche [pattern] dans le tableau, à partir de [from], avec un alignement donné. */
fun ByteArray.indexOf(pattern: ByteArray, from: Int = 0, align: Int = 1): Int {
    if (pattern.isEmpty()) return -1
    var i = from
    if (align > 1 && i % align != 0) i += align - i % align
    val last = size - pattern.size
    while (i <= last) {
        var ok = true
        for (j in pattern.indices) if (this[i + j] != pattern[j]) { ok = false; break }
        if (ok) return i
        i += align
    }
    return -1
}

fun u16Pattern(vararg values: Int): ByteArray {
    val out = ByteArray(values.size * 2)
    values.forEachIndexed { i, v -> out.put16(i * 2, v) }
    return out
}
