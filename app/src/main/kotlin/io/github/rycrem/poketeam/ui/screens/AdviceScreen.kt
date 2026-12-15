package io.github.rycrem.poketeam.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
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
import io.github.rycrem.poketeam.core.analysis.AdviceEngine
import io.github.rycrem.poketeam.ui.AppActions
import io.github.rycrem.poketeam.ui.AppUi
import io.github.rycrem.poketeam.ui.Route
import io.github.rycrem.poketeam.ui.components.EmptyState
import io.github.rycrem.poketeam.ui.components.PokemonCard
import io.github.rycrem.poketeam.ui.components.SectionTitle
import io.github.rycrem.poketeam.ui.components.TypeChip

@Composable
fun AdviceScreen(ui: AppUi, actions: AppActions, modifier: Modifier) {
    val game = ui.game ?: return
    val team = ui.team
    if (team.isEmpty()) {
        EmptyState("Ajoutez une équipe (save ou saisie manuelle) pour obtenir des conseils.", modifier)
        return
    }
    var uncaughtOnly by rememberSaveable { mutableStateOf(false) }
    var badgeOverride by remember { mutableStateOf<Int?>(null) }
    val badges = badgeOverride ?: ui.save?.state?.trainer?.badgeCount ?: 0
    val report = remember(game, team, badges, uncaughtOnly, ui.caught) {
        AdviceEngine.build(game, team, badges, ui.caught, uncaughtOnly)
    }
    LazyColumn(modifier.padding(horizontal = 12.dp)) {
        item {
            SectionTitle("Faiblesses partagées")
            if (report.sharedWeaknesses.isEmpty()) Text("Aucune faiblesse partagée par plusieurs membres.")
            report.sharedWeaknesses.forEach { r ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                    TypeChip(game, r.attackType)
                    Text("  ${r.weak} membres faibles, ${r.resist + r.immune} résistant(s)")
                }
            }
            SectionTitle("Types d'attaque manquants")
            if (report.missingCoverage.isEmpty()) Text("Votre équipe touche tous les types en super efficace.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                report.missingCoverage.forEach { TypeChip(game, it) }
            }
            SectionTitle("Pokémon capturables qui comblent ces trous")
            FilterChip(selected = uncaughtOnly, onClick = { uncaughtOnly = !uncaughtOnly }, enabled = ui.caught != null, label = { Text("Pas encore capturés seulement") })
            if (report.candidates.isEmpty()) Text("Aucune suggestion.")
        }
        items(report.candidates.size) { i ->
            val c = report.candidates[i]
            Column(Modifier.padding(vertical = 3.dp)) {
                PokemonCard(
                    game, ui.icons, c.species,
                    subtitle = c.reasons.joinToString(" · ") + "\nOù : " + c.where.joinToString(", "),
                    onClick = { actions.open(Route.Detail(c.species)) },
                )
            }
        }
        item { SectionTitle("Vos Pokémon") }
        items(report.members.size) { i ->
            val note = report.members[i]
            Card(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(note.member.label(game), fontWeight = FontWeight.Bold)
                    note.lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                    note.warnings.forEach { Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        item {
            SectionTitle("Prochain champion d'arène")
            Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Badges : ", Modifier.align(Alignment.CenterVertically))
                (0..7).forEach { b -> FilterChip(selected = badges == b, onClick = { badgeOverride = b }, label = { Text("$b") }) }
            }
            val gym = report.nextGym
            if (gym == null) {
                Text(if (game.gymLeaders.isEmpty()) "Aucun champion trouvé dans la ROM." else "Tous les champions ont été battus.")
            } else {
                Text("Arène ${gym.gymNumber} : ${gym.leader.name} (niv. max ${gym.leader.maxLevel})", fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) { gym.leaderTypes.take(4).forEach { TypeChip(game, it) } }
                gym.leader.pokemon.forEach { p ->
                    Column(Modifier.padding(vertical = 2.dp)) {
                        PokemonCard(
                            game, ui.icons, p.species, p.form,
                            subtitle = "Niv. ${p.level}" + (if (p.moves.isNotEmpty()) " · " + p.moves.filter { it != 0 }.joinToString(" / ") { game.moveName(it) } else "") +
                                (if (p.item != 0) " · ${game.itemName(p.item)}" else ""),
                            onClick = { actions.open(Route.Detail(p.species, p.form)) },
                        )
                    }
                }
                SectionTitle("Membres conseillés")
                gym.recommended.forEach { m ->
                    Text("• ${m.member.label(game)} — attaque ×${"%.2f".format(m.offense)}, subit ×${"%.2f".format(m.defense)} en moyenne")
                }
            }
            Text(" ", Modifier.padding(bottom = 24.dp))
        }
    }
}
