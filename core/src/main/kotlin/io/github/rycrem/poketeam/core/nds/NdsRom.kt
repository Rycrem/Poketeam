package io.github.rycrem.poketeam.core.nds

import io.github.rycrem.poketeam.core.io.ByteSource
import io.github.rycrem.poketeam.core.io.GameRom
import io.github.rycrem.poketeam.core.io.ascii
import io.github.rycrem.poketeam.core.io.u16
import io.github.rycrem.poketeam.core.io.u32
import io.github.rycrem.poketeam.core.io.u8

/** Entrée de la table des overlays ARM9 (32 octets). */
data class Overlay(val id: Int, val ramAddress: Long, val ramSize: Long, val fileId: Int, val compressed: Boolean)

/**
 * ROM Nintendo DS lue par accès aléatoire. En-tête :
 * 0x0C code jeu, 0x20 offset ARM9, 0x28 adresse RAM ARM9, 0x2C taille ARM9,
 * 0x40/0x44 FNT, 0x48/0x4C FAT, 0x50/0x54 table des overlays ARM9.
 */
class NdsRom(override val source: ByteSource) : GameRom {
    val header: ByteArray = source.read(0, 0x200)
    override val gameTitle: String = header.ascii(0, 12).trimEnd('\u0000', ' ')
    override val gameCode: String = header.ascii(0x0C, 4)
    val arm9Offset: Long = header.u32(0x20)
    val arm9RamAddress: Long = header.u32(0x28)
    val arm9Size: Int = header.u32(0x2C).toInt()
    private val fntOffset = header.u32(0x40)
    private val fntSize = header.u32(0x44).toInt()
    private val fatOffset = header.u32(0x48)
    private val fatSize = header.u32(0x4C).toInt()
    private val ovtOffset = header.u32(0x50)
    private val ovtSize = header.u32(0x54).toInt()

    private val fat: ByteArray by lazy { source.read(fatOffset, fatSize) }
    val fileCount: Int get() = fatSize / 8

    /** Chemin complet (« a/b/c.narc ») → id de fichier. */
    val paths: Map<String, Int> by lazy { parseFnt() }

    val overlays: List<Overlay> by lazy {
        if (ovtSize <= 0) emptyList() else {
            val t = source.read(ovtOffset, ovtSize)
            (0 until ovtSize / 32).map { i ->
                val o = i * 32
                val flags = t.u32(o + 0x1C)
                Overlay(
                    id = t.u32(o).toInt(),
                    ramAddress = t.u32(o + 4),
                    ramSize = t.u32(o + 8),
                    fileId = t.u32(o + 0x18).toInt(),
                    compressed = (flags shr 24) and 1L == 1L,
                )
            }
        }
    }

    /** ARM9 décompressé (BLZ) si nécessaire. */
    val arm9: ByteArray by lazy { loadArm9() }

    fun fileRange(id: Int): Pair<Long, Long> {
        require(id in 0 until fileCount) { "Fichier $id hors limites" }
        return fat.u32(id * 8) to fat.u32(id * 8 + 4)
    }

    fun fileSource(id: Int): ByteSource {
        val (s, e) = fileRange(id)
        return source.slice(s, e - s)
    }

    fun readFile(id: Int): ByteArray {
        val (s, e) = fileRange(id)
        return source.read(s, (e - s).toInt())
    }

    fun fileId(path: String): Int? = paths[path.trimStart('/')]

    fun narc(path: String): Narc {
        val id = fileId(path) ?: throw IllegalArgumentException("Fichier introuvable dans la ROM : $path")
        return Narc.open(fileSource(id))
    }

    fun hasFile(path: String) = fileId(path) != null

    fun overlayData(overlay: Overlay): ByteArray {
        val raw = readFile(overlay.fileId)
        return if (overlay.compressed && Blz.isCompressed(raw)) Blz.decompress(raw) else raw
    }

    private fun loadArm9(): ByteArray {
        val raw = source.read(arm9Offset, arm9Size)
        // Pied « nitrocode » juste après l'ARM9 : 0xDEC00621, offset des paramètres du module.
        val compressedEnd = runCatching {
            val footer = source.read(arm9Offset + arm9Size, 12)
            if (footer.u32(0) != 0xDEC00621L) return@runCatching 0L
            val paramsOff = footer.u32(4).toInt()
            if (paramsOff + 0x18 > raw.size) 0L else raw.u32(paramsOff + 0x14)
        }.getOrDefault(0L)
        if (compressedEnd == 0L) return raw
        val end = (compressedEnd - arm9RamAddress).toInt()
        if (end <= 0 || end > raw.size) return raw
        val part = raw.copyOfRange(0, end)
        if (!Blz.isCompressed(part)) return raw
        return Blz.decompress(part) + raw.copyOfRange(end, raw.size)
    }

    private fun parseFnt(): Map<String, Int> {
        val fnt = source.read(fntOffset, fntSize)
        val dirCount = fnt.u16(6)
        val result = HashMap<String, Int>()
        fun walk(dirIndex: Int, prefix: String, depth: Int) {
            if (depth > 32 || dirIndex >= dirCount) return
            val base = dirIndex * 8
            var p = fnt.u32(base).toInt()
            var fileId = fnt.u16(base + 4)
            while (p < fnt.size) {
                val len = fnt.u8(p++)
                if (len == 0) break
                val nameLen = len and 0x7F
                val name = fnt.ascii(p, nameLen); p += nameLen
                if (len and 0x80 != 0) {
                    val sub = fnt.u16(p) and 0x0FFF; p += 2
                    walk(sub, "$prefix$name/", depth + 1)
                } else {
                    result["$prefix$name"] = fileId++
                }
            }
        }
        walk(0, "", 0)
        return result
    }
}
