package io.github.rycrem.poketeam.data

import android.content.Context
import androidx.core.content.edit

/** Réglages persistants (SharedPreferences). */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var activeProfileId: String?
        get() = prefs.getString("profile", null)
        set(v) = prefs.edit { putString("profile", v) }

    var saveUri: String?
        get() = prefs.getString("save_uri", null)
        set(v) = prefs.edit { putString("save_uri", v) }

    var saveName: String?
        get() = prefs.getString("save_name", null)
        set(v) = prefs.edit { putString("save_name", v) }

    var saveLastModified: Long
        get() = prefs.getLong("save_mtime", -1)
        set(v) = prefs.edit { putLong("save_mtime", v) }

    var saveSize: Long
        get() = prefs.getLong("save_size", -1)
        set(v) = prefs.edit { putLong("save_size", v) }

    var reloadSaveOnLaunch: Boolean
        get() = prefs.getBoolean("reload_save", true)
        set(v) = prefs.edit { putBoolean("reload_save", v) }

    var checkUpdatesOnLaunch: Boolean
        get() = prefs.getBoolean("check_updates", true)
        set(v) = prefs.edit { putBoolean("check_updates", v) }

    var lastUpdateCheck: Long
        get() = prefs.getLong("last_update_check", 0)
        set(v) = prefs.edit { putLong("last_update_check", v) }

    var ignoredVersion: String?
        get() = prefs.getString("ignored_version", null)
        set(v) = prefs.edit { putString("ignored_version", v) }

    var useManualTeam: Boolean
        get() = prefs.getBoolean("manual_team", false)
        set(v) = prefs.edit { putBoolean("manual_team", v) }

    var legalityMode: Boolean
        get() = prefs.getBoolean("legality", true)
        set(v) = prefs.edit { putBoolean("legality", v) }

    var lastBackupHash: String?
        get() = prefs.getString("last_backup_hash", null)
        set(v) = prefs.edit { putString("last_backup_hash", v) }
}
