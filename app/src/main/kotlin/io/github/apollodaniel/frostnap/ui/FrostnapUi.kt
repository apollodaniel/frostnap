package io.github.apollodaniel.frostnap.ui

import androidx.activity.compose.BackHandler
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.access.ShizukuAccess
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.freeze.FreezeActions
import io.github.apollodaniel.frostnap.freeze.Freezer
import io.github.apollodaniel.frostnap.settings.SettingsStore
import io.github.apollodaniel.frostnap.ui.about.AboutScreen
import io.github.apollodaniel.frostnap.ui.apps.AppScreen
import io.github.apollodaniel.frostnap.ui.apps.textOf
import io.github.apollodaniel.frostnap.ui.home.HomeScreen
import io.github.apollodaniel.frostnap.ui.settings.SettingsScreen
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private enum class Screen { HOME, SETTINGS, ABOUT, APP }

@Composable
fun FrostnapUi(access: ShizukuAccess, store: SettingsStore, freezer: Freezer, actions: FreezeActions) {
    // Nothing is drawn until the settings are read, so the screen never flashes in the wrong theme.
    val settings = store.settings.collectAsStateWithLifecycle(null).value ?: return
    val state by access.state.collectAsStateWithLifecycle()
    val apps by freezer.apps.collectAsStateWithLifecycle(null)
    val exempt by freezer.exempt.collectAsStateWithLifecycle()
    val busy by actions.busy.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val lists = rememberSaveableStateHolder()
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val goHome = { screen = Screen.HOME }
    val open = { app: AppItem ->
        opened = app.name
        screen = Screen.APP
    }
    // The end-to-end tests find elements by these tags.
    val root = Modifier.semantics { testTagsAsResourceId = true }

    FrostnapTheme(settings) {
        BackHandler(enabled = screen != Screen.HOME, onBack = goHome)
        Notices(actions, snackbar, open)
        when (screen) {
            // Keeps the search and the place in the list while another screen is open.
            Screen.HOME -> lists.SaveableStateProvider(Screen.HOME) {
                HomeScreen(
                    state = state,
                    apps = apps,
                    busy = busy,
                    snackbar = snackbar,
                    onFreeze = actions::freeze,
                    onUnfreeze = actions::unfreeze,
                    onOpenApp = open,
                    onRequestPermission = access::requestPermission,
                    onRetry = access::retry,
                    onOpenSettings = { screen = Screen.SETTINGS },
                    onOpenAbout = { screen = Screen.ABOUT },
                    modifier = root
                )
            }

            Screen.SETTINGS -> SettingsScreen(
                settings = settings,
                onChange = { change -> scope.launch { store.update(change) } },
                onBack = goHome,
                modifier = root
            )

            Screen.ABOUT -> AboutScreen(onBack = goHome, modifier = root)

            Screen.APP -> {
                val list = apps
                val app = list?.firstOrNull { it.name == opened }
                // Without access nothing can be done here, and the home screen says what is missing.
                val leave = state !is AccessState.Ready || (list != null && app == null)
                LaunchedEffect(leave) { if (leave) goHome() }
                if (app != null) {
                    AppScreen(
                        app = app,
                        exempt = app.name in exempt,
                        busy = app.name in busy,
                        snackbar = snackbar,
                        onFreeze = { mode -> actions.freeze(app, mode) },
                        onUnfreeze = { actions.unfreeze(app) },
                        onClearExemption = { actions.clearExemption(app) },
                        onBack = goHome,
                        modifier = root
                    )
                }
            }
        }
    }
}

/** Says how a tap ended, on whatever screen is open, with the way to undo it or to know more. */
@Composable
private fun Notices(actions: FreezeActions, snackbar: SnackbarHostState, onOpen: (AppItem) -> Unit) {
    val resources = LocalResources.current
    val currentOnOpen by rememberUpdatedState(onOpen)
    LaunchedEffect(actions, snackbar, resources) {
        // A new tap replaces the message of the one before, instead of waiting for it to go away.
        actions.notices.collectLatest { notice ->
            val button = when (notice.result) {
                FreezeResult.DONE -> R.string.undo
                FreezeResult.EXEMPT -> R.string.details
                else -> null
            }
            val answer = snackbar.showSnackbar(
                message = resources.getString(textOf(notice), notice.app.label),
                actionLabel = button?.let(resources::getString),
                duration = SnackbarDuration.Long
            )
            if (answer == SnackbarResult.ActionPerformed) {
                if (notice.result == FreezeResult.DONE) actions.unfreeze(notice.app) else currentOnOpen(notice.app)
            }
        }
    }
}
