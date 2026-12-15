package io.github.rycrem.poketeam.core.nds

import io.github.rycrem.poketeam.core.io.ByteSource
import io.github.rycrem.poketeam.core.io.ascii
import io.github.rycrem.poketeam.core.io.u32

/**
 * Archive NARC : en-tête « NARC » (0x10 octets), bloc BTAF (table des fichiers),
 * BTNF (noms, ignoré), puis GMIF (données à +8).
 * Lecture paresseuse : seule la table est lue à l'ouverture.
 */
class Narc private constructor(private val source: ByteSource, private val starts: LongArray, private val ends: LongArray, private val dataBase: Long) {
    val count: Int get() = starts.size

    fun size(index: Int): Int = (ends[index] - starts[index]).toInt()

    fun file(index: Int): ByteArray {
        require(index in 0 until count) { "Entrée NARC $index hors limites ($count)" }
        return source.read(dataBase + starts[index], size(index))
    }

    companion object {
        fun open(source: ByteSource): Narc {
            val head = source.read(0, 0x10)
            val magic = head.ascii(0, 4)
            require(magic == "NARC") { "Pas une archive NARC ($magic)" }
            val btafHead = source.read(0x10, 12)
            require(btafHead.ascii(0, 4) == "BTAF") { "Bloc BTAF absent" }
            val btafSize = btafHead.u32(4)
            val count = (btafHead.u32(8) and 0xFFFF).toInt()
            val table = source.read(0x1C, count * 8)
            val starts = LongArray(count) { table.u32(it * 8) }
            val ends = LongArray(count) { table.u32(it * 8 + 4) }
            val btnfOff = 0x10 + btafSize
            val btnf = source.read(btnfOff, 8)
            require(btnf.ascii(0, 4) == "BTNF") { "Bloc BTNF absent" }
            val gmifOff = btnfOff + btnf.u32(4)
            val gmif = source.read(gmifOff, 4)
            require(gmif.ascii(0, 4) == "GMIF") { "Bloc GMIF absent" }
            return Narc(source, starts, ends, gmifOff + 8)
        }

        fun open(data: ByteArray): Narc = open(io.github.rycrem.poketeam.core.io.ByteArraySource(data))
    }
}
