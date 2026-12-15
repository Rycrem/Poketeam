package io.github.rycrem.poketeam.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.rycrem.poketeam.core.analysis.TeamAnalysis
import io.github.rycrem.poketeam.core.model.GameData

/** Recherche + filtre « pas encore capturé » + filtre par type. */
@Composable
fun FilterBar(
    game: GameData,
    query: String,
    onQuery: (String) -> Unit,
    uncaughtOnly: Boolean,
    onUncaught: (Boolean) -> Unit,
    uncaughtAvailable: Boolean,
    type: Int?,
    onType: (Int?) -> Unit,
) {
    Column(Modifier.padding(horizontal = 12.dp)) {
        OutlinedTextField(query, onQuery, label = { Text("Rechercher") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = uncaughtOnly, onClick = { onUncaught(!uncaughtOnly) }, enabled = uncaughtAvailable, label = { Text("Pas encore capturé") })
            FilterChip(selected = type == null, onClick = { onType(null) }, label = { Text("Tous types") })
            TeamAnalysis.usableTypes(game).forEach { t ->
                FilterChip(selected = type == t, onClick = { onType(if (type == t) null else t) }, label = { Text(game.typeName(t)) })
            }
        }
    }
}
