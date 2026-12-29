package io.github.rycrem.poketeam.core.io

import io.github.rycrem.poketeam.core.gba.GbaRom
import io.github.rycrem.poketeam.core.nds.NdsRom
import java.io.Closeable

/** ROM ouverte en lecture, quelle que soit la console. */
interface GameRom : Closeable {
    val source: ByteSource
    val gameTitle: String
    val gameCode: String

    override fun close() = source.close()

    companion object {
        /** Reconnaît la console d'après l'en-tête (le logo Nintendo est à 0x04 sur GBA). */
        fun open(source: ByteSource): GameRom = if (GbaRom.isGba(source)) GbaRom(source) else NdsRom(source)
    }
}
