package io.github.rycrem.poketeam.games.platinum

import io.github.rycrem.poketeam.core.io.u8
import io.github.rycrem.poketeam.core.model.TypeChart
import io.github.rycrem.poketeam.core.nds.NdsRom

/**
 * Recherche de la table des types gen 4 : triplets (attaquant, défenseur, multiplicateur 0/5/20),
 * séparateur 0xFE (Clairvoyance), fin 0xFF 0xFF. Cherchée dans l'ARM9 puis dans les overlays
 * (décompressés si besoin).
 */
object TypeChartScanner {
    const val MIN_ENTRIES = 60

    data class Found(val triplets: List<Triple<Int, Int, Int>>, val offset: Int)

    fun find(rom: NdsRom, typeCount: Int): TypeChart? {
        val n = if (typeCount in 17..32) typeCount else 18
        scan(rom.arm9, n)?.let { return toChart(it.triplets, n) }
        // Les overlays de combat sont en général parmi les premiers ; on les parcourt tous
        for (ov in rom.overlays) {
            val data = runCatching { rom.overlayData(ov) }.getOrNull() ?: continue
            scan(data, n)?.let { return toChart(it.triplets, n) }
        }
        return null
    }

    fun toChart(triplets: List<Triple<Int, Int, Int>>, n: Int): TypeChart {
        val cells = MutableList(n * n) { 10 }
        triplets.forEach { (a, d, m) -> cells[a * n + d] = when (m) { 0 -> 0; 5 -> 5; 20 -> 20; else -> 10 } }
        return TypeChart(n, cells)
    }

    fun scan(data: ByteArray, typeCount: Int): Found? {
        var i = 0
        val last = data.size - 3
        while (i <= last) {
            val r = tryParse(data, i, typeCount)
            if (r != null) return Found(r, i)
            i++
        }
        return null
    }

    private fun validTriplet(a: Int, d: Int, m: Int, n: Int) = a < n && d < n && (m == 0 || m == 5 || m == 20)

    private fun tryParse(b: ByteArray, start: Int, n: Int): List<Triple<Int, Int, Int>>? {
        // Test rapide sur le premier triplet
        if (!validTriplet(b.u8(start), b.u8(start + 1), b.u8(start + 2), n)) return null
        val out = ArrayList<Triple<Int, Int, Int>>()
        var o = start
        var separators = 0
        while (o + 2 < b.size) {
            val a = b.u8(o); val d = b.u8(o + 1); val m = b.u8(o + 2)
            when {
                a == 0xFF && d == 0xFF -> return if (out.size >= MIN_ENTRIES && out.distinctBy { it.first to it.second }.size == out.size) out else null
                a == 0xFE -> { if (++separators > 1) return null }
                validTriplet(a, d, m, n) -> out += Triple(a, d, m)
                else -> return null
            }
            o += 3
            if (out.size > n * n) return null
        }
        return null
    }
}
