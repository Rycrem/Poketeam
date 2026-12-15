package io.github.rycrem.poketeam.games.platinum

import io.github.rycrem.poketeam.core.game.IconSheet
import io.github.rycrem.poketeam.core.io.ascii
import io.github.rycrem.poketeam.core.io.indexOf
import io.github.rycrem.poketeam.core.io.u16
import io.github.rycrem.poketeam.core.io.u8
import io.github.rycrem.poketeam.core.nds.NdsRom

/**
 * Icônes : entrée 0 de pl_poke_icon.narc = NCLR (bloc « TTLP », BGR555 à +0x18, 3 palettes de 16),
 * entrée 7+s = NCGR de l'espèce s (bloc « RAHC », données 4 bpp à +0x20, tuiles 8×8 sur 4 de large).
 * Index de palette par espèce : tableau d'u8 dans l'ARM9, retrouvé par signature.
 */
object PlatinumIcons {
    const val CELL = 32
    const val COLUMNS = 32

    fun findPaletteTable(arm9: ByteArray): Int? {
        val sig = PlatinumLayout.ICON_PALETTE_SIGNATURE
        val d = PlatinumLayout.ARM9_ICON_PALETTES
        if (d + 1 + sig.size <= arm9.size && (sig.indices).all { arm9[d + 1 + it] == sig[it] }) return d
        val found = arm9.indexOf(sig)
        return if (found >= 1) found - 1 else null
    }

    fun readPalettes(nclr: ByteArray): List<IntArray> {
        val off = findBlock(nclr, "TTLP") ?: throw IllegalStateException("bloc TTLP absent")
        val base = off + 0x18
        val count = ((nclr.size - base) / 32).coerceIn(1, 16)
        return (0 until count).map { p ->
            IntArray(16) { c ->
                val v = nclr.u16(base + p * 32 + c * 2)
                if (c == 0) 0 else bgr555ToArgb(v)
            }
        }
    }

    fun bgr555ToArgb(v: Int): Int {
        val r = (v and 31) * 255 / 31
        val g = ((v shr 5) and 31) * 255 / 31
        val b = ((v shr 10) and 31) * 255 / 31
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** Premier cadre 32×32 d'un NCGR 4 bpp (tuiles 8×8, 4 tuiles de large). */
    fun decodeIcon(ncgr: ByteArray, palette: IntArray): IntArray {
        val off = findBlock(ncgr, "RAHC") ?: throw IllegalStateException("bloc RAHC absent")
        val data = off + 0x20
        val px = IntArray(CELL * CELL)
        for (tile in 0 until 16) {
            val tx = (tile % 4) * 8
            val ty = (tile / 4) * 8
            for (y in 0 until 8) for (x in 0 until 8 step 2) {
                val idx = data + tile * 32 + y * 4 + x / 2
                if (idx >= ncgr.size) continue
                val byte = ncgr.u8(idx)
                px[(ty + y) * CELL + tx + x] = palette[byte and 0xF]
                px[(ty + y) * CELL + tx + x + 1] = palette[byte shr 4]
            }
        }
        return px
    }

    private fun findBlock(b: ByteArray, magic: String): Int? {
        // Les blocs suivent l'en-tête de 0x10 octets ; on cherche le magique par sécurité.
        if (b.size >= 0x14 && b.ascii(0x10, 4) == magic) return 0x10
        val i = b.indexOf(magic.toByteArray(Charsets.US_ASCII))
        return if (i >= 0) i else null
    }

    fun extract(rom: NdsRom, arm9: ByteArray, speciesCount: Int, progress: (Float) -> Unit): IconSheet {
        val narc = rom.narc(PlatinumLayout.ICONS)
        val palettes = readPalettes(narc.file(0))
        val table = findPaletteTable(arm9) ?: throw IllegalStateException("table des palettes d'icônes introuvable")
        val rows = (speciesCount + COLUMNS - 1) / COLUMNS
        val width = COLUMNS * CELL
        val height = rows * CELL
        val sheet = IntArray(width * height)
        for (s in 0 until speciesCount) {
            if (s % 50 == 0) progress(s.toFloat() / speciesCount)
            val entry = 7 + s
            if (entry >= narc.count) break
            val palIdx = if (table + s < arm9.size) arm9.u8(table + s) else 0
            val icon = runCatching { decodeIcon(narc.file(entry), palettes[palIdx.coerceIn(0, palettes.size - 1)]) }.getOrNull() ?: continue
            val cx = (s % COLUMNS) * CELL
            val cy = (s / COLUMNS) * CELL
            for (y in 0 until CELL) System.arraycopy(icon, y * CELL, sheet, (cy + y) * width + cx, CELL)
        }
        return IconSheet(width, height, CELL, COLUMNS, sheet)
    }
}
