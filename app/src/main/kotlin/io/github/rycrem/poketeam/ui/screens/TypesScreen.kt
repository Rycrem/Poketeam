package io.github.rycrem.poketeam.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rycrem.poketeam.core.analysis.TeamAnalysis
import io.github.rycrem.poketeam.ui.AppUi
import io.github.rycrem.poketeam.ui.components.WarningCard
import io.github.rycrem.poketeam.ui.theme.typeColor

/** Table d'efficacité complète (lignes : attaquant, colonnes : défenseur). */
@Composable
fun TypesScreen(ui: AppUi, modifier: Modifier) {
    val game = ui.game ?: return
    val types = TeamAnalysis.usableTypes(game)
    val cell = 30.dp
    Column(modifier.padding(8.dp).verticalScroll(rememberScrollState())) {
        if (!game.typeChartFromRom) WarningCard("La table des types n'a pas pu être extraite de la ROM : la table de la 6e génération est affichée à la place.")
        Text("Lignes : type de l'attaque · Colonnes : type du Pokémon qui défend", style = MaterialTheme.typography.bodySmall)
        Column(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp)) {
            Row {
                Box(Modifier.width(72.dp))
                types.forEach { d ->
                    Box(Modifier.size(cell).background(typeColor(game.typeName(d))), contentAlignment = Alignment.Center) {
                        Text(game.typeName(d).take(3), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            types.forEach { a ->
                Row {
                    Box(Modifier.width(72.dp).size(width = 72.dp, height = cell).background(typeColor(game.typeName(a))).padding(start = 4.dp), contentAlignment = Alignment.CenterStart) {
                        Text(game.typeName(a), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    types.forEach { d ->
                        val f = game.typeChart.factor(a, d)
                        val (bg, label) = when (f) {
                            0 -> Color(0xFF424242) to "0"
                            5 -> Color(0xFFE57373) to "½"
                            20 -> Color(0xFF66BB6A) to "2"
                            else -> Color.Transparent to ""
                        }
                        Box(
                            Modifier.size(cell).border(0.5.dp, MaterialTheme.colorScheme.outlineVariant).background(bg),
                            contentAlignment = Alignment.Center,
                        ) { Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}
