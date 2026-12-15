package io.github.rycrem.poketeam.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.rycrem.poketeam.ui.AppUi
import io.github.rycrem.poketeam.ui.AppViewModel

/** Boîte de dialogue de mise à jour : Mettre à jour · Plus tard · Ignorer cette version. */
@Composable
fun UpdateDialog(vm: AppViewModel, ui: AppUi) {
    val u = ui.update
    val release = u.dialog ?: return
    val context = LocalContext.current
    if (u.needsInstallPermission) {
        AlertDialog(
            onDismissRequest = vm::installPermissionHandled,
            title = { Text("Autorisation nécessaire") },
            text = { Text("Pour installer la mise à jour, autorisez Poketeam à installer des applications inconnues dans les paramètres Android, puis revenez et appuyez à nouveau sur « Mettre à jour ».") },
            confirmButton = {
                TextButton(onClick = { vm.installPermissionHandled(); context.startActivity(vm.unknownSourcesIntent()) }) { Text("Ouvrir les paramètres") }
            },
            dismissButton = { TextButton(onClick = vm::installPermissionHandled) { Text("Annuler") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = { if (!u.downloading) vm.updateLater() },
        title = { Text("Version ${release.version} disponible") },
        text = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                Text("Version installée : ${vm.installedVersion}", style = MaterialTheme.typography.bodySmall)
                if (u.downloading) {
                    Text("Téléchargement… ${(u.progress * 100).toInt()} %")
                    LinearProgressIndicator(progress = { u.progress }, modifier = Modifier.fillMaxWidth())
                }
                u.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text(release.notes.ifBlank { "Pas de notes de version." })
            }
        },
        confirmButton = {
            TextButton(onClick = vm::startUpdate, enabled = !u.downloading) { Text("Mettre à jour") }
        },
        dismissButton = {
            Column {
                TextButton(onClick = vm::updateLater, enabled = !u.downloading) { Text("Plus tard") }
                TextButton(onClick = vm::ignoreUpdate, enabled = !u.downloading) { Text("Ignorer cette version") }
            }
        },
    )
}
