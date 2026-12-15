package io.github.rycrem.poketeam

import io.github.rycrem.poketeam.data.BackupManager
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupNamingTest {
    @Test
    fun gameSlug() {
        assertEquals("pokemon-renegade-platinum", BackupManager.slug("Pokémon Renegade Platinum"))
        assertEquals("pokemon-platine", BackupManager.slug("Pokémon Platine"))
        assertEquals("jeu", BackupManager.slug("???"))
    }

    @Test
    fun sha256() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", BackupManager.sha256("abc".toByteArray()))
    }
}
