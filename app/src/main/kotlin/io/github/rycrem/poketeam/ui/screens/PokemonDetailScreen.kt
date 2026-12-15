package io.github.rycrem.poketeam.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.rycrem.poketeam.core.analysis.Stats
import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.ui.AppActions
import io.github.rycrem.poketeam.ui.AppUi
import io.github.rycrem.poketeam.ui.AppViewModel
import io.github.rycrem.poketeam.ui.Route
import io.github.rycrem.poketeam.ui.components.PokemonIcon
import io.github.rycrem.poketeam.ui.components.SectionTitle
import io.github.rycrem.poketeam.ui.components.StatBar
import io.github.rycrem.poketeam.ui.components.TypeRow

/** Libellé d'une méthode d'évolution gen 4. */
fun evolutionLabel(game: GameData, method: Int, param: Int): String = when (method) {
    1 -> "Bonheur"
    2 -> "Bonheur (jour)"
    3 -> "Bonheur (nuit)"
    4 -> "Niveau $param"
    5 -> "Échange"
    6 -> "Échange en tenant ${game.itemName(param)}"
    7 -> "Objet : ${game.itemName(param)}"
    8 -> "Niveau $param (Atq > Déf)"
    9 -> "Niveau $param (Atq = Déf)"
    10 -> "Niveau $param (Atq < Déf)"
    11, 12 -> "Niveau $param (personnalité)"
    13 -> "Niveau $param"
    14 -> "Niveau $param (place libre dans l'équipe)"
    15 -> "Beauté"
    16 -> "Objet (mâle) : ${game.itemName(param)}"
    17 -> "Objet (femelle) : ${game.itemName(param)}"
    18 -> "Tient ${game.itemName(param)} (jour)"
    19 -> "Tient ${game.itemName(param)} (nuit)"
    20 -> "Connaît ${game.moveName(param)}"
    21 -> "${game.speciesName(param)} dans l'équipe"
    22 -> "Niveau $param (mâle)"
    23 -> "Niveau $param (femelle)"
    24 -> "Champ magnétique"
    25 -> "Pierre Mousse"
    26 -> "Pierre Glace"
    else -> "Méthode $method ($param)"
}

@Composable
fun PokemonDetailScreen(ui: AppUi, vm: AppViewModel, route: Route.Detail, actions: AppActions) {
    val game = ui.game ?: return
    val sp = game.speciesForm(route.species, route.form)
    val instance = route.slot?.let { s -> if (s.isParty) ui.save?.state?.party?.getOrNull(s.index) else ui.save?.state?.boxes?.getOrNull(s.box)?.getOrNull(s.index) }
    val where = remember(game, route.species) {
        game.zones.flatMap { z -> z.subZones.flatMap { s -> s.encounters.filter { it.species == route.species }.map { s.label to it } } }
    }
    val preEvos = remember(game, route.species) { game.species.filter { s -> s.evolutions.any { it.target == route.species } } }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(instance?.nickname?.takeIf { it.isNotBlank() } ?: sp.displayName) },
                navigationIcon = { IconButton(onClick = actions.back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PokemonIcon(game, ui.icons, route.species, 72.dp)
                Column(Modifier.padding(start = 12.dp)) {
                    Text("#${sp.baseSpecies.toString().padStart(3, '0')} ${sp.displayName}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    TypeRow(game, sp.types)
                    Text("Taux de capture ${sp.catchRate} · Exp. de base ${sp.baseExp}", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (instance != null) {
                SectionTitle("Ce Pokémon (save)")
                Text("Niv. ${instance.level} · ${game.natureName(instance.nature)} · ${game.abilityName(instance.ability)}" + if (instance.isShiny) " · chromatique" else "")
                Text("Objet : ${game.itemName(instance.heldItem)} · Bonheur ${instance.friendship} · DO ${instance.otName} (${instance.tid})", style = MaterialTheme.typography.bodySmall)
                val stats = instance.storedStats ?: Stats.allStats(sp.baseStats, instance.ivs, instance.evs, instance.level, instance.nature, sp.baseStats[0] == 1)
                stats.forEachIndexed { i, v ->
                    val mod = Stats.natureMultiplier(instance.nature, i)
                    StatBar(Stats.STAT_NAMES[i] + if (mod > 100) "+" else if (mod < 100) "−" else "", v, max = maxOf(400, stats.max()), extra = "IV ${instance.ivs[i]} · EV ${instance.evs[i]}")
                }
                val hp = Stats.HIDDEN_POWER_TYPES[Stats.hiddenPowerIndex(instance.ivs)]
                Text("Puissance Cachée : ${game.types.firstOrNull { it.equals(hp, true) } ?: hp} ${Stats.hiddenPowerPower(instance.ivs)}", style = MaterialTheme.typography.bodySmall)
                Text("Attaques : " + instance.moves.filter { it != 0 }.joinToString(" / ") { game.moveName(it) })
                if (vm.profile?.saveWriter != null) {
                    Button(onClick = { actions.open(Route.Editor(route.slot)) }, modifier = Modifier.heightIn(min = 48.dp).padding(top = 8.dp)) { Text("Modifier dans l'éditeur") }
                }
            }
            SectionTitle("Stats de base (total ${sp.bst})")
            sp.baseStats.forEachIndexed { i, v -> StatBar(Stats.STAT_NAMES[i], v) }
            SectionTitle("Talents")
            sp.distinctAbilities.forEach { a ->
                val ab = game.abilities.getOrNull(a)
                Text(ab?.name ?: "#$a", fontWeight = FontWeight.SemiBold)
                Text(ab?.description?.replace('\n', ' ').orEmpty(), style = MaterialTheme.typography.bodySmall)
            }
            if (preEvos.isNotEmpty() || sp.evolutions.isNotEmpty()) {
                SectionTitle("Évolutions")
                preEvos.forEach { pre ->
                    pre.evolutions.filter { it.target == route.species }.forEach { e ->
                        LinkRow(game, ui, pre.id, "Évolue de ${pre.name} — ${evolutionLabel(game, e.method, e.param)}") { actions.open(Route.Detail(pre.id)) }
                    }
                }
                sp.evolutions.forEach { e ->
                    LinkRow(game, ui, e.target, "→ ${game.speciesName(e.target)} — ${evolutionLabel(game, e.method, e.param)}") { actions.open(Route.Detail(e.target)) }
                }
            }
            SectionTitle("Attaques par niveau")
            sp.levelMoves.forEach { lm ->
                val m = game.moves.getOrNull(lm.move)
                Text("Niv. ${lm.level.toString().padStart(3)} · ${m?.name ?: "#${lm.move}"}" + (m?.let { " (${game.typeName(it.type)}, ${if (it.power > 0) it.power else "—"})" } ?: ""), style = MaterialTheme.typography.bodySmall)
            }
            SectionTitle("CT / CS")
            Text(
                sp.machines.mapNotNull { idx ->
                    val move = game.machines.getOrNull(idx) ?: return@mapNotNull null
                    val label = if (idx < game.machineCountTm) "CT${(idx + 1).toString().padStart(2, '0')}" else "CS${(idx - game.machineCountTm + 1).toString().padStart(2, '0')}"
                    "$label ${game.moveName(move)}"
                }.joinToString(" · ").ifEmpty { "Aucune" },
                style = MaterialTheme.typography.bodySmall,
            )
            SectionTitle("Lieux de capture")
            if (where.isEmpty()) Text("Introuvable à l'état sauvage (évolution, œuf, échange ou événement).", style = MaterialTheme.typography.bodySmall)
            where.forEach { (label, e) ->
                Text("$label · ${e.method.label} · niv. ${e.minLevel}${if (e.maxLevel != e.minLevel) "–${e.maxLevel}" else ""} · ${e.rate} %", style = MaterialTheme.typography.bodySmall)
            }
            Text(" ", Modifier.padding(bottom = 24.dp))
        }
    }
}

@Composable
private fun LinkRow(game: GameData, ui: AppUi, species: Int, text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        PokemonIcon(game, ui.icons, species, 36.dp)
        Text(text, Modifier.padding(start = 8.dp).width(300.dp))
    }
}
