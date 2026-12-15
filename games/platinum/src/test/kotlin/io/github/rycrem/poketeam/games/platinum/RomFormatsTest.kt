package io.github.rycrem.poketeam.games.platinum

import io.github.rycrem.poketeam.core.io.ByteArraySource
import io.github.rycrem.poketeam.core.io.put16
import io.github.rycrem.poketeam.core.io.put32
import io.github.rycrem.poketeam.core.model.EncounterMethod
import io.github.rycrem.poketeam.core.nds.Narc
import io.github.rycrem.poketeam.core.nds.NdsRom
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class RomFormatsTest {
    fun narc(files: List<ByteArray>): ByteArray {
        val btafSize = 12 + files.size * 8
        val gmifData = files.fold(ByteArray(0)) { a, f -> a + f }
        val total = 0x10 + btafSize + 0x10 + 8 + gmifData.size
        val b = ByteArray(total)
        "NARC".forEachIndexed { i, c -> b[i] = c.code.toByte() }
        b.put32(8, total.toLong())
        "BTAF".forEachIndexed { i, c -> b[0x10 + i] = c.code.toByte() }
        b.put32(0x14, btafSize.toLong()); b.put32(0x18, files.size.toLong())
        var off = 0
        files.forEachIndexed { i, f -> b.put32(0x1C + i * 8, off.toLong()); b.put32(0x20 + i * 8, (off + f.size).toLong()); off += f.size }
        val btnf = 0x10 + btafSize
        "BTNF".forEachIndexed { i, c -> b[btnf + i] = c.code.toByte() }
        b.put32(btnf + 4, 0x10)
        val gmif = btnf + 0x10
        "GMIF".forEachIndexed { i, c -> b[gmif + i] = c.code.toByte() }
        b.put32(gmif + 4, (8 + gmifData.size).toLong())
        System.arraycopy(gmifData, 0, b, gmif + 8, gmifData.size)
        return b
    }

    @Test
    fun readsNarc() {
        val n = Narc.open(narc(listOf(byteArrayOf(1, 2, 3), byteArrayOf(), byteArrayOf(9))))
        assertEquals(3, n.count)
        assertArrayEquals(byteArrayOf(1, 2, 3), n.file(0))
        assertArrayEquals(byteArrayOf(9), n.file(2))
    }

    @Test
    fun readsRomFileSystem() {
        val file = narc(listOf(byteArrayOf(42)))
        val rom = ByteArray(0x1000)
        "CPUE".forEachIndexed { i, c -> rom[0x0C + i] = c.code.toByte() }
        // FNT à 0x400 : racine (sous-table à 0x10, premier fichier 0, 2 dossiers), dossier 1 « poketool »
        val fnt = 0x400
        rom.put32(fnt, 0x10); rom.put16(fnt + 4, 0); rom.put16(fnt + 6, 2)
        rom.put32(fnt + 8, 0x1C); rom.put16(fnt + 12, 0); rom.put16(fnt + 14, 0xF000)
        var p = fnt + 0x10
        rom[p++] = (0x80 or 8).toByte(); "poketool".forEach { rom[p++] = it.code.toByte() }; rom.put16(p, 0xF001); p += 2
        rom[p++] = 0
        p = fnt + 0x1C
        rom[p++] = 6; "x.narc".forEach { rom[p++] = it.code.toByte() }
        rom[p++] = 0
        rom.put32(0x40, fnt.toLong()); rom.put32(0x44, 0x40)
        val fat = 0x500
        rom.put32(0x48, fat.toLong()); rom.put32(0x4C, 8)
        val data = 0x600
        System.arraycopy(file, 0, rom, data, file.size)
        rom.put32(fat, data.toLong()); rom.put32(fat + 4, (data + file.size).toLong())
        val nds = NdsRom(ByteArraySource(rom))
        assertEquals("CPUE", nds.gameCode)
        assertEquals(mapOf("poketool/x.narc" to 0), nds.paths)
        assertArrayEquals(byteArrayOf(42), nds.narc("poketool/x.narc").file(0))
    }

    @Test
    fun parsesEncountersAndHidesIdenticalReplacements() {
        val b = ByteArray(424)
        b.put32(0, 30)
        for (i in 0 until 12) { b.put32(4 + i * 8, (10 + i).toLong()); b.put32(8 + i * 8, (100 + i).toLong()) }
        b.put32(0x64, 100) // essaim identique au créneau 0 → masqué
        b.put32(0x68, 300) // essaim différent sur le créneau 1
        b.put32(0x74, 102) // nuit identique au créneau 2 → masqué
        b.put32(0xCC, 10)
        for (i in 0 until 5) { b[0xD0 + i * 8] = 30; b[0xD1 + i * 8] = 20; b.put32(0xD4 + i * 8, 200) }
        val list = EncounterParser.parse(b)
        assertEquals(12, list.count { it.method == EncounterMethod.GRASS })
        val swarm = list.filter { it.method == EncounterMethod.SWARM }
        assertEquals(1, swarm.size); assertEquals(300, swarm[0].species); assertEquals(11, swarm[0].minLevel)
        assertEquals(0, list.count { it.method == EncounterMethod.NIGHT })
        val surf = list.single { it.method == EncounterMethod.SURF }
        assertEquals(100, surf.rate); assertEquals(20, surf.minLevel); assertEquals(30, surf.maxLevel)
    }

    @Test
    fun findsTypeChartTriplets() {
        val triplets = ArrayList<Int>()
        for (a in 0 until 18) for (d in 0 until 4) triplets += listOf(a, d, if ((a + d) % 2 == 0) 20 else 5)
        val bytes = ByteArray(50) { 0x77 } + triplets.map { it.toByte() }.toByteArray() +
            byteArrayOf(0xFE.toByte(), 0xFE.toByte(), 0, 0, 7, 0, 0xFF.toByte(), 0xFF.toByte(), 0) + ByteArray(10)
        val found = TypeChartScanner.scan(bytes, 18)
        assertNotNull(found)
        assertEquals(50, found!!.offset)
        val chart = TypeChartScanner.toChart(found.triplets, 18)
        assertEquals(20, chart.factor(0, 0)); assertEquals(5, chart.factor(0, 1)); assertEquals(0, chart.factor(0, 7)); assertEquals(10, chart.factor(0, 9))
    }

    @Test
    fun findsTmTableBySignature() {
        val arm9 = ByteArray(0x2000)
        val start = 0x1000
        for (i in 0 until 92) arm9.put16(start + i * 2, 300 + i)
        PlatinumLayout.HM_SIGNATURE.forEachIndexed { i, v -> arm9.put16(start + 184 + i * 2, v) }
        val ex = PlatinumRomExtractor(NdsRom(ByteArraySource(ByteArray(0x200))), "t", "t")
        val m = ex.findMachines(arm9)
        assertEquals(100, m.size); assertEquals(300, m[0]); assertEquals(431, m[99])
    }

    @Test
    fun decodesIconTiles() {
        val ncgr = ByteArray(0x30 + 512)
        "RAHC".forEachIndexed { i, c -> ncgr[0x10 + i] = c.code.toByte() }
        ncgr[0x30] = 0x21 // premier pixel = couleur 1, second = couleur 2
        val pal = IntArray(16) { if (it == 0) 0 else 0xFF000000.toInt() or it }
        val px = PlatinumIcons.decodeIcon(ncgr, pal)
        assertEquals(0xFF000001.toInt(), px[0]); assertEquals(0xFF000002.toInt(), px[1]); assertEquals(0, px[2])
        assertEquals(0xFFFF0000.toInt(), PlatinumIcons.bgr555ToArgb(31))
    }
}

class RegistryTest {
    @Test
    fun profilesAreDiscoveredByServiceLoader() {
        val ids = io.github.rycrem.poketeam.core.game.GameRegistry.profiles.map { it.id }.toSet()
        assertEquals(setOf("platinum", "renegade-platinum"), ids)
        assertNotNull(io.github.rycrem.poketeam.core.game.GameRegistry.byId("renegade-platinum")?.saveWriter)
    }
}
