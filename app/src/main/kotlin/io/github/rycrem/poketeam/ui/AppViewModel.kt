package io.github.rycrem.poketeam.ui

import android.app.Application
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.rycrem.poketeam.PoketeamApp
import io.github.rycrem.poketeam.core.analysis.TeamMember
import io.github.rycrem.poketeam.core.edit.SaveVerification
import io.github.rycrem.poketeam.core.game.ExtractionStep
import io.github.rycrem.poketeam.core.game.GameProfile
import io.github.rycrem.poketeam.core.game.LoadedSave
import io.github.rycrem.poketeam.core.game.SaveFormatException
import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.core.model.SaveState
import io.github.rycrem.poketeam.data.BackupEntry
import io.github.rycrem.poketeam.ui.editor.EditorController
import io.github.rycrem.poketeam.update.CheckResult
import io.github.rycrem.poketeam.update.ReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ExtractionUi(
    val current: ExtractionStep? = null,
    val fraction: Float = 0f,
    val done: Set<ExtractionStep> = emptySet(),
    val error: String? = null,
    val running: Boolean = true,
)

data class UpdateUi(
    val dialog: ReleaseInfo? = null,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val error: String? = null,
    val needsInstallPermission: Boolean = false,
    val checking: Boolean = false,
)

data class AppUi(
    val initialized: Boolean = false,
    val game: GameData? = null,
    val profileName: String? = null,
    val icons: ImageBitmap? = null,
    val extraction: ExtractionUi? = null,
    val save: LoadedSave? = null,
    val saveName: String? = null,
    val saveError: String? = null,
    val saveLoading: Boolean = false,
    val canWriteSave: Boolean = false,
    val manualTeam: List<TeamMember> = emptyList(),
    val useManualTeam: Boolean = false,
    val backups: List<BackupEntry> = emptyList(),
    val update: UpdateUi = UpdateUi(),
    val message: String? = null,
    val reloadSaveOnLaunch: Boolean = true,
    val checkUpdatesOnLaunch: Boolean = true,
    val legalityMode: Boolean = true,
) {
    val hasSave: Boolean get() = save != null
    val saveDamaged: Boolean get() = save != null && !save.integrity.checksumsValid

    /** Équipe affichée : celle de la save, ou la saisie manuelle. */
    val team: List<TeamMember>
        get() = if (useManualTeam || save == null) manualTeam else save.state.party.filter { !it.isEgg }.map(TeamMember::from)

    val caught: Set<Int>? get() = save?.state?.caught
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PoketeamApp
    private val _ui = MutableStateFlow(AppUi())
    val ui: StateFlow<AppUi> = _ui.asStateFlow()

    private val _editor = MutableStateFlow<EditorController?>(null)
    val editor: StateFlow<EditorController?> = _editor.asStateFlow()

    private val cacheFile get() = File(app.filesDir, "save_cache.bin")

    val profile: GameProfile? get() = _ui.value.game?.profileId?.let { app.games.profile(it) }

    init {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { app.updates.cleanOldDownloads() }
            val s = app.settings
            _ui.update {
                it.copy(
                    reloadSaveOnLaunch = s.reloadSaveOnLaunch,
                    checkUpdatesOnLaunch = s.checkUpdatesOnLaunch,
                    legalityMode = s.legalityMode,
                    useManualTeam = s.useManualTeam,
                    saveName = s.saveName,
                )
            }
            s.activeProfileId?.let { loadGame(it) }
            if (_ui.value.game != null && s.saveUri != null) {
                val fromFile = !cacheFile.exists() || (s.reloadSaveOnLaunch && runCatching { app.saves.hasChangedSinceLastLoad() }.getOrDefault(false))
                if (fromFile) loadSaveFromUri("Save modifiée détectée au lancement") else loadSaveFromCache()
            }
            refreshBackups()
            _ui.update { it.copy(initialized = true) }
            if (app.updates.isCheckDue()) checkUpdates(manual = false)
        }
    }

    fun consumeMessage() = _ui.update { it.copy(message = null) }
    private fun toast(msg: String) = _ui.update { it.copy(message = msg) }

    private suspend fun loadGame(profileId: String) {
        val (data, icons) = withContext(Dispatchers.IO) {
            app.games.load(profileId) to app.games.loadIcons(profileId)?.asImageBitmap()
        }
        if (data == null) return
        _ui.update {
            it.copy(
                game = data, icons = icons, profileName = app.games.profile(profileId)?.displayName ?: data.gameName,
                manualTeam = app.teams.load(profileId),
            )
        }
    }

    // --- ROM ---------------------------------------------------------------------------

    fun onRomPicked(uri: Uri) {
        _ui.update { it.copy(extraction = ExtractionUi()) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    app.games.extract(uri) { step, f ->
                        _ui.update { s ->
                            val e = s.extraction ?: ExtractionUi()
                            val done = e.done + ExtractionStep.entries.filter { it.ordinal < step.ordinal } + (if (f >= 1f) setOf(step) else emptySet())
                            s.copy(extraction = e.copy(current = step, fraction = f, done = done))
                        }
                    }
                }
            }
            result.onSuccess { r ->
                app.settings.activeProfileId = r.data.profileId
                loadGame(r.data.profileId)
                _ui.update { it.copy(extraction = it.extraction?.copy(running = false, done = ExtractionStep.entries.toSet())) }
                if (app.settings.saveUri != null) loadSaveFromUri("Rechargement après extraction")
            }.onFailure { e ->
                _ui.update { it.copy(extraction = it.extraction?.copy(running = false, error = e.message ?: e.toString())) }
            }
        }
    }

    fun dismissExtraction() = _ui.update { it.copy(extraction = null) }

    // --- Save --------------------------------------------------------------------------

    fun onSavePicked(uri: Uri) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { app.saves.remember(uri) }
            _ui.update { it.copy(saveName = app.settings.saveName) }
            loadSaveFromUri("Ajout de la save", forceBackup = true)
        }
    }

    fun reloadSave() = viewModelScope.launch { loadSaveFromUri("Rechargement manuel") }

    private suspend fun loadSaveFromCache() {
        val game = _ui.value.game ?: return
        val bytes = withContext(Dispatchers.IO) { runCatching { cacheFile.readBytes() }.getOrNull() } ?: return
        parseAndShow(bytes, game)
    }

    private suspend fun loadSaveFromUri(reason: String, forceBackup: Boolean = false) {
        val game = _ui.value.game ?: return
        val uri = app.saves.uri ?: return
        _ui.update { it.copy(saveLoading = true, saveError = null) }
        val bytes = withContext(Dispatchers.IO) { runCatching { app.saves.read(uri) } }.getOrElse {
            _ui.update { s -> s.copy(saveLoading = false, saveError = "Lecture impossible : ${it.message}") }
            return
        }
        val loaded = parseAndShow(bytes, game)
        withContext(Dispatchers.IO) {
            app.saves.markLoaded()
            runCatching { cacheFile.writeBytes(bytes) }
            // Copie automatique backup_<jeu>_<n> (dès l'ajout, puis à chaque changement)
            app.backups.backup(
                bytes, _ui.value.profileName ?: game.gameName, app.settings.saveName, reason,
                valid = loaded?.integrity?.checksumsValid == true, skipIfSameAsLatest = !forceBackup || app.backups.list().isNotEmpty(),
            )
        }
        refreshBackups()
    }

    private suspend fun parseAndShow(bytes: ByteArray, game: GameData): LoadedSave? {
        val parser = app.games.profile(game.profileId)?.saveParser
        if (parser == null) {
            _ui.update { it.copy(saveLoading = false, saveError = "Ce jeu ne prend pas en charge la lecture des saves.") }
            return null
        }
        val result = withContext(Dispatchers.Default) { runCatching { parser.parse(bytes, app.settings.saveName, game) } }
        return result.fold(
            onSuccess = { loaded ->
                _ui.update { it.copy(save = loaded, saveLoading = false, saveError = null, canWriteSave = app.saves.canWrite()) }
                loaded
            },
            onFailure = { e ->
                val msg = if (e is SaveFormatException) e.message else "Save illisible : ${e.message}"
                _ui.update { it.copy(save = null, saveLoading = false, saveError = msg) }
                null
            },
        )
    }

    fun forgetSave() {
        app.saves.forget()
        cacheFile.delete()
        _ui.update { it.copy(save = null, saveName = null, saveError = null) }
    }

    // --- Sauvegardes (historique) -----------------------------------------------------

    fun refreshBackups() { _ui.update { it.copy(backups = app.backups.list()) } }

    fun backupFile(entry: BackupEntry): File = app.backups.file(entry)

    /** Restaure une copie dans le fichier de save d'origine (après avoir copié la version actuelle). */
    fun restoreBackup(entry: BackupEntry) = viewModelScope.launch {
        val uri = app.saves.uri ?: return@launch toast("Aucune save sélectionnée")
        val game = _ui.value.game ?: return@launch
        val res = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = app.backups.read(entry)
                runCatching { app.saves.read(uri) }.getOrNull()?.let { current ->
                    app.backups.backup(current, _ui.value.profileName ?: game.gameName, app.settings.saveName, "Avant restauration", valid = isValid(current, game))
                }
                app.saves.write(uri, bytes)
                if (!app.saves.read(uri).contentEquals(bytes)) error("Le fichier relu ne correspond pas à la copie")
            }
        }
        res.onSuccess { toast("Copie n°${entry.number} restaurée"); loadSaveFromUri("Après restauration") }
            .onFailure { toast("Restauration impossible : ${it.message}") }
        refreshBackups()
    }

    fun exportBackup(entry: BackupEntry, dest: Uri) = viewModelScope.launch {
        val r = withContext(Dispatchers.IO) { runCatching { app.saves.write(dest, app.backups.read(entry)) } }
        toast(if (r.isSuccess) "Copie exportée" else "Export impossible : ${r.exceptionOrNull()?.message}")
    }

    fun deleteBackup(entry: BackupEntry) { app.backups.delete(entry); refreshBackups() }

    private fun isValid(bytes: ByteArray, game: GameData): Boolean =
        runCatching { app.games.profile(game.profileId)?.saveParser?.parse(bytes, app.settings.saveName, game)?.integrity?.checksumsValid == true }.getOrDefault(false)

    // --- Équipe manuelle ----------------------------------------------------------------

    fun setUseManualTeam(v: Boolean) { app.settings.useManualTeam = v; _ui.update { it.copy(useManualTeam = v) } }

    fun setManualTeam(team: List<TeamMember>) {
        val g = _ui.value.game ?: return
        val t = team.take(6)
        app.teams.save(g.profileId, t)
        _ui.update { it.copy(manualTeam = t) }
    }

    fun copySaveTeamToManual() {
        val save = _ui.value.save ?: return
        setManualTeam(save.state.party.filter { !it.isEgg }.map { TeamMember(it.species, it.form, it.moves.filter { m -> m != 0 }, it.level, it.nickname) })
    }

    // --- Réglages ----------------------------------------------------------------------

    fun setReloadOnLaunch(v: Boolean) { app.settings.reloadSaveOnLaunch = v; _ui.update { it.copy(reloadSaveOnLaunch = v) } }
    fun setCheckUpdates(v: Boolean) { app.settings.checkUpdatesOnLaunch = v; _ui.update { it.copy(checkUpdatesOnLaunch = v) } }
    fun setLegalityMode(v: Boolean) { app.settings.legalityMode = v; _ui.update { it.copy(legalityMode = v) } }

    // --- Mises à jour --------------------------------------------------------------------

    val installedVersion: String get() = app.updates.installedVersion

    fun checkUpdates(manual: Boolean) = viewModelScope.launch {
        _ui.update { it.copy(update = it.update.copy(checking = true)) }
        val r = app.updates.check(manual)
        _ui.update { it.copy(update = it.update.copy(checking = false)) }
        when (r) {
            is CheckResult.Available -> _ui.update { it.copy(update = UpdateUi(dialog = r.release)) }
            is CheckResult.UpToDate -> if (manual) toast("L'application est à jour (${app.updates.installedVersion})")
            is CheckResult.NoApk -> if (manual) toast("La version ${r.version} ne contient pas encore d'APK")
            is CheckResult.Failed -> if (manual) toast(r.message)
        }
    }

    fun updateLater() = _ui.update { it.copy(update = UpdateUi()) }

    fun ignoreUpdate() {
        _ui.value.update.dialog?.let { app.settings.ignoredVersion = it.version }
        _ui.update { it.copy(update = UpdateUi()) }
    }

    fun startUpdate() {
        val release = _ui.value.update.dialog ?: return
        if (!app.updates.canInstall()) {
            _ui.update { it.copy(update = it.update.copy(needsInstallPermission = true)) }
            return
        }
        _ui.update { it.copy(update = it.update.copy(downloading = true, progress = 0f, error = null, needsInstallPermission = false)) }
        viewModelScope.launch {
            val r = runCatching { app.updates.download(release) { p -> _ui.update { s -> s.copy(update = s.update.copy(progress = p)) } } }
            r.onSuccess { apk ->
                runCatching { withContext(Dispatchers.IO) { app.updates.install(apk) } }
                    .onFailure { e -> _ui.update { it.copy(update = it.update.copy(downloading = false, error = "Installation impossible : ${e.message}")) } }
                    .onSuccess { _ui.update { it.copy(update = UpdateUi()) } }
            }.onFailure { e ->
                _ui.update { it.copy(update = it.update.copy(downloading = false, error = e.message ?: "Échec du téléchargement")) }
            }
        }
    }

    fun unknownSourcesIntent() = app.updates.unknownSourcesIntent()
    fun installPermissionHandled() = _ui.update { it.copy(update = it.update.copy(needsInstallPermission = false)) }

    // --- Éditeur -----------------------------------------------------------------------

    fun openEditor(): EditorController? {
        val s = _ui.value
        val game = s.game ?: return null
        val save = s.save ?: return null
        val writer = profile?.saveWriter ?: return null
        val current = _editor.value
        if (current != null && current.loaded === save) return current
        return EditorController(game, save, writer, readOnlyReason(s)).also { _editor.value = it }
    }

    fun closeEditor() { _editor.value = null }

    private fun readOnlyReason(s: AppUi): String? = when {
        s.save?.integrity?.checksumsValid != true -> "Les checksums de la save ne correspondent pas : édition en lecture seule. Restaurez une copie depuis l'Historique."
        else -> null
    }

    /**
     * Écrit les modifications : copie de sécurité, écriture, relecture et contrôle.
     * [exportTo] non nul : « Exporter sous… » ; sinon réécriture du fichier d'origine.
     */
    fun commitEdits(edited: SaveState, exportTo: Uri?, onDone: (Boolean) -> Unit) = viewModelScope.launch {
        val s = _ui.value
        val game = s.game ?: return@launch
        val loaded = s.save ?: return@launch
        val p = profile ?: return@launch
        val writer = p.saveWriter ?: return@launch
        val parser = p.saveParser ?: return@launch
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = writer.write(loaded, edited, game)
                val check = parser.parse(bytes, app.settings.saveName, game)
                if (!check.integrity.checksumsValid) error("checksums invalides après écriture")
                val diff = SaveVerification.mismatches(edited, check.state)
                if (diff.isNotEmpty()) error("modifications absentes après relecture (${diff.take(3).joinToString()})")
                val gameName = s.profileName ?: game.gameName
                app.backups.backup(loaded.originalBytes, gameName, app.settings.saveName, "Avant modification", valid = true)
                if (exportTo != null) {
                    app.saves.write(exportTo, bytes)
                } else {
                    val uri = app.saves.uri ?: error("aucune save")
                    app.saves.write(uri, bytes)
                    val reread = app.saves.read(uri)
                    if (!reread.contentEquals(bytes)) {
                        app.saves.write(uri, loaded.originalBytes)
                        error("le fichier relu ne correspond pas : save d'origine remise en place")
                    }
                    cacheFile.writeBytes(bytes)
                    app.saves.markLoaded()
                    app.backups.backup(bytes, gameName, app.settings.saveName, "Après modification", valid = true)
                }
                bytes
            }
        }
        result.onSuccess { bytes ->
            if (exportTo == null) {
                parseAndShow(bytes, game)
                _editor.value = null
                toast("Save enregistrée")
            } else toast("Save exportée")
            refreshBackups()
            onDone(true)
        }.onFailure { e ->
            toast("Écriture annulée : ${e.message}")
            onDone(false)
        }
    }
}
