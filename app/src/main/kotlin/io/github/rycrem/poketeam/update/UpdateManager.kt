package io.github.rycrem.poketeam.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import io.github.rycrem.poketeam.BuildConfig
import io.github.rycrem.poketeam.core.update.SemVer
import io.github.rycrem.poketeam.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class ReleaseInfo(
    val version: String,
    val tag: String,
    val notes: String,
    val apkUrl: String?,
    val apkName: String?,
    val apkSize: Long,
    val sha256Url: String?,
)

sealed interface CheckResult {
    data class Available(val release: ReleaseInfo) : CheckResult
    data object UpToDate : CheckResult
    data class NoApk(val version: String) : CheckResult
    data class Failed(val message: String) : CheckResult
}

/** Mise à jour depuis les Releases GitHub (dépôt public, API sans jeton). */
class UpdateManager(private val context: Context, private val settings: Settings) {
    private val json = Json { ignoreUnknownKeys = true }
    val updatesDir: File get() = File(context.cacheDir, "updates")

    val installedVersion: String get() = BuildConfig.VERSION_NAME

    fun isCheckDue(now: Long = System.currentTimeMillis()): Boolean =
        settings.checkUpdatesOnLaunch && now - settings.lastUpdateCheck >= SIX_HOURS

    /** Supprime les APK téléchargés lors d'un lancement précédent. */
    fun cleanOldDownloads() {
        updatesDir.listFiles()?.forEach { it.delete() }
    }

    suspend fun check(manual: Boolean): CheckResult = withContext(Dispatchers.IO) {
        settings.lastUpdateCheck = System.currentTimeMillis()
        val url = URL("https://api.github.com/repos/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases/latest")
        val conn = try {
            (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000; readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "Poketeam-Android")
            }
        } catch (e: IOException) {
            return@withContext CheckResult.Failed("Pas de connexion réseau")
        }
        try {
            val code = conn.responseCode
            when (code) {
                200 -> Unit
                403, 429 -> return@withContext CheckResult.Failed("Limite de requêtes GitHub atteinte, réessayez plus tard")
                404 -> return@withContext CheckResult.Failed("Aucune version publiée pour l'instant")
                else -> return@withContext CheckResult.Failed("Réponse inattendue de GitHub ($code)")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val release = parse(json.parseToJsonElement(body).jsonObject)
            when {
                !SemVer.isNewer(release.tag, installedVersion) -> CheckResult.UpToDate
                !manual && settings.ignoredVersion == release.version -> CheckResult.UpToDate
                release.apkUrl == null -> CheckResult.NoApk(release.version)
                else -> CheckResult.Available(release)
            }
        } catch (e: IOException) {
            CheckResult.Failed("Pas de connexion réseau")
        } catch (e: Exception) {
            CheckResult.Failed("Réponse illisible : ${e.message}")
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(o: JsonObject): ReleaseInfo {
        val tag = o["tag_name"]?.jsonPrimitive?.content ?: throw IOException("tag_name absent")
        val assets = o["assets"]?.jsonArray?.map { it.jsonObject } ?: emptyList()
        fun name(a: JsonObject) = a["name"]?.jsonPrimitive?.content ?: ""
        fun url(a: JsonObject) = a["browser_download_url"]?.jsonPrimitive?.content
        val apk = assets.firstOrNull { name(it).endsWith(".apk") }
        val sha = apk?.let { a -> assets.firstOrNull { name(it) == name(a) + ".sha256" } } ?: assets.firstOrNull { name(it).endsWith(".sha256") }
        return ReleaseInfo(
            version = tag.removePrefix("v").removePrefix("V"),
            tag = tag,
            notes = o["body"]?.jsonPrimitive?.content.orEmpty(),
            apkUrl = apk?.let(::url),
            apkName = apk?.let(::name),
            apkSize = apk?.get("size")?.jsonPrimitive?.longOrNull ?: -1,
            sha256Url = sha?.let(::url),
        )
    }

    /** Télécharge l'APK dans cacheDir/updates et vérifie son SHA-256. */
    suspend fun download(release: ReleaseInfo, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val apkUrl = release.apkUrl ?: throw IOException("La version ne contient pas d'APK")
        updatesDir.mkdirs()
        val target = File(updatesDir, release.apkName ?: "app-${release.version}.apk")
        val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Poketeam-Android")
        }
        try {
            if (conn.responseCode !in 200..299) throw IOException("Téléchargement refusé (${conn.responseCode})")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
            val digest = MessageDigest.getInstance("SHA-256")
            conn.inputStream.use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var read = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        read += n
                        if (total > 0) onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            val expected = release.sha256Url?.let { fetchText(it) }?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.lowercase()
            if (expected == null || expected != actual) {
                target.delete()
                throw IOException(if (expected == null) "Empreinte SHA-256 absente : mise à jour annulée" else "L'empreinte SHA-256 ne correspond pas : fichier supprimé")
            }
            target
        } catch (e: Exception) {
            target.delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchText(url: String): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 15_000; instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Poketeam-Android")
        }
        try {
            if (c.responseCode !in 200..299) throw IOException("Empreinte SHA-256 introuvable (${c.responseCode})")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun unknownSourcesIntent(): Intent =
        Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Installation par session PackageInstaller ; la confirmation est affichée par [InstallResultReceiver]. */
    fun install(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_UPDATE_CURRENT
            val intent = Intent(context, InstallResultReceiver::class.java).setPackage(context.packageName)
            val pending = PendingIntent.getBroadcast(context, id, intent, flags)
            session.commit(pending.intentSender)
        }
    }

    companion object {
        const val SIX_HOURS = 6 * 60 * 60 * 1000L
    }
}
