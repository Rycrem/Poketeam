package io.github.rycrem.poketeam

import android.app.Application
import io.github.rycrem.poketeam.data.BackupManager
import io.github.rycrem.poketeam.data.GameRepository
import io.github.rycrem.poketeam.data.SaveRepository
import io.github.rycrem.poketeam.data.Settings
import io.github.rycrem.poketeam.data.TeamRepository
import io.github.rycrem.poketeam.update.UpdateManager

class PoketeamApp : Application() {
    lateinit var settings: Settings; private set
    lateinit var games: GameRepository; private set
    lateinit var saves: SaveRepository; private set
    lateinit var backups: BackupManager; private set
    lateinit var teams: TeamRepository; private set
    lateinit var updates: UpdateManager; private set

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        games = GameRepository(this)
        backups = BackupManager(this)
        saves = SaveRepository(this, settings)
        teams = TeamRepository(this)
        updates = UpdateManager(this, settings)
    }
}
