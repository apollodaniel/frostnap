package io.github.apollodaniel.frostnap.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.apollodaniel.frostnap.access.ShizukuAccess
import io.github.apollodaniel.frostnap.settings.SettingsStore
import io.github.apollodaniel.frostnap.ui.about.AboutScreen
import io.github.apollodaniel.frostnap.ui.home.HomeScreen
import io.github.apollodaniel.frostnap.ui.settings.SettingsScreen
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme
import kotlinx.coroutines.launch

private enum class Screen { HOME, SETTINGS, ABOUT }

@Composable
fun FrostnapUi(access: ShizukuAccess, store: SettingsStore) {
    // Nothing is drawn until the settings are read, so the screen never flashes in the wrong theme.
    val settings = store.settings.collectAsStateWithLifecycle(null).value ?: return
    val state by access.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    val goHome = { screen = Screen.HOME }
    // The end-to-end tests find elements by these tags.
    val root = Modifier.semantics { testTagsAsResourceId = true }

    FrostnapTheme(settings) {
        BackHandler(enabled = screen != Screen.HOME, onBack = goHome)
        when (screen) {
            Screen.HOME -> HomeScreen(
                state = state,
                onRequestPermission = access::requestPermission,
                onRetry = access::retry,
                onOpenSettings = { screen = Screen.SETTINGS },
                onOpenAbout = { screen = Screen.ABOUT },
                modifier = root
            )

            Screen.SETTINGS -> SettingsScreen(
                settings = settings,
                onChange = { change -> scope.launch { store.update(change) } },
                onBack = goHome,
                modifier = root
            )

            Screen.ABOUT -> AboutScreen(onBack = goHome, modifier = root)
        }
    }
}
