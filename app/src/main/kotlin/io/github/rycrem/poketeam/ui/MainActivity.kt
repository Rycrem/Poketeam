package io.github.rycrem.poketeam.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rycrem.poketeam.core.edit.Slot
import io.github.rycrem.poketeam.ui.editor.EditorScreen
import io.github.rycrem.poketeam.ui.screens.AdviceScreen
import io.github.rycrem.poketeam.ui.screens.HistoryScreen
import io.github.rycrem.poketeam.ui.screens.PokedexScreen
import io.github.rycrem.poketeam.ui.screens.PokemonDetailScreen
import io.github.rycrem.poketeam.ui.screens.SettingsScreen
import io.github.rycrem.poketeam.ui.screens.SetupScreen
import io.github.rycrem.poketeam.ui.screens.TeamScreen
import io.github.rycrem.poketeam.ui.screens.TypesScreen
import io.github.rycrem.poketeam.ui.screens.UpdateDialog
import io.github.rycrem.poketeam.ui.screens.ZonesScreen
import io.github.rycrem.poketeam.ui.theme.PoketeamTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { PoketeamTheme { PoketeamRoot(vm) } }
    }
}

enum class Tab(val label: String, val icon: ImageVector) {
    TEAM("Équipe", Icons.Filled.Face),
    TYPES("Types", Icons.Filled.Star),
    DEX("Pokédex", Icons.AutoMirrored.Filled.List),
    ZONES("Zones", Icons.Filled.Place),
    ADVICE("Conseils", Icons.Filled.Info),
}

sealed interface Route {
    data class Detail(val species: Int, val form: Int = 0, val slot: Slot? = null) : Route
    data object Settings : Route
    data object History : Route
    data class Editor(val slot: Slot? = null) : Route
}

/** Navigation : barre du bas pour les onglets, pile simple pour les écrans plein écran. */
class Navigator {
    val stack = mutableStateListOf<Route>()
    fun push(r: Route) { stack.add(r) }
    fun pop() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    val top: Route? get() = stack.lastOrNull()
}

@Composable
fun PoketeamRoot(vm: AppViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val nav = remember { Navigator() }
    var tab by rememberSaveable { mutableStateOf(Tab.TEAM) }
    val snackbar = remember { SnackbarHostState() }

    val pickRom = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::onRomPicked) }
    val pickSave = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::onSavePicked) }
    val actions = AppActions(
        pickRom = { pickRom.launch(arrayOf("*/*")) },
        pickSave = { pickSave.launch(arrayOf("*/*")) },
        open = nav::push,
        back = nav::pop,
    )

    LaunchedEffect(ui.message) {
        ui.message?.let { snackbar.showSnackbar(it); vm.consumeMessage() }
    }

    UpdateDialog(vm, ui)
    BackHandler(enabled = nav.top != null) { nav.pop() }

    Box(Modifier.fillMaxSize()) {
        val game = ui.game
        val top = nav.top
        when {
            game == null || ui.extraction != null -> SetupScreen(ui, actions, vm)
            top is Route.Detail -> PokemonDetailScreen(ui, vm, top, actions)
            top == Route.Settings -> SettingsScreen(ui, vm, actions)
            top == Route.History -> HistoryScreen(ui, vm, actions)
            top is Route.Editor -> EditorScreen(ui, vm, top.slot, actions)
            else -> MainTabs(ui, vm, actions, tab) { tab = it }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp))
    }
}

@Composable
private fun MainTabs(ui: AppUi, vm: AppViewModel, actions: AppActions, tab: Tab, onTab: (Tab) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tab.label) },
                actions = {
                    IconButton(onClick = { actions.open(Route.Settings) }) { Icon(Icons.Filled.Settings, contentDescription = "Réglages") }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { onTab(t) },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { padding ->
        val m = Modifier.padding(padding)
        when (tab) {
            Tab.TEAM -> TeamScreen(ui, vm, actions, m)
            Tab.TYPES -> TypesScreen(ui, m)
            Tab.DEX -> PokedexScreen(ui, actions, m)
            Tab.ZONES -> ZonesScreen(ui, actions, m)
            Tab.ADVICE -> AdviceScreen(ui, actions, m)
        }
    }
}

class AppActions(
    val pickRom: () -> Unit,
    val pickSave: () -> Unit,
    val open: (Route) -> Unit,
    val back: () -> Unit,
)
