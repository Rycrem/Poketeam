package io.github.rycrem.poketeam.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.rycrem.poketeam.ui.AppActions
import io.github.rycrem.poketeam.ui.AppUi
import io.github.rycrem.poketeam.ui.Route
import io.github.rycrem.poketeam.ui.components.PokemonCard

@Composable
fun PokedexScreen(ui: AppUi, actions: AppActions, modifier: Modifier) {
    val game = ui.game ?: return
    var query by rememberSaveable { mutableStateOf("") }
    var uncaught by rememberSaveable { mutableStateOf(false) }
    var type by remember { mutableStateOf<Int?>(null) }
    val caught = ui.caught
    val list = remember(game, query, uncaught, type, caught) {
        game.species.drop(1).filter { sp ->
            (query.isBlank() || sp.name.contains(query.trim(), ignoreCase = true) || sp.id.toString() == query.trim()) &&
                (!uncaught || caught == null || sp.id !in caught) &&
                (type == null || type in sp.types)
        }
    }
    Column(modifier) {
        FilterBar(game, query, { query = it }, uncaught, { uncaught = it }, caught != null, type, { type = it })
        Text("${list.size} Pokémon", modifier = Modifier.padding(horizontal = 12.dp))
        LazyColumn(Modifier.padding(horizontal = 12.dp)) {
            items(list, key = { it.id }) { sp ->
                val mark = when {
                    caught == null -> ""
                    sp.id in caught -> " · capturé"
                    ui.save?.state?.seen?.contains(sp.id) == true -> " · vu"
                    else -> ""
                }
                Column(Modifier.padding(vertical = 3.dp)) {
                    PokemonCard(
                        game, ui.icons, sp.id, title = "#${sp.id.toString().padStart(3, '0')} ${sp.name}",
                        subtitle = "Total ${sp.bst} · ${sp.baseStats.joinToString("/")}$mark",
                        onClick = { actions.open(Route.Detail(sp.id)) },
                    )
                }
            }
        }
    }
}
