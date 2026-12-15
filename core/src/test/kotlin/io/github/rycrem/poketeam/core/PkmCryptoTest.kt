package io.github.rycrem.poketeam.core

import io.github.rycrem.poketeam.core.io.put16
import io.github.rycrem.poketeam.core.io.put32
import io.github.rycrem.poketeam.core.io.u16
import io.github.rycrem.poketeam.core.pkm.Gen4Crypto
import io.github.rycrem.poketeam.core.pkm.Gen4PokemonCodec
import io.github.rycrem.poketeam.core.text.Gen4Charset
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PkmCryptoTest {
    /** Fabrique un Pokémon d'équipe déchiffré (blocs ABCD). */
    private fun sample(pid: Long = 0x5A3B1C7DL): ByteArray {
        val d = ByteArray(Gen4Crypto.PARTY_SIZE)
        d.put32(0, pid)
        d.put16(0x08, 5) // espèce
        d.put16(0x0A, 1) // objet
        d.put16(0x0C, 12345); d.put16(0x0E, 54321)
        d.put32(0x10, 12000)
        d[0x14] = 70; d[0x15] = 2
        for (i in 0 until 6) d[0x18 + i] = (i * 10).toByte()
        d.put16(0x28, 1); d.put16(0x2A, 5)
        d[0x30] = 35; d[0x31] = 10
        var iv = 0L
        listOf(31, 30, 29, 28, 27, 26).forEachIndexed { i, v -> iv = iv or (v.toLong() shl (5 * i)) }
        d.put32(0x38, iv)
        val nick = Gen4Charset.encode("DRAKE", 11)
        for (i in 0 until 11) d.put16(0x48 + i * 2, nick[i])
        val ot = Gen4Charset.encode("Lucas", 8)
        for (i in 0 until 8) d.put16(0x68 + i * 2, ot[i])
        d[0x88 + 4] = 30
        d.put16(0x88 + 6, 100); d.put16(0x88 + 8, 110)
        d.put16(6, Gen4Crypto.checksum(d))
        return d
    }

    @Test
    fun encryptThenDecrypt() {
        val dec = sample()
        val enc = Gen4Crypto.encrypt(dec)
        assertFalse(enc.contentEquals(dec))
        val back = Gen4Crypto.decrypt(enc)
        assertArrayEquals(dec, back)
        assertTrue(Gen4Crypto.isChecksumValid(back))
    }

    @Test
    fun checksumIsSumOfWords() {
        val dec = sample()
        var sum = 0
        for (o in 8 until 136 step 2) sum += dec.u16(o)
        assertEquals(sum and 0xFFFF, dec.u16(6))
    }

    @Test
    fun allShuffleOrdersRoundTrip() {
        for (k in 0 until 24) {
            val pid = (k.toLong() shl 13) or 0x10000000L
            val dec = sample(pid)
            assertArrayEquals("ordre $k", dec, Gen4Crypto.decrypt(Gen4Crypto.encrypt(dec)))
        }
    }

    @Test
    fun encryptedRoundTripIsByteIdentical() {
        val stored = Gen4Crypto.encrypt(sample())
        val again = Gen4Crypto.encrypt(Gen4Crypto.decrypt(stored))
        assertArrayEquals(stored, again)
        // Via le modèle commun : décoder puis réencoder ne change aucun octet
        val codec = Gen4PokemonCodec()
        val p = codec.decode(Gen4Crypto.decrypt(stored), TestGame.game())
        assertArrayEquals(stored, Gen4Crypto.encrypt(codec.encode(p, true)))
    }

    @Test
    fun decodesFields() {
        val p = Gen4PokemonCodec().decode(sample(), TestGame.game())
        assertEquals(5, p.species)
        assertEquals("DRAKE", p.nickname)
        assertEquals("Lucas", p.otName)
        assertEquals(listOf(31, 30, 29, 28, 27, 26), p.ivs)
        assertEquals(listOf(1, 5, 0, 0), p.moves)
        assertEquals(30, p.level)
        assertEquals(12345, p.tid)
        assertEquals((0x5A3B1C7DL % 25).toInt(), p.nature)
    }
}
