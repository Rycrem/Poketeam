package io.github.rycrem.poketeam.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.rycrem.poketeam.core.model.Encounter
import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.core.model.SubZone
import io.github.rycrem.poketeam.core.model.Zone
import io.github.rycrem.poketeam.ui.AppActions
import io.github.rycrem.poketeam.ui.AppUi
import io.github.rycrem.poketeam.ui.Route
import io.github.rycrem.poketeam.ui.components.PokemonIcon
import io.github.rycrem.poketeam.ui.components.TypeRow

@Composable
fun ZonesScreen(ui: AppUi, actions: AppActions, modifier: Modifier) {
    val game = ui.game ?: return
    var query by rememberSaveable { mutableStateOf("") }
    var uncaught by rememberSaveable { mutableStateOf(false) }
    var type by remember { mutableStateOf<Int?>(null) }
    var expanded by remember { mutableStateOf(setOf<Int>()) }
    val caught = ui.caught
    val zones = remember(game, query, uncaught, type, caught) {
        fun keep(e: Encounter) = (!uncaught || caught == null || e.species !in caught) &&
            (type == null || type in game.species.getOrNull(e.species)?.types.orEmpty())
        game.zones.mapNotNull { z ->
            val nameMatch = query.isBlank() || z.name.contains(query.trim(), ignoreCase = true)
            val speciesMatch = { e: Encounter -> game.speciesName(e.species).contains(query.trim(), ignoreCase = true) }
            val subs = z.subZones.map { s -> s.copy(encounters = s.encounters.filter { keep(it) && (nameMatch || speciesMatch(it)) }) }
                .filter { it.encounters.isNotEmpty() }
            if (subs.isEmpty()) null else z.copy(subZones = subs)
        }
    }
    Column(modifier) {
        FilterBar(game, query, { query = it }, uncaught, { uncaught = it }, caught != null, type, { type = it })
        if (game.zones.isEmpty()) Text("Aucune zone extraite de la ROM.", Modifier.padding(12.dp))
        LazyColumn(Modifier.padding(horizontal = 12.dp)) {
            items(zones, key = { it.locationId }) { z ->
                val open = z.locationId in expanded || query.isNotBlank()
                Card(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable { expanded = if (z.locationId in expanded) expanded - z.locationId else expanded + z.locationId }
                            .padding(12.dp),
                    ) {
                        Text(z.name, fontWeight = FontWeight.Bold)
                        val species = z.allEncounters.map { it.species }.distinct()
                        Text("${species.size} espèce(s)" + if (z.subZones.size > 1) " · ${z.subZones.size} sous-zones" else "", style = MaterialTheme.typography.bodySmall)
                        if (open) z.subZones.forEach { SubZoneBlock(game, ui, it, z, actions) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubZoneBlock(game: GameData, ui: AppUi, sub: SubZone, zone: Zone, actions: AppActions) {
    if (zone.subZones.size > 1) Text(sub.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
    sub.encounters.groupBy { it.method }.forEach { (method, list) ->
        Text(method.label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
        list.forEach { e -> EncounterRow(game, ui, e) { actions.open(Route.Detail(e.species)) } }
    }
}

@Composable
fun EncounterRow(game: GameData, ui: AppUi, e: Encounter, onClick: () -> Unit) {
    val caught = ui.caught?.contains(e.species)
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        PokemonIcon(game, ui.icons, e.species, 36.dp)
        Column(Modifier.weight(1f).padding(start = 6.dp)) {
            Text(game.speciesName(e.species) + if (caught == true) " ✓" else "")
            TypeRow(game, game.species.getOrNull(e.species)?.types.orEmpty())
        }
        Text(if (e.minLevel == e.maxLevel) "Niv. ${e.minLevel}" else "Niv. ${e.minLevel}–${e.maxLevel}", Modifier.width(80.dp), style = MaterialTheme.typography.bodySmall)
        Text("${e.rate} %", Modifier.width(48.dp), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
    }
}
