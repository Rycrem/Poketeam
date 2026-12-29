package io.github.rycrem.poketeam.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import io.github.rycrem.poketeam.core.game.ExtractionResult
import io.github.rycrem.poketeam.core.game.GameProfile
import io.github.rycrem.poketeam.core.game.GameRegistry
import io.github.rycrem.poketeam.core.game.ProgressListener
import io.github.rycrem.poketeam.core.io.FileChannelSource
import io.github.rycrem.poketeam.core.io.GameRom
import io.github.rycrem.poketeam.core.model.GameData
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream

class RomException(message: String) : Exception(message)

/**
 * Données extraites de la ROM, stockées en JSON dans le stockage interne, plus une planche
 * d'icônes en PNG. La ROM elle-même n'est jamais copiée : elle est lue par accès aléatoire.
 */
class GameRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val root = File(context.filesDir, "games")

    private fun dir(profileId: String) = File(root, profileId).apply { mkdirs() }

    fun profile(id: String): GameProfile? = GameRegistry.byId(id)

    /** Ouvre la ROM via son descripteur (pas de copie), détecte le profil et extrait les données. */
    fun extract(uri: Uri, progress: ProgressListener): ExtractionResult {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: throw RomException("Impossible d'ouvrir la ROM")
        val channel = FileInputStream(pfd.fileDescriptor).channel
        val source = FileChannelSource(channel, pfd)
        if (source.size < 0x200) {
            source.close()
            throw RomException("Fichier trop petit pour être une ROM")
        }
        GameRom.open(source).use { rom ->
            val profile = GameRegistry.detect(rom)
                ?: throw RomException("Jeu non pris en charge (code ${rom.gameCode}, « ${rom.gameTitle} »).")
            val result = profile.extract(rom, progress)
            store(result)
            return result
        }
    }

    private fun store(result: ExtractionResult) {
        val d = dir(result.data.profileId)
        File(d, "data.json.tmp").apply { writeText(json.encodeToString(GameData.serializer(), result.data)) }
            .renameTo(File(d, "data.json"))
        result.icons?.let { sheet ->
            val bmp = Bitmap.createBitmap(sheet.pixels, sheet.width, sheet.height, Bitmap.Config.ARGB_8888)
            File(d, "icons.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
        }
    }

    fun load(profileId: String): GameData? {
        val f = File(dir(profileId), "data.json")
        if (!f.exists()) return null
        return runCatching { json.decodeFromString(GameData.serializer(), f.readText()) }
            .getOrNull()?.takeIf { it.formatVersion == GameData.FORMAT_VERSION }
    }

    fun loadIcons(profileId: String): Bitmap? {
        val f = File(dir(profileId), "icons.png")
        return if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
    }

    fun delete(profileId: String) { dir(profileId).deleteRecursively() }
}
