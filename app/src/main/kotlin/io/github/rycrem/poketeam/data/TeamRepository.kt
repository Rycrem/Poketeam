package io.github.rycrem.poketeam.data

import android.content.Context
import io.github.rycrem.poketeam.core.analysis.TeamMember
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** Équipe saisie à la main, par jeu. */
class TeamRepository(context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val dir = File(context.filesDir, "teams").apply { mkdirs() }

    fun load(profileId: String): List<TeamMember> {
        val f = File(dir, "$profileId.json")
        if (!f.exists()) return emptyList()
        return runCatching { json.decodeFromString(ListSerializer(TeamMember.serializer()), f.readText()) }.getOrDefault(emptyList())
    }

    fun save(profileId: String, team: List<TeamMember>) {
        File(dir, "$profileId.json").writeText(json.encodeToString(ListSerializer(TeamMember.serializer()), team))
    }
}
