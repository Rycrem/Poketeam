package io.github.rycrem.poketeam.core

import io.github.rycrem.poketeam.core.text.Gen4Charset
import io.github.rycrem.poketeam.core.text.Gen4Text
import org.junit.Assert.assertEquals
import org.junit.Test

class TextTest {
    private fun codes(s: String) = (s.map { Gen4Charset.codeOf(it)!! } + Gen4Charset.END).toIntArray()

    @Test
    fun charsetBasics() {
        assertEquals("0", Gen4Charset.charOf(0x121))
        assertEquals("A", Gen4Charset.charOf(0x12B))
        assertEquals("z", Gen4Charset.charOf(0x15E))
        assertEquals("é", Gen4Charset.charOf(0x188))
        assertEquals(" ", Gen4Charset.charOf(0x1DE))
        assertEquals("♀", Gen4Charset.charOf(0x1BC))
        assertEquals("Pk", Gen4Charset.charOf(0x1E0))
    }

    @Test
    fun decryptsEntries() {
        val entries = listOf(codes("BULBASAUR"), codes("Overgrow"), codes("Mr. Mime! é?"))
        val file = Gen4Text.encrypt(entries, seed = 0x1234)
        assertEquals(listOf("BULBASAUR", "Overgrow", "Mr. Mime! é?"), Gen4Text.decode(file))
    }

    @Test
    fun decodesCompressedStrings() {
        val compressed = Gen4Text.compress(codes("Roark"))
        val file = Gen4Text.encrypt(listOf(codes("Leader"), compressed), seed = 0xBEEF)
        val decoded = Gen4Text.decode(file)
        assertEquals("Leader", decoded[0])
        assertEquals("Roark", decoded[1])
    }

    @Test
    fun handlesVariablesAndNewlines() {
        val chars = intArrayOf(Gen4Charset.codeOf('A')!!, 0xFFFE, 0x0100, 1, 0, Gen4Charset.NEWLINE, Gen4Charset.codeOf('B')!!, 0xFFFF)
        assertEquals("A[…]\nB", Gen4Text.decodeEntry(chars))
    }

    @Test
    fun encodeRoundTrip() {
        val c = Gen4Charset.encode("Lucas", 8)
        assertEquals("Lucas", Gen4Charset.decode(c))
    }
}
