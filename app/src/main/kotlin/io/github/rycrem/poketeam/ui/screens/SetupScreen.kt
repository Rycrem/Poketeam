package io.github.rycrem.poketeam.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.rycrem.poketeam.core.game.ExtractionStep
import io.github.rycrem.poketeam.core.game.GameRegistry
import io.github.rycrem.poketeam.ui.AppActions
import io.github.rycrem.poketeam.ui.AppUi
import io.github.rycrem.poketeam.ui.AppViewModel
import io.github.rycrem.poketeam.ui.components.WarningCard

/** Accueil : choix de la ROM et de la save, puis écran de progression par étapes. */
@Composable
fun SetupScreen(ui: AppUi, actions: AppActions, vm: AppViewModel) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().padding(24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Poketeam", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            val ex = ui.extraction
            if (ex == null) {
                Text("Choisissez la ROM (.nds ou .gba) de votre jeu. Tout est extrait localement sur le téléphone ; la ROM n'est ni copiée ni envoyée.")
                Text("Jeux pris en charge : " + GameRegistry.profiles.joinToString { it.displayName }, style = MaterialTheme.typography.bodySmall)
                Button(onClick = actions.pickRom, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Choisir la ROM (.nds / .gba)") }
                OutlinedButton(onClick = actions.pickSave, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(if (ui.saveName != null) "Save : ${ui.saveName}" else "Choisir la save (.sav / .dsv) — facultatif")
                }
                if (ui.saveName != null) Text("Une copie de sécurité de la save est faite dès son ajout.", style = MaterialTheme.typography.bodySmall)
            } else {
                Text("Extraction des données", style = MaterialTheme.typography.titleLarge)
                ExtractionStep.entries.forEach { step ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)) {
                        val done = step in ex.done
                        val current = ex.current == step && !done && ex.running
                        Text(if (done) "✓" else if (current) "…" else "○", modifier = Modifier.width(28.dp))
                        Column(Modifier.weight(1f)) {
                            Text(step.label, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal)
                            if (current) LinearProgressIndicator(progress = { ex.fraction }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                if (ex.running) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.height(24.dp).width(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Lecture de la ROM par morceaux…")
                    }
                }
                ex.error?.let {
                    WarningCard("Échec : $it")
                    Button(onClick = { vm.dismissExtraction(); actions.pickRom() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Choisir une autre ROM") }
                    OutlinedButton(onClick = vm::dismissExtraction, modifier = Modifier.heightIn(min = 48.dp)) { Text("Retour") }
                }
                if (!ex.running && ex.error == null) {
                    ui.game?.warnings?.forEach { WarningCard(it) }
                    if (ui.saveName == null) {
                        OutlinedButton(onClick = actions.pickSave, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Choisir la save (.sav / .dsv)") }
                    }
                    Button(onClick = vm::dismissExtraction, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Continuer") }
                }
            }
        }
    }
}
