package io.github.rycrem.poketeam.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.rycrem.poketeam.core.analysis.Stats
import io.github.rycrem.poketeam.core.edit.Legality
import io.github.rycrem.poketeam.core.edit.PokemonEditing
import io.github.rycrem.poketeam.core.edit.Slot
import io.github.rycrem.poketeam.core.model.Move
import io.github.rycrem.poketeam.core.model.PokemonData
import io.github.rycrem.poketeam.ui.AppUi
import io.github.rycrem.poketeam.ui.components.PokemonIcon
import io.github.rycrem.poketeam.ui.components.SearchPickerDialog
import io.github.rycrem.poketeam.ui.components.SectionTitle
import io.github.rycrem.poketeam.ui.components.TypeRow
import io.github.rycrem.poketeam.ui.components.WarningCard

private sealed interface Picker {
    data object Species : Picker
    data object Item : Picker
    data object Nature : Picker
    data class MoveSlot(val index: Int) : Picker
}

/** Formulaire d'édition d'un Pokémon (équipe ou boîte). */
@Composable
fun PokemonEditForm(controller: EditorController, slot: Slot, ui: AppUi, legality: Boolean) {
    val st by controller.ui.collectAsState()
    val game = controller.game
    val p = controller.get(slot) ?: return
    val sp = game.speciesForm(p.species, p.form)
    val ro = controller.readOnly
    var picker by remember { mutableStateOf<Picker?>(null) }
    var allMoves by remember { mutableStateOf(false) }
    fun update(n: PokemonData) = controller.updatePokemon(slot, n)
    val learnable = remember(p.species, p.form) { PokemonEditing.learnableMoves(game, p.species, p.form) }
    @Suppress("UNUSED_VARIABLE") val tick = st // recomposition à chaque modification

    Column(Modifier.padding(horizontal = 12.dp).verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PokemonIcon(game, ui.icons, p.species, 64.dp)
            Column(Modifier.padding(start = 8.dp).weight(1f)) {
                Text(sp.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                TypeRow(game, sp.types)
                Text("PID ${"%08X".format(p.pid)} · ${listOf("♂", "♀", "asexué")[p.gender]}" + if (p.isShiny) " · ★" else "", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (legality) {
            val warnings = remember(p) { Legality.check(game, p) }
            warnings.forEach { WarningCard("Légalité : $it") }
        }

        SectionTitle("Identité")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { picker = Picker.Species }, enabled = !ro, modifier = Modifier.heightIn(min = 48.dp)) { Text("Espèce : ${game.speciesName(p.species)}") }
            OutlinedButton(onClick = { picker = Picker.Item }, enabled = !ro, modifier = Modifier.heightIn(min = 48.dp)) { Text("Objet : ${game.itemName(p.heldItem)}") }
        }
        val baseForms = game.species.getOrNull(p.species)?.forms.orEmpty()
        if (baseForms.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (0..baseForms.size).forEach { f ->
                    val label = if (f == 0) "Normale" else game.forms.getOrNull(baseForms[f - 1])?.formName ?: "Forme $f"
                    FilterChip(selected = p.form == f, enabled = !ro, onClick = { update(p.copy(form = f)) }, label = { Text(label) })
                }
            }
        }
        TextInput("Surnom", p.nickname, controller.writer::canEncode, enabled = !ro) { v -> update(p.copy(nickname = v.take(10), isNicknamed = !v.equals(game.speciesName(p.species), ignoreCase = false))) }
        Row {
            Box(Modifier.weight(1f)) { NumberInput("Niveau", p.level, 1..100, enabled = !ro) { update(PokemonEditing.withLevel(game, p, it)) } }
            Box(Modifier.weight(1f).padding(start = 8.dp)) { NumberInput("Bonheur", p.friendship, 0..255, enabled = !ro) { update(p.copy(friendship = it)) } }
        }

        SectionTitle("Talent, nature, chromatique")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            sp.abilities.forEachIndexed { i, a ->
                if (a != 0 && (i == 0 || a != sp.abilities[0])) {
                    FilterChip(
                        selected = p.ability == a, enabled = !ro,
                        onClick = { runCatching { PokemonEditing.withPidTraits(game, p, abilitySlot = i) }.onSuccess(::update) },
                        label = { Text(game.abilityName(a)) },
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { picker = Picker.Nature }, enabled = !ro, modifier = Modifier.heightIn(min = 48.dp)) {
                val up = Stats.natureUp(p.nature); val down = Stats.natureDown(p.nature)
                Text("Nature : ${game.natureName(p.nature)}" + if (up >= 0) " (+${Stats.STAT_NAMES[up]} −${Stats.STAT_NAMES[down]})" else "")
            }
            Text("Chromatique", Modifier.padding(start = 12.dp))
            Switch(checked = p.isShiny, enabled = !ro, onCheckedChange = { on ->
                runCatching { PokemonEditing.withPidTraits(game, p, shiny = on) }.onSuccess(::update)
            })
        }
        Text("Changer la nature, le talent ou le chromatique génère un nouveau PID (genre conservé).", style = MaterialTheme.typography.bodySmall)

        SectionTitle("Attaques")
        Row {
            FilterChip(selected = !allMoves, onClick = { allMoves = false }, label = { Text("Apprenables") })
            FilterChip(selected = allMoves, onClick = { allMoves = true }, label = { Text("Toutes") }, modifier = Modifier.padding(start = 8.dp))
        }
        (0 until 4).forEach { i ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                OutlinedButton(onClick = { picker = Picker.MoveSlot(i) }, enabled = !ro, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(game.moveName(p.moves[i]))
                }
                Box(Modifier.width(96.dp).padding(start = 6.dp)) {
                    NumberInput("PP Plus", p.ppUps[i], 0..3, enabled = !ro && p.moves[i] != 0) { v ->
                        update(p.copy(ppUps = p.ppUps.toMutableList().also { it[i] = v }, pp = p.pp.toMutableList().also { it[i] = PokemonEditing.maxPp(game, p.moves[i], v) }))
                    }
                }
                Box(Modifier.width(80.dp).padding(start = 6.dp)) {
                    NumberInput("PP", p.pp[i], 0..PokemonEditing.maxPp(game, p.moves[i], p.ppUps[i]).coerceAtLeast(0), enabled = !ro && p.moves[i] != 0) { v ->
                        update(p.copy(pp = p.pp.toMutableList().also { it[i] = v }))
                    }
                }
            }
        }

        SectionTitle("IV")
        TextButton(onClick = { update(p.copy(ivs = List(6) { 31 })) }, enabled = !ro) { Text("Tout à 31") }
        StatGrid(p.ivs, 0..31, !ro) { i, v -> update(p.copy(ivs = p.ivs.toMutableList().also { it[i] = v })) }

        val evTotal = p.evs.sum()
        SectionTitle("EV · total $evTotal / ${PokemonEditing.MAX_EV_TOTAL}")
        if (evTotal > PokemonEditing.MAX_EV_TOTAL) Text("Le total dépasse 510.", color = MaterialTheme.colorScheme.error)
        StatGrid(p.evs, 0..PokemonEditing.MAX_EV, !ro) { i, v -> update(p.copy(evs = p.evs.toMutableList().also { it[i] = v })) }

        SectionTitle("Stats" + if (slot.isParty) " (recalculées, PV remis au max.)" else " (calculées)")
        val stats = p.storedStats ?: Stats.allStats(sp.baseStats, p.ivs, p.evs, p.level, p.nature, sp.baseStats[0] == 1)
        Text(Stats.STAT_NAMES.zip(stats).joinToString(" · ") { (n, v) -> "$n $v" })
        Text("Exp. ${p.exp} · DO ${p.otName} (${p.tid}/${p.sid}) · Rencontre : ${game.locationName(p.metLocation)} niv. ${p.metLevel}", style = MaterialTheme.typography.bodySmall)
        Text(" ", Modifier.padding(bottom = 32.dp))
    }

    when (val pk = picker) {
        Picker.Species -> SearchPickerDialog(
            title = "Espèce", items = game.species.drop(1), label = { it.name },
            leading = { PokemonIcon(game, ui.icons, it.id, 32.dp) },
            onDismiss = { picker = null },
            onPick = { s ->
                picker = null
                val slotIdx = PokemonEditing.abilitySlot(game, p).coerceAtMost(if (s.abilities.getOrElse(1) { 0 } != 0) 1 else 0)
                val changed = p.copy(
                    species = s.id, form = 0,
                    ability = s.abilities.getOrElse(slotIdx) { s.abilities[0] },
                    nickname = if (p.isNicknamed) p.nickname else s.name,
                )
                update(PokemonEditing.withLevel(game, changed, p.level))
            },
        )
        Picker.Item -> SearchPickerDialog(
            title = "Objet tenu", items = game.items.indices.toList(), label = { if (it == 0) "Aucun" else game.items[it] },
            onDismiss = { picker = null }, onPick = { picker = null; update(p.copy(heldItem = it)) },
        )
        Picker.Nature -> SearchPickerDialog(
            title = "Nature", items = (0 until 25).toList(),
            label = { n ->
                val up = Stats.natureUp(n); val down = Stats.natureDown(n)
                game.natureName(n) + if (up >= 0) " (+${Stats.STAT_NAMES[up]} −${Stats.STAT_NAMES[down]})" else " (neutre)"
            },
            onDismiss = { picker = null },
            onPick = { n -> picker = null; runCatching { PokemonEditing.withPidTraits(game, p, nature = n) }.onSuccess(::update) },
        )
        is Picker.MoveSlot -> {
            val options = listOf(game.moves[0]) + game.moves.drop(1).filter { allMoves || it.id in learnable }
            SearchPickerDialog(
                title = "Attaque ${pk.index + 1}", items = options,
                label = { m: Move -> if (m.id == 0) "(aucune)" else "${m.name} · ${game.typeName(m.type)} · ${if (m.power > 0) m.power else "—"}" + if (m.id !in learnable) " (non apprenable)" else "" },
                onDismiss = { picker = null },
                onPick = { m ->
                    picker = null
                    val moves = p.moves.toMutableList().also { it[pk.index] = m.id }
                    val ups = p.ppUps.toMutableList().also { if (m.id == 0) it[pk.index] = 0 }
                    val pp = p.pp.toMutableList().also { it[pk.index] = PokemonEditing.maxPp(game, m.id, ups[pk.index]) }
                    update(p.copy(moves = moves, ppUps = ups, pp = pp))
                },
            )
        }
        null -> Unit
    }
}

@Composable
private fun StatGrid(values: List<Int>, range: IntRange, enabled: Boolean, onChange: (Int, Int) -> Unit) {
    Column {
        for (row in 0 until 2) {
            Row {
                for (col in 0 until 3) {
                    val i = row * 3 + col
                    Box(Modifier.weight(1f).padding(2.dp)) {
                        NumberInput(Stats.STAT_NAMES[i], values[i], range, enabled = enabled) { onChange(i, it) }
                    }
                }
            }
        }
    }
}
