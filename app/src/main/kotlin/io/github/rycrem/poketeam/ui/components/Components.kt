package io.github.rycrem.poketeam.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.ui.theme.typeColor

/** Icône d'une espèce découpée dans la planche PNG extraite de la ROM. */
@Composable
fun PokemonIcon(game: GameData, icons: ImageBitmap?, species: Int, size: Dp = 40.dp) {
    if (icons == null || species <= 0 || !game.hasIcons) {
        Box(Modifier.size(size))
        return
    }
    val cell = game.iconSize
    val cols = game.iconColumns
    Canvas(Modifier.size(size)) {
        val sx = (species % cols) * cell
        val sy = (species / cols) * cell
        if (sy + cell <= icons.height) {
            drawImage(
                image = icons,
                srcOffset = IntOffset(sx, sy),
                srcSize = IntSize(cell, cell),
                dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()),
                filterQuality = FilterQuality.None,
            )
        }
    }
}

@Composable
fun TypeChip(game: GameData, type: Int, modifier: Modifier = Modifier) {
    val name = game.typeName(type)
    Text(
        name,
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(typeColor(name))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
fun TypeRow(game: GameData, types: List<Int>) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { types.distinct().forEach { TypeChip(game, it) } }
}

@Composable
fun StatBar(label: String, value: Int, max: Int = 255, extra: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, modifier = Modifier.width(64.dp), style = MaterialTheme.typography.bodySmall)
        Text(value.toString(), modifier = Modifier.width(40.dp), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
        val frac = (value.toFloat() / max).coerceIn(0f, 1f)
        val color = when {
            value < 50 -> Color(0xFFE53935)
            value < 80 -> Color(0xFFFB8C00)
            value < 110 -> Color(0xFFFDD835)
            else -> Color(0xFF43A047)
        }
        Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxWidth(frac).height(10.dp).background(color))
        }
        if (extra != null) Text(extra, modifier = Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelSmall)
    }
}

/** Carte compacte d'un Pokémon (cible tactile ≥ 48 dp). */
@Composable
fun PokemonCard(
    game: GameData,
    icons: ImageBitmap?,
    species: Int,
    form: Int = 0,
    title: String? = null,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val sp = game.speciesForm(species, form)
    Card(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).let { if (onClick != null) it.clickable(onClick = onClick) else it },
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PokemonIcon(game, icons, species, 40.dp)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(title ?: sp.displayName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TypeRow(game, sp.types)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            trailing?.invoke()
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
}

/** Liste filtrable dans une boîte de dialogue (espèces, attaques, objets…). */
@Composable
fun <T> SearchPickerDialog(
    title: String,
    items: List<T>,
    label: (T) -> String,
    onDismiss: () -> Unit,
    onPick: (T) -> Unit,
    leading: @Composable ((T) -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, items) {
        if (query.isBlank()) items else items.filter { label(it).contains(query.trim(), ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("Rechercher") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.fillMaxWidth().height(360.dp)) {
                    items(filtered.take(300)) { item ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onPick(item) }.padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            leading?.invoke(item)
                            Text(label(item), modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
    )
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier, action: @Composable (() -> Unit)? = null) {
    Column(modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
        action?.invoke()
    }
}

@Composable
fun WarningCard(text: String, action: @Composable (() -> Unit)? = null) {
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.background(MaterialTheme.colorScheme.errorContainer).padding(12.dp).fillMaxWidth()) {
            Text(text, color = MaterialTheme.colorScheme.onErrorContainer)
            action?.invoke()
        }
    }
}
