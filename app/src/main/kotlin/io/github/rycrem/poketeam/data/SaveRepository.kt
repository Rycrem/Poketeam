package io.github.rycrem.poketeam.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.IOException

data class FileMeta(val name: String?, val size: Long, val lastModified: Long)

/** Accès à la save via le Storage Access Framework (URI persistante, jamais de chemin direct). */
class SaveRepository(private val context: Context, private val settings: Settings) {
    private val resolver get() = context.contentResolver

    val uri: Uri? get() = settings.saveUri?.let(Uri::parse)

    /** Garde l'URI avec takePersistableUriPermission (lecture + écriture si accordée). */
    fun remember(uri: Uri) {
        val rw = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            resolver.takePersistableUriPermission(uri, rw)
        } catch (_: SecurityException) {
            runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        val meta = meta(uri)
        settings.saveUri = uri.toString()
        settings.saveName = meta.name
        settings.saveSize = meta.size
        settings.saveLastModified = meta.lastModified
    }

    fun forget() {
        uri?.let { u -> runCatching { resolver.releasePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } }
        settings.saveUri = null
        settings.saveName = null
    }

    fun canWrite(): Boolean {
        val u = uri ?: return false
        return resolver.persistedUriPermissions.any { it.uri == u && it.isWritePermission }
    }

    fun meta(uri: Uri): FileMeta {
        var name: String? = null; var size = -1L; var modified = -1L
        runCatching {
            resolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) }
                    c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { if (!c.isNull(it)) size = c.getLong(it) }
                    c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED).takeIf { it >= 0 }?.let { if (!c.isNull(it)) modified = c.getLong(it) }
                }
            }
        }
        return FileMeta(name, size, modified)
    }

    /** Vrai si la date de modification ou la taille a changé depuis le dernier chargement. */
    fun hasChangedSinceLastLoad(): Boolean {
        val u = uri ?: return false
        val m = meta(u)
        return m.size != settings.saveSize || m.lastModified != settings.saveLastModified
    }

    fun markLoaded() {
        val u = uri ?: return
        val m = meta(u)
        settings.saveSize = m.size
        settings.saveLastModified = m.lastModified
    }

    fun read(uri: Uri): ByteArray =
        resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("Impossible de lire la save")

    /** Réécrit le fichier d'origine (troncature puis écriture). */
    fun write(uri: Uri, bytes: ByteArray) {
        val stream = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: resolver.openOutputStream(uri, "w")
            ?: throw IOException("Impossible d'ouvrir la save en écriture")
        stream.use { it.write(bytes); it.flush() }
    }
}
