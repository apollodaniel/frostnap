package io.github.apollodaniel.frostnap.ui.home

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.access.ShizukuAccess
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.access.Privilege
import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.AppState
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.freeze.matching
import io.github.apollodaniel.frostnap.ui.apps.AppRow
import io.github.apollodaniel.frostnap.ui.common.ListPage
import io.github.apollodaniel.frostnap.ui.common.Page
import io.github.apollodaniel.frostnap.ui.common.openLink
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme

private const val SHIZUKU_DOWNLOAD = "https://shizuku.rikka.app/download/"

/** With access, the list of apps. Without it, the one step that is missing. */
@Composable
fun HomeScreen(
    state: AccessState,
    apps: List<AppItem>?,
    busy: Set<String>,
    snackbar: SnackbarHostState,
    onFreeze: (AppItem) -> Unit,
    onUnfreeze: (AppItem) -> Unit,
    onOpenApp: (AppItem) -> Unit,
    onRequestPermission: () -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by rememberSaveable { mutableStateOf("") }
    var withSystem by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.app_name)
    val actions: @Composable RowScope.() -> Unit = {
        IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("openSettings")) {
            Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings))
        }
        IconButton(onClick = onOpenAbout, modifier = Modifier.testTag("openAbout")) {
            Icon(painterResource(R.drawable.ic_info), stringResource(R.string.about))
        }
    }
    if (state !is AccessState.Ready) {
        Page(title, modifier, actions = actions) { AccessCard(state, onRequestPermission, onRetry) }
        return
    }

    val shown = remember(apps, query, withSystem) { apps?.matching(query, withSystem) }
    ListPage(title, snackbar, modifier, actions) {
        item(key = "status") { ReadyLine(state) }
        item(key = "filters") { Filters(query, { query = it }, withSystem, { withSystem = it }) }
        when {
            shown == null -> item(key = "loading") { Loading() }

            shown.isEmpty() -> item(key = "empty") {
                Text(stringResource(R.string.no_app_found), Modifier.padding(horizontal = 16.dp, vertical = 24.dp).testTag("noAppFound"))
            }

            else -> items(shown, key = { it.name }) { app ->
                AppRow(app, app.name in busy, { onFreeze(app) }, { onUnfreeze(app) }, { onOpenApp(app) })
            }
        }
    }
}

@Composable
private fun ReadyLine(state: AccessState.Ready) {
    val look = lookOf(state, {}, {})
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag(look.tag)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
            }
        ) {
            Icon(painterResource(look.icon), contentDescription = null)
            Column {
                Text(stringResource(look.title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(look.text), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Filters(query: String, onQuery: (String) -> Unit, withSystem: Boolean, onWithSystem: (Boolean) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            label = { Text(stringResource(R.string.search_apps)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
            trailingIcon = if (query.isEmpty()) {
                null
            } else {
                {
                    IconButton(onClick = { onQuery("") }, modifier = Modifier.testTag("clearSearch")) {
                        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear_search))
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("search")
        )
        FilterChip(
            selected = withSystem,
            onClick = { onWithSystem(!withSystem) },
            label = { Text(stringResource(R.string.system_apps)) },
            modifier = Modifier.testTag("systemApps")
        )
    }
}

@Composable
private fun Loading() = Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() }

/** How one state looks: what is going on, and the only button that helps. */
private class Look(
    val tag: String,
    @param:DrawableRes val icon: Int,
    @param:StringRes val title: Int,
    @param:StringRes val text: Int,
    @param:StringRes val action: Int? = null,
    val onAction: (Context) -> Unit = {}
)

private fun lookOf(state: AccessState, onRequestPermission: () -> Unit, onRetry: () -> Unit): Look = when (state) {
    AccessState.NotInstalled -> Look(
        tag = "status_notInstalled",
        icon = R.drawable.ic_error_outline,
        title = R.string.not_installed_title,
        text = R.string.not_installed_text,
        action = R.string.get_shizuku,
        onAction = { it.openLink(SHIZUKU_DOWNLOAD) }
    )

    AccessState.NotRunning -> Look(
        tag = "status_notRunning",
        icon = R.drawable.ic_error_outline,
        title = R.string.not_running_title,
        text = R.string.not_running_text,
        action = R.string.open_shizuku,
        onAction = { it.openShizuku() }
    )

    AccessState.Outdated -> Look(
        tag = "status_outdated",
        icon = R.drawable.ic_error_outline,
        title = R.string.outdated_title,
        text = R.string.outdated_text,
        action = R.string.get_shizuku,
        onAction = { it.openLink(SHIZUKU_DOWNLOAD) }
    )

    AccessState.NeedsPermission -> Look(
        tag = "status_needsPermission",
        icon = R.drawable.ic_lock_open,
        title = R.string.needs_permission_title,
        text = R.string.needs_permission_text,
        action = R.string.allow_access,
        onAction = { onRequestPermission() }
    )

    AccessState.Blocked -> Look(
        tag = "status_blocked",
        icon = R.drawable.ic_lock_open,
        title = R.string.blocked_title,
        text = R.string.blocked_text,
        action = R.string.open_shizuku,
        onAction = { it.openShizuku() }
    )

    AccessState.Connecting -> Look(
        tag = "status_connecting",
        icon = R.drawable.ic_ac_unit,
        title = R.string.connecting_title,
        text = R.string.connecting_text
    )

    AccessState.Failed -> Look(
        tag = "status_failed",
        icon = R.drawable.ic_error_outline,
        title = R.string.failed_title,
        text = R.string.failed_text,
        action = R.string.try_again,
        onAction = { onRetry() }
    )

    is AccessState.Ready -> Look(
        tag = "status_ready",
        icon = R.drawable.ic_check_circle,
        title = R.string.ready_title,
        text = if (state.privilege == Privilege.ROOT) R.string.ready_root_text else R.string.ready_adb_text
    )
}

@Composable
private fun AccessCard(state: AccessState, onRequestPermission: () -> Unit, onRetry: () -> Unit) {
    val look = lookOf(state, onRequestPermission, onRetry)
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme

    Surface(
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag(look.tag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp).semantics { liveRegion = LiveRegionMode.Polite }
        ) {
            if (state == AccessState.Connecting) {
                CircularProgressIndicator(Modifier.size(56.dp), color = colors.primary)
            } else {
                Surface(color = colors.surface, contentColor = colors.primary, shape = CircleShape) {
                    Icon(painterResource(look.icon), contentDescription = null, modifier = Modifier.padding(16.dp).size(32.dp))
                }
            }
            Text(
                text = stringResource(look.title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
            Text(stringResource(look.text), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            if (look.action != null) {
                Button(onClick = { look.onAction(context) }, modifier = Modifier.padding(top = 8.dp).testTag("primaryAction")) {
                    Text(stringResource(look.action))
                }
            }
        }
    }
}

private fun Context.openShizuku() {
    val intent = packageManager.getLaunchIntentForPackage(ShizukuAccess.MANAGER_PACKAGE)
    if (intent != null) startActivity(intent) else openLink(SHIZUKU_DOWNLOAD)
}

@Preview
@Composable
private fun HomePreview() = FrostnapTheme {
    val apps = listOf(
        AppItem("com.example.game", "Game", system = false, state = AppState.Free),
        AppItem("com.example.shop", "Shop", system = false, state = AppState.Frozen(FreezeMode.SUSPEND, 0))
    )
    HomeScreen(AccessState.Ready(Privilege.ADB), apps, emptySet(), SnackbarHostState(), {}, {}, {}, {}, {}, {}, {})
}
