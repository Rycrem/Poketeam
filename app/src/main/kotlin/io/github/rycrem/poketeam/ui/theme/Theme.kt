package io.github.rycrem.poketeam.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Light = lightColorScheme(primary = Color(0xFFC62828), secondary = Color(0xFF455A64), tertiary = Color(0xFF1565C0))
private val Dark = darkColorScheme(primary = Color(0xFFFF8A80), secondary = Color(0xFFB0BEC5), tertiary = Color(0xFF90CAF9))

/** Thème clair/sombre, couleurs dynamiques Material You sur Android 12+. */
@Composable
fun PoketeamTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

/** Couleur d'un type d'après son nom dans la ROM, anglais ou français (repli gris pour les types inconnus). */
fun typeColor(name: String): Color = when (name.uppercase().trim()) {
    "NORMAL" -> Color(0xFF9FA19F)
    "FIGHTING", "FIGHT", "COMBAT" -> Color(0xFFFF8000)
    "FLYING", "VOL" -> Color(0xFF81B9EF)
    "POISON" -> Color(0xFF9141CB)
    "GROUND", "SOL" -> Color(0xFF915121)
    "ROCK", "ROCHE" -> Color(0xFFAFA981)
    "BUG", "INSECT", "INSECTE" -> Color(0xFF91A119)
    "GHOST", "SPECTR", "SPECTRE" -> Color(0xFF704170)
    "STEEL", "ACIER" -> Color(0xFF60A1B8)
    "FAIRY", "AETHER", "ÉTHER", "FÉE" -> Color(0xFFEF70EF)
    "FIRE", "FEU" -> Color(0xFFE62829)
    "WATER", "EAU" -> Color(0xFF2980EF)
    "GRASS", "PLANTE" -> Color(0xFF3FA129)
    "ELECTRIC", "ELECTR", "ÉLECTR", "ÉLECTRIK" -> Color(0xFFFAC000)
    "PSYCHIC", "PSYCHC", "PSY" -> Color(0xFFEF4179)
    "ICE", "GLACE" -> Color(0xFF3DCEF3)
    "DRAGON" -> Color(0xFF5060E1)
    "DARK", "TÉNÈB.", "TÉNÈBRES" -> Color(0xFF624D4E)
    else -> Color(0xFF68A090)
}
