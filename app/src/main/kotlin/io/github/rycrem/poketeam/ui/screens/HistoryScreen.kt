package io.github.rycrem.poketeam.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.rycrem.poketeam.data.BackupEntry
import io.github.rycrem.poketeam.ui.AppActions
import io.github.rycrem.poketeam.ui.AppUi
import io.github.rycrem.poketeam.ui.AppViewModel
import io.github.rycrem.poketeam.ui.components.EmptyState
import io.github.rycrem.poketeam.ui.components.WarningCard
import java.text.DateFormat
import java.util.Date

/** Copies automatiques backup_<jeu>_<n> : restaurer, exporter ou supprimer. */
@Composable
fun HistoryScreen(ui: AppUi, vm: AppViewModel, actions: AppActions) {
    var toRestore by remember { mutableStateOf<BackupEntry?>(null) }
    var toDelete by remember { mutableStateOf<BackupEntry?>(null) }
    var toExport by remember { mutableStateOf<BackupEntry?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val e = toExport
        if (uri != null && e != null) vm.exportBackup(e, uri)
        toExport = null
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Historique des saves") },
                navigationIcon = { IconButton(onClick = actions.back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 12.dp)) {
            if (ui.saveDamaged) WarningCard("La save actuelle est endommagée. Restaurez la copie valide la plus récente (marquée ✓).")
            Text("Une copie est faite dès l'ajout de la save, à chaque changement détecté et avant chaque écriture.", style = MaterialTheme.typography.bodySmall)
            if (ui.backups.isEmpty()) EmptyState("Aucune copie pour l'instant.")
            LazyColumn {
                items(ui.backups, key = { it.fileName }) { b ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text((if (b.valid) "✓ " else "⚠ ") + b.fileName, fontWeight = FontWeight.Bold)
                            Text("${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(b.createdAt))} · ${b.reason} · ${b.size / 1024} Ko", style = MaterialTheme.typography.bodySmall)
                            if (!b.valid) Text("Checksums invalides dans cette copie", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            Row {
                                TextButton(onClick = { toRestore = b }, enabled = ui.saveName != null) { Text("Restaurer") }
                                TextButton(onClick = { toExport = b; export.launch(b.fileName) }) { Text("Exporter") }
                                TextButton(onClick = { toDelete = b }) { Text("Supprimer") }
                            }
                        }
                    }
                }
            }
        }
    }
    toRestore?.let { b ->
        AlertDialog(
            onDismissRequest = { toRestore = null },
            title = { Text("Restaurer ${b.fileName} ?") },
            text = { Text("Le fichier de save d'origine sera remplacé par cette copie (la version actuelle est d'abord copiée). Fermez l'émulateur avant, et ne chargez pas de sauvegarde d'état ensuite.") },
            confirmButton = { TextButton(onClick = { vm.restoreBackup(b); toRestore = null }) { Text("Restaurer") } },
            dismissButton = { TextButton(onClick = { toRestore = null }) { Text("Annuler") } },
        )
    }
    toDelete?.let { b ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Supprimer ${b.fileName} ?") },
            confirmButton = { TextButton(onClick = { vm.deleteBackup(b); toDelete = null }) { Text("Supprimer") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Annuler") } },
        )
    }
}
