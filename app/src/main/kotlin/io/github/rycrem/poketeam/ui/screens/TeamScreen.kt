package io.github.rycrem.poketeam.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.rycrem.poketeam.core.analysis.AdviceEngine
import io.github.rycrem.poketeam.core.analysis.TeamAnalysis
import io.github.rycrem.poketeam.core.analysis.TeamMember
import io.github.rycrem.poketeam.core.edit.PokemonEditing
import io.github.rycrem.poketeam.core.edit.Slot
import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.core.model.Move
import io.github.rycrem.poketeam.core.model.Species
import io.github.rycrem.poketeam.ui.AppActions
import io.github.rycrem.poketeam.ui.AppUi
import io.github.rycrem.poketeam.ui.AppViewModel
import io.github.rycrem.poketeam.ui.Route
import io.github.rycrem.poketeam.ui.components.PokemonCard
import io.github.rycrem.poketeam.ui.components.PokemonIcon
import io.github.rycrem.poketeam.ui.components.SearchPickerDialog
import io.github.rycrem.poketeam.ui.components.SectionTitle
import io.github.rycrem.poketeam.ui.components.TypeChip
import io.github.rycrem.poketeam.ui.components.WarningCard

@Composable
fun TeamScreen(ui: AppUi, vm: AppViewModel, actions: AppActions, modifier: Modifier) {
    val game = ui.game ?: return
    val team = ui.team
    val manual = ui.useManualTeam || ui.save == null
    var addOpen by remember { mutableStateOf(false) }
    var editMovesOf by remember { mutableStateOf<Int?>(null) }

    LazyColumn(modifier.padding(horizontal = 12.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = !manual, onClick = { vm.setUseManualTeam(false) }, enabled = ui.save != null, label = { Text("Depuis la save") })
                FilterChip(selected = manual, onClick = { vm.setUseManualTeam(true) }, label = { Text("Saisie manuelle") })
            }
            if (ui.saveDamaged) {
                WarningCard("La save semble endommagée (checksum invalide). Vous pouvez restaurer une copie automatique.") {
                    TextButton(onClick = { actions.open(Route.History) }) { Text("Ouvrir l'historique") }
                }
            }
            ui.saveError?.let { WarningCard(it) }
            ui.save?.let { s ->
                if (!manual) Text(
                    "${s.state.trainer.name} · ${s.state.trainer.badgeCount} badge(s) · ${s.state.trainer.playHours} h ${s.state.trainer.playMinutes} min",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            if (ui.save == null) {
                OutlinedButton(onClick = actions.pickSave, modifier = Modifier.heightIn(min = 48.dp)) { Text("Importer l'équipe depuis une save") }
            }
        }
        items(team.size) { i ->
            val m = team[i]
            val p = m.pokemon
            val subtitle = if (p != null) {
                "Niv. ${p.level} · ${game.natureName(p.nature)} · ${game.abilityName(p.ability)}" + (if (p.isShiny) " · ★" else "") +
                    "\n" + p.moves.filter { it != 0 }.joinToString(" / ") { game.moveName(it) }
            } else {
                (if (m.level > 0) "Niv. ${m.level} · " else "") + m.moves.joinToString(" / ") { game.moveName(it) }.ifEmpty { "Aucune attaque saisie" }
            }
            Box(Modifier.padding(vertical = 3.dp)) {
                PokemonCard(
                    game, ui.icons, m.species, m.form, title = m.label(game), subtitle = subtitle,
                    onClick = { actions.open(Route.Detail(m.species, m.form, if (!manual) Slot.party(ui.save!!.state.party.indexOf(p)) else null)) },
                    trailing = {
                        if (manual) Row {
                            IconButton(onClick = { editMovesOf = i }) { Icon(Icons.Filled.Edit, contentDescription = "Attaques") }
                            IconButton(onClick = { vm.setManualTeam(team.filterIndexed { j, _ -> j != i }) }) { Icon(Icons.Filled.Close, contentDescription = "Retirer") }
                        }
                    },
                )
            }
        }
        item {
            if (manual) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { addOpen = true }, enabled = team.size < 6, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.Add, contentDescription = null); Text("Ajouter")
                    }
                    if (ui.save != null) OutlinedButton(onClick = vm::copySaveTeamToManual, modifier = Modifier.heightIn(min = 48.dp)) { Text("Copier l'équipe de la save") }
                }
            }
            if (team.isNotEmpty()) {
                DefenseTable(game, team)
                CoverageTable(game, team)
            }
        }
    }

    if (addOpen) {
        SearchPickerDialog(
            title = "Ajouter un Pokémon",
            items = game.species.drop(1),
            label = { it.name },
            leading = { PokemonIcon(game, ui.icons, it.id, 32.dp) },
            onDismiss = { addOpen = false },
            onPick = { sp: Species ->
                addOpen = false
                val moves = sp.levelMoves.map { it.move }.distinct().takeLast(4)
                vm.setManualTeam(team + TeamMember(sp.id, 0, moves))
            },
        )
    }
    editMovesOf?.let { idx ->
        val member = team.getOrNull(idx)
        if (member == null) { editMovesOf = null; return@let }
        MovePickerDialog(game, member, onDismiss = { editMovesOf = null }) { moves ->
            vm.setManualTeam(team.mapIndexed { j, m -> if (j == idx) m.copy(moves = moves) else m })
        }
    }
}

@Composable
private fun MovePickerDialog(game: GameData, member: TeamMember, onDismiss: () -> Unit, onChange: (List<Int>) -> Unit) {
    var all by remember { mutableStateOf(false) }
    val learnable = remember(member.species) { PokemonEditing.learnableMoves(game, member.species, member.form) }
    val moves = game.moves.drop(1).filter { all || it.id in learnable }
    var picking by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Attaques de ${member.label(game)}") },
        text = {
            Column {
                member.moves.forEach { id ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(game.moveName(id), Modifier.weight(1f))
                        IconButton(onClick = { onChange(member.moves - id) }) { Icon(Icons.Filled.Close, contentDescription = "Retirer") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = !all, onClick = { all = false }, label = { Text("Apprenables") })
                    FilterChip(selected = all, onClick = { all = true }, label = { Text("Toutes") }, modifier = Modifier.padding(start = 8.dp))
                }
                TextButton(onClick = { picking = true }, enabled = member.moves.size < 4) { Text("Ajouter une attaque") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
    if (picking) {
        SearchPickerDialog(
            title = "Attaque", items = moves, label = { m: Move -> "${m.name} (${game.typeName(m.type)}${if (m.power > 0) ", ${m.power}" else ""})" },
            onDismiss = { picking = false },
            onPick = { m -> picking = false; onChange((member.moves + m.id).distinct().take(4)) },
        )
    }
}

private fun multColor(m: Double): Color = when {
    m == 0.0 -> Color(0xFF424242)
    m < 1.0 -> Color(0xFF2E7D32)
    m > 2.0 -> Color(0xFFB71C1C)
    m > 1.0 -> Color(0xFFE53935)
    else -> Color.Transparent
}

/** Pour chaque type attaquant : multiplicateur par membre + nombre de faibles / résistants / immunisés. */
@Composable
fun DefenseTable(game: GameData, team: List<TeamMember>) {
    SectionTitle("Forces et faiblesses (défense)")
    val rows = TeamAnalysis.defense(game, team)
    Column(Modifier.horizontalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(84.dp))
            team.forEach { m -> Text(m.label(game).take(6), Modifier.width(44.dp), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center) }
            listOf("Faibles", "Résist.", "Immun.").forEach { Text(it, Modifier.width(52.dp), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center) }
        }
        rows.forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 1.dp)) {
                Box(Modifier.width(84.dp)) { TypeChip(game, r.attackType) }
                r.multipliers.forEach { m ->
                    Box(Modifier.width(44.dp).padding(1.dp).background(multColor(m)), contentAlignment = Alignment.Center) {
                        Text(if (m == 1.0) "" else "×" + AdviceEngine.fmt(m), color = if (m == 1.0) Color.Unspecified else Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                }
                Text(r.weak.toString(), Modifier.width(52.dp), textAlign = TextAlign.Center, color = if (r.weak >= 2) Color(0xFFE53935) else Color.Unspecified, fontWeight = if (r.weak >= 2) FontWeight.Bold else FontWeight.Normal)
                Text(r.resist.toString(), Modifier.width(52.dp), textAlign = TextAlign.Center)
                Text(r.immune.toString(), Modifier.width(52.dp), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
fun CoverageTable(game: GameData, team: List<TeamMember>) {
    SectionTitle("Couverture offensive")
    val cov = TeamAnalysis.coverage(game, team)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        cov.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.background(multColor(if (c.best > 1.0) 0.5 else if (c.best < 1.0) 2.0 else 1.0).copy(alpha = 0.25f)).padding(4.dp)) {
                TypeChip(game, c.defendType)
                Text(" ×" + AdviceEngine.fmt(c.best), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    val missing = cov.filter { it.best <= 1.0 }
    Text(
        if (missing.isEmpty()) "Tous les types sont touchés en super efficace."
        else "Aucune attaque super efficace contre : " + missing.joinToString { game.typeName(it.defendType) },
        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp),
    )
    Box(Modifier.size(24.dp))
}
