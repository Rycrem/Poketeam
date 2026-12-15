package io.github.rycrem.poketeam.core

import io.github.rycrem.poketeam.core.update.SemVer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerTest {
    @Test
    fun parses() {
        assertEquals(SemVer(1, 2, 0), SemVer.parse("v1.2.0"))
        assertEquals(SemVer(1, 2, 0), SemVer.parse("1.2"))
        assertEquals(SemVer(2, 0, 1, "beta.1"), SemVer.parse("2.0.1-beta.1"))
        assertNull(SemVer.parse("latest"))
    }

    @Test
    fun compares() {
        assertTrue(SemVer.isNewer("v1.2.0", "1.1.9"))
        assertTrue(SemVer.isNewer("v1.10.0", "1.9.0"))
        assertFalse(SemVer.isNewer("v1.2.0", "1.2.0"))
        assertFalse(SemVer.isNewer("v1.1.0", "1.2.0"))
        assertTrue(SemVer.isNewer("v1.2.0", "1.2.0-rc.1"))
        assertFalse(SemVer.isNewer("v1.2.0-rc.1", "1.2.0"))
        assertTrue(SemVer.isNewer("v1.2.0-rc.2", "1.2.0-rc.1"))
        assertFalse(SemVer.isNewer("nimportequoi", "1.0.0"))
        assertTrue(SemVer.isNewer("v0.1.0", "0.0.1-debug"))
    }
}
