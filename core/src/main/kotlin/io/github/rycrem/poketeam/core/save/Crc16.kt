package io.github.rycrem.poketeam.core.save

/** CRC-16-CCITT : polynôme 0x1021, valeur initiale 0xFFFF, sans réflexion ni XOR final. */
object Crc16 {
    private val TABLE = IntArray(256) { i ->
        var c = i shl 8
        repeat(8) { c = if (c and 0x8000 != 0) (c shl 1) xor 0x1021 else c shl 1 }
        c and 0xFFFF
    }

    fun ccitt(data: ByteArray, offset: Int = 0, length: Int = data.size - offset): Int {
        var crc = 0xFFFF
        for (i in offset until offset + length) {
            crc = ((crc shl 8) xor TABLE[((crc ushr 8) xor (data[i].toInt() and 0xFF)) and 0xFF]) and 0xFFFF
        }
        return crc
    }
}
