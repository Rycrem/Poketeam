package io.github.rycrem.poketeam.ui.editor

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.rycrem.poketeam.core.edit.Slot
import io.github.rycrem.poketeam.core.model.Species
import io.github.rycrem.poketeam.ui.AppActions
import io.github.rycrem.poketeam.ui.AppUi
import io.github.rycrem.poketeam.ui.AppViewModel
import io.github.rycrem.poketeam.ui.components.EmptyState
import io.github.rycrem.poketeam.ui.components.PokemonIcon
import io.github.rycrem.poketeam.ui.components.SearchPickerDialog
import io.github.rycrem.poketeam.ui.components.SectionTitle
import io.github.rycrem.poketeam.ui.components.WarningCard

private enum class PendingOp(val label: String) { MOVE("Déplacer"), COPY("Copier"), SWAP("Échanger") }

@Composable
fun EditorScreen(ui: AppUi, vm: AppViewModel, initialSlot: Slot?, actions: AppActions) {
    val controller = remember(ui.save) { vm.openEditor() }
    if (controller == null) {
        Scaffold(topBar = { TopAppBar(title = { Text("Éditeur") }, navigationIcon = { IconButton(onClick = actions.back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") } }) }) { p ->
            EmptyState("L'éditeur n'est disponible qu'avec une save chargée d'un jeu qui prend en charge l'écriture.", Modifier.padding(p))
        }
        return
    }
    val st by controller.ui.collectAsState()
    var tab by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf(initialSlot) }
    var confirmLeave by remember { mutableStateOf(false) }
    var saveStep by remember { mutableStateOf(0) } // 0 rien, 1 avertissement, 2 résumé
    var busy by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            busy = true
            vm.commitEdits(st.state, uri) { busy = false }
        }
    }
    val leave = { if (st.modified) confirmLeave = true else { vm.closeEditor(); actions.back() } }
    BackHandler {
        if (selected != null) selected = null else leave()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (selected != null) selected!!.label() else "Éditeur de save") },
                navigationIcon = {
                    IconButton(onClick = { if (selected != null) selected = null else leave() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") }
                },
                actions = {
                    TextButton(onClick = controller::undo, enabled = st.canUndo) { Text("Annuler") }
                    TextButton(onClick = controller::redo, enabled = st.canRedo) { Text("Rétablir") }
                    IconButton(onClick = { saveStep = 1 }, enabled = st.modified && !controller.readOnly && !busy) { Icon(Icons.Filled.Check, contentDescription = "Enregistrer") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            controller.readOnlyReason?.let { Box(Modifier.padding(horizontal = 12.dp)) { WarningCard(it) } }
            st.error?.let { err ->
                Box(Modifier.padding(horizontal = 12.dp)) {
                    WarningCard(err) { TextButton(onClick = controller::clearError) { Text("OK") } }
                }
            }
            val sel = selected?.takeIf { controller.get(it) != null }
            if (sel != null) {
                PokemonEditForm(controller, sel, ui, legality = ui.legalityMode)
            } else {
                TabRow(selectedTabIndex = tab) {
                    listOf("Pokémon", "Dresseur", "Pokédex").forEachIndexed { i, t ->
                        Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
                    }
                }
                when (tab) {
                    0 -> BoxesTab(controller, ui) { selected = it }
                    1 -> TrainerTab(controller)
                    else -> DexTab(controller, ui)
                }
            }
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Abandonner les modifications ?") },
            text = { Text("Rien n'a encore été écrit dans la save.") },
            confirmButton = { TextButton(onClick = { confirmLeave = false; vm.closeEditor(); actions.back() }) { Text("Abandonner") } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Continuer l'édition") } },
        )
    }
    if (saveStep == 1) {
        AlertDialog(
            onDismissRequest = { saveStep = 0 },
            title = { Text("Avant d'enregistrer") },
            text = {
                Text(
                    "Fermez l'émulateur (ou ne lancez pas le jeu) pendant l'enregistrement.\n\n" +
                        "Ne chargez pas de sauvegarde d'état après l'édition : elle remettrait l'ancienne save en mémoire, " +
                        "et le jeu écraserait vos modifications à la prochaine sauvegarde.\n\n" +
                        "Une copie de la save actuelle sera faite automatiquement.",
                )
            },
            confirmButton = { TextButton(onClick = { saveStep = 2 }) { Text("J'ai compris") } },
            dismissButton = { TextButton(onClick = { saveStep = 0 }) { Text("Annuler") } },
        )
    }
    if (saveStep == 2) {
        val summary = remember(st.state) { controller.summary() }
        AlertDialog(
            onDismissRequest = { saveStep = 0 },
            title = { Text("Résumé des modifications") },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(summary.size) { i -> Text("• " + summary[i], style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
                }
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(
                        onClick = { saveStep = 0; busy = true; vm.commitEdits(st.state, null) { ok -> busy = false; if (ok) actions.back() } },
                        enabled = ui.canWriteSave,
                    ) { Text("Enregistrer") }
                    TextButton(onClick = { saveStep = 0; exportLauncher.launch(ui.saveName ?: "save.sav") }) { Text("Exporter sous…") }
                }
            },
            dismissButton = { TextButton(onClick = { saveStep = 0 }) { Text("Annuler") } },
        )
    }
}

@Composable
private fun BoxesTab(controller: EditorController, ui: AppUi, onEdit: (Slot) -> Unit) {
    val st by controller.ui.collectAsState()
    val game = controller.game
    var box by remember { mutableStateOf(0) }
    var pending by remember { mutableStateOf<Pair<PendingOp, Slot>?>(null) }
    var menuFor by remember { mutableStateOf<Slot?>(null) }
    var addAt by remember { mutableStateOf<Slot?>(null) }
    var addSpecies by remember { mutableStateOf<Species?>(null) }

    fun tap(slot: Slot) {
        val p = pending
        if (p != null) {
            when (p.first) {
                PendingOp.MOVE -> controller.move(p.second, slot)
                PendingOp.COPY -> controller.copy(p.second, slot)
                PendingOp.SWAP -> controller.swap(p.second, slot)
            }
            pending = null
            return
        }
        if (controller.get(slot) != null) menuFor = slot else if (!controller.readOnly) addAt = slot
    }

    Column(Modifier.padding(12.dp).verticalScroll(rememberScrollState())) {
        pending?.let { (op, from) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${op.label} ${from.label()} → touchez la destination", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                TextButton(onClick = { pending = null }) { Text("Annuler") }
            }
        }
        SectionTitle("Équipe (${st.state.party.size}/6)")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (0 until 6).forEach { i ->
                val slot = Slot.party(i)
                SlotCell(controller, ui, slot, st.state.party.getOrNull(i)?.species ?: 0, selected = pending?.second == slot) { tap(slot) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
            IconButton(onClick = { box = (box - 1 + controller.writer.boxCount) % controller.writer.boxCount }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Boîte précédente") }
            Text("Boîte ${box + 1}", style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { box = (box + 1) % controller.writer.boxCount }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Boîte suivante") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), maxItemsInEachRow = 6) {
            (0 until controller.writer.boxSize).forEach { i ->
                val slot = Slot(box, i)
                SlotCell(controller, ui, slot, st.state.boxes.getOrNull(box)?.getOrNull(i)?.species ?: 0, selected = pending?.second == slot) { tap(slot) }
            }
        }
        if (controller.writer.bagEditable.not()) {
            Text("Sac : édition désactivée (offsets des poches non validés sur une save réelle).", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp))
        }
    }

    menuFor?.let { slot ->
        val p = controller.get(slot)
        AlertDialog(
            onDismissRequest = { menuFor = null },
            title = { Text("${slot.label()} · ${p?.let { game.speciesName(it.species) } ?: ""}") },
            text = {
                Column {
                    TextButton(onClick = { menuFor = null; onEdit(slot) }) { Text("Modifier") }
                    if (!controller.readOnly) {
                        PendingOp.entries.forEach { op -> TextButton(onClick = { menuFor = null; pending = op to slot }) { Text(op.label) } }
                        TextButton(onClick = { menuFor = null; controller.delete(slot) }) { Text("Supprimer", color = MaterialTheme.colorScheme.error) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { menuFor = null }) { Text("Fermer") } },
        )
    }
    addAt?.let { slot ->
        if (addSpecies == null) {
            SearchPickerDialog(
                title = "Ajouter dans ${slot.label()}", items = game.species.drop(1), label = { it.name },
                leading = { PokemonIcon(game, ui.icons, it.id, 32.dp) },
                onDismiss = { addAt = null },
                onPick = { addSpecies = it },
            )
        } else {
            var level by remember { mutableStateOf("5") }
            AlertDialog(
                onDismissRequest = { addAt = null; addSpecies = null },
                title = { Text("Niveau de ${addSpecies!!.name}") },
                text = {
                    OutlinedTextField(level, { level = it.filter(Char::isDigit).take(3) }, label = { Text("Niveau (1–100)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                },
                confirmButton = {
                    TextButton(onClick = {
                        controller.add(addSpecies!!.id, (level.toIntOrNull() ?: 5).coerceIn(1, 100), slot)
                        addAt = null; addSpecies = null
                    }) { Text("Ajouter") }
                },
                dismissButton = { TextButton(onClick = { addAt = null; addSpecies = null }) { Text("Annuler") } },
            )
        }
    }
}

@Composable
private fun SlotCell(controller: EditorController, ui: AppUi, slot: Slot, species: Int, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp)
            .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
            .background(if (species == 0) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (species != 0) PokemonIcon(controller.game, ui.icons, species, 44.dp)
    }
}

@Composable
private fun TrainerTab(controller: EditorController) {
    val st by controller.ui.collectAsState()
    val t = st.state.trainer
    val ro = controller.readOnly
    Column(Modifier.padding(12.dp).verticalScroll(rememberScrollState())) {
        TextInput("Nom (7 caractères max.)", t.name, enabled = !ro) { v -> controller.updateTrainer(t.copy(name = v.take(7))) }
        NumberInput("Argent (999 999 max.)", t.money.toInt(), 0..999_999, enabled = !ro) { controller.updateTrainer(t.copy(money = it.toLong())) }
        Row {
            Box(Modifier.weight(1f)) { NumberInput("Heures", t.playHours, 0..999, enabled = !ro) { controller.updateTrainer(t.copy(playHours = it)) } }
            Box(Modifier.weight(1f).padding(start = 8.dp)) { NumberInput("Minutes", t.playMinutes, 0..59, enabled = !ro) { controller.updateTrainer(t.copy(playMinutes = it)) } }
        }
        SectionTitle("Badges (${t.badgeCount}/8)")
        FlowRow {
            (0 until 8).forEach { b ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = (t.badges shr b) and 1 == 1, enabled = !ro, onCheckedChange = { on ->
                        controller.updateTrainer(t.copy(badges = if (on) t.badges or (1 shl b) else t.badges and (1 shl b).inv()))
                    })
                    Text("${b + 1}", Modifier.padding(end = 8.dp))
                }
            }
        }
        Text("TID ${t.tid} · SID ${t.sid}", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun DexTab(controller: EditorController, ui: AppUi) {
    val st by controller.ui.collectAsState()
    val game = controller.game
    var query by remember { mutableStateOf("") }
    val ro = controller.readOnly
    val list = remember(query) { game.species.drop(1).filter { query.isBlank() || it.name.contains(query.trim(), true) } }
    Column(Modifier.padding(12.dp)) {
        Text("Vus ${st.state.seen.size} · Capturés ${st.state.caught.size}")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { controller.setAllDex(seen = true, caught = false) }, enabled = !ro) { Text("Tout vu") }
            OutlinedButton(onClick = { controller.setAllDex(seen = true, caught = true) }, enabled = !ro) { Text("Tout capturé") }
            OutlinedButton(onClick = { controller.setAllDex(seen = false, caught = false) }, enabled = !ro) { Text("Tout effacer") }
        }
        OutlinedTextField(query, { query = it }, label = { Text("Rechercher") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        LazyColumn {
            items(list.size) { i ->
                val sp = list[i]
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                    PokemonIcon(game, ui.icons, sp.id, 36.dp)
                    Text("#${sp.id} ${sp.name}", Modifier.weight(1f).padding(start = 6.dp))
                    Text("Vu")
                    Checkbox(checked = sp.id in st.state.seen, enabled = !ro, onCheckedChange = { controller.setDex(sp.id, it, it && sp.id in st.state.caught) })
                    Text("Capturé")
                    Checkbox(checked = sp.id in st.state.caught, enabled = !ro, onCheckedChange = { controller.setDex(sp.id, it || sp.id in st.state.seen, it) })
                }
            }
        }
    }
}

/** Champ numérique : la valeur n'est appliquée que si elle est valide et dans l'intervalle. */
@Composable
fun NumberInput(label: String, value: Int, range: IntRange, enabled: Boolean = true, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    val parsed = text.toIntOrNull()
    OutlinedTextField(
        value = text,
        onValueChange = { v ->
            text = v.filter(Char::isDigit).take(7)
            text.toIntOrNull()?.let { if (it in range && it != value) onChange(it) }
        },
        label = { Text(label) },
        isError = parsed == null || parsed !in range,
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun TextInput(label: String, value: String, enabled: Boolean = true, onChange: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    val ok = io.github.rycrem.poketeam.core.text.Gen4Charset.canEncode(text)
    OutlinedTextField(
        value = text,
        onValueChange = { v -> text = v; if (io.github.rycrem.poketeam.core.text.Gen4Charset.canEncode(v) && v.isNotEmpty()) onChange(v) },
        label = { Text(label) },
        isError = !ok || text.isEmpty(),
        supportingText = { if (!ok) Text("Caractère non pris en charge par le jeu") },
        enabled = enabled,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}
