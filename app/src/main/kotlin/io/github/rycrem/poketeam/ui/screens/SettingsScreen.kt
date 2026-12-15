package io.github.rycrem.poketeam.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.rycrem.poketeam.ui.AppActions
import io.github.rycrem.poketeam.ui.AppUi
import io.github.rycrem.poketeam.ui.AppViewModel
import io.github.rycrem.poketeam.ui.Route
import io.github.rycrem.poketeam.ui.components.SectionTitle
import io.github.rycrem.poketeam.ui.components.WarningCard

@Composable
fun SettingsScreen(ui: AppUi, vm: AppViewModel, actions: AppActions) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Réglages") },
                navigationIcon = { IconButton(onClick = actions.back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            SectionTitle("Jeu")
            Text(ui.profileName ?: "Aucun jeu", style = MaterialTheme.typography.bodyLarge)
            ui.game?.let { g ->
                Text("Code ${g.gameCode} · ${g.species.size - 1} espèces · ${g.moves.size - 1} attaques · ${g.zones.size} zones · ${g.trainers.size} dresseurs", style = MaterialTheme.typography.bodySmall)
                g.warnings.forEach { WarningCard(it) }
            }
            OutlinedButton(onClick = actions.pickRom, modifier = Modifier.heightIn(min = 48.dp)) { Text("Extraire depuis une autre ROM") }

            SectionTitle("Save")
            Text(ui.saveName ?: "Aucune save", style = MaterialTheme.typography.bodyLarge)
            ui.saveError?.let { WarningCard(it) }
            if (ui.saveDamaged) WarningCard("Checksums invalides : save endommagée. Restaurez une copie depuis l'historique.")
            if (ui.save != null && !ui.canWriteSave) Text("Écriture non autorisée sur ce fichier : utilisez « Exporter sous… ».", style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = actions.pickSave, modifier = Modifier.heightIn(min = 48.dp)) { Text("Choisir une save") }
                if (ui.saveName != null) OutlinedButton(onClick = { vm.reloadSave() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Recharger") }
                if (ui.saveName != null) OutlinedButton(onClick = vm::forgetSave, modifier = Modifier.heightIn(min = 48.dp)) { Text("Oublier") }
            }
            SwitchRow("Recharger la save au lancement si elle a changé", ui.reloadSaveOnLaunch, vm::setReloadOnLaunch)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ui.save != null && vm.profile?.saveWriter != null) {
                    Button(onClick = { actions.open(Route.Editor()) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Éditeur de save") }
                }
                OutlinedButton(onClick = { actions.open(Route.History) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Historique / copies (${ui.backups.size})") }
            }
            SwitchRow("Mode « légalité » dans l'éditeur", ui.legalityMode, vm::setLegalityMode)

            SectionTitle("Mises à jour")
            Text("Version installée : ${vm.installedVersion}")
            SwitchRow("Vérifier les mises à jour au lancement", ui.checkUpdatesOnLaunch, vm::setCheckUpdates)
            Button(onClick = { vm.checkUpdates(manual = true) }, enabled = !ui.update.checking, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (ui.update.checking) "Vérification…" else "Vérifier maintenant")
            }
            Text(" ", Modifier.padding(bottom = 32.dp))
        }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
