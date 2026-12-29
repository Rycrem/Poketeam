package io.github.rycrem.poketeam.core.gba

import io.github.rycrem.poketeam.core.io.ByteSource
import io.github.rycrem.poketeam.core.io.GameRom
import io.github.rycrem.poketeam.core.io.ascii
import io.github.rycrem.poketeam.core.io.u16
import io.github.rycrem.poketeam.core.io.u32
import io.github.rycrem.poketeam.core.io.u8

/** ROM Game Boy Advance : un seul bloc, vu par le jeu à l'adresse 0x08000000. */
class GbaRom(override val source: ByteSource) : GameRom {
    private val header = source.read(0, 0xC0)
    override val gameTitle: String = header.ascii(0xA0, 12).trimEnd('\u0000', ' ')
    override val gameCode: String = header.ascii(0xAC, 4)

    fun read(offset: Int, length: Int): ByteArray = source.read(offset.toLong(), length)
    fun u8(offset: Int): Int = read(offset, 1).u8(0)
    fun u16(offset: Int): Int = read(offset, 2).u16(0)

    /** Offset désigné par le pointeur rangé à [offset], ou null si ce n'est pas une adresse de la ROM. */
    fun pointer(offset: Int): Int? = toOffset(read(offset, 4).u32(0))

    fun toOffset(address: Long): Int? = (address - BASE).takeIf { it in 0 until source.size }?.toInt()

    companion object {
        const val BASE = 0x08000000L
        private val LOGO_START = byteArrayOf(0x24, 0xFF.toByte(), 0xAE.toByte(), 0x51)

        fun isGba(source: ByteSource): Boolean =
            source.size >= 0xC0 && source.read(4, LOGO_START.size).contentEquals(LOGO_START)
    }
}
