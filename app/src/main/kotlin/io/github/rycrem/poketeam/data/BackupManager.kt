package io.github.rycrem.poketeam.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.text.Normalizer

@Serializable
data class BackupEntry(
    val fileName: String,
    val game: String,
    val number: Int,
    val createdAt: Long,
    val reason: String,
    val size: Long,
    val sha256: String,
    /** Checksums de la save valides au moment de la copie. */
    val valid: Boolean,
    val originalName: String? = null,
)

/**
 * Sauvegardes automatiques de la save : `backup_<jeu>_<n>.<ext>` dans le stockage de l'app.
 * Une copie est faite dès l'ajout de la save, à chaque changement détecté, et avant toute écriture.
 */
class BackupManager(context: Context) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    val dir = File(context.filesDir, "backups").apply { mkdirs() }
    private val indexFile = File(dir, "index.json")

    @Synchronized
    fun list(): List<BackupEntry> {
        if (!indexFile.exists()) return emptyList()
        return runCatching { json.decodeFromString(ListSerializer(BackupEntry.serializer()), indexFile.readText()) }
            .getOrDefault(emptyList())
            .filter { File(dir, it.fileName).exists() }
            .sortedByDescending { it.createdAt }
    }

    private fun writeIndex(entries: List<BackupEntry>) {
        val tmp = File(dir, "index.json.tmp")
        tmp.writeText(json.encodeToString(ListSerializer(BackupEntry.serializer()), entries))
        tmp.renameTo(indexFile)
    }

    /**
     * Copie la save. Si [skipIfSameAsLatest] et que le contenu est identique à la dernière copie
     * de ce jeu, rien n'est fait. Renvoie l'entrée créée (ou la dernière identique).
     */
    @Synchronized
    fun backup(bytes: ByteArray, gameName: String, originalName: String?, reason: String, valid: Boolean, skipIfSameAsLatest: Boolean = true): BackupEntry {
        val slug = slug(gameName)
        val hash = sha256(bytes)
        val entries = list()
        val mine = entries.filter { it.game == slug }
        if (skipIfSameAsLatest) mine.maxByOrNull { it.createdAt }?.let { if (it.sha256 == hash) return it }
        val number = (mine.maxOfOrNull { it.number } ?: 0) + 1
        val ext = originalName?.substringAfterLast('.', "")?.lowercase()?.takeIf { it == "sav" || it == "dsv" } ?: "sav"
        val name = "backup_${slug}_$number.$ext"
        File(dir, name).writeBytes(bytes)
        val entry = BackupEntry(name, slug, number, System.currentTimeMillis(), reason, bytes.size.toLong(), hash, valid, originalName)
        var all = entries + entry
        // On garde au plus MAX copies par jeu (la première, faite à l'ajout, est toujours conservée)
        val mineAll = all.filter { it.game == slug }.sortedBy { it.number }
        if (mineAll.size > MAX_PER_GAME) {
            val removable = mineAll.drop(1).take(mineAll.size - MAX_PER_GAME)
            removable.forEach { File(dir, it.fileName).delete() }
            all = all - removable.toSet()
        }
        writeIndex(all)
        return entry
    }

    fun file(entry: BackupEntry): File = File(dir, entry.fileName)

    fun read(entry: BackupEntry): ByteArray = file(entry).readBytes()

    @Synchronized
    fun delete(entry: BackupEntry) {
        file(entry).delete()
        writeIndex(list().filter { it.fileName != entry.fileName })
    }

    /** Dernière copie valide (checksums corrects) pour ce jeu : utile pour réparer une save endommagée. */
    fun latestValid(gameName: String): BackupEntry? = list().filter { it.game == slug(gameName) && it.valid }.maxByOrNull { it.createdAt }

    companion object {
        const val MAX_PER_GAME = 50

        fun slug(name: String): String =
            Normalizer.normalize(name, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
                .lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "jeu" }

        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
