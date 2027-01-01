package io.github.apollodaniel.frostnap.ui.home

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import io.github.apollodaniel.frostnap.access.titleOf
import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.access.Privilege
import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.AppState
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.freeze.matching
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.profiles.ProfileColor
import io.github.apollodaniel.frostnap.core.profiles.ProfileItem
import io.github.apollodaniel.frostnap.ui.apps.AppFilters
import io.github.apollodaniel.frostnap.ui.apps.AppRow
import io.github.apollodaniel.frostnap.ui.apps.Loading
import io.github.apollodaniel.frostnap.ui.apps.NoAppFound
import io.github.apollodaniel.frostnap.ui.common.ListPage
import io.github.apollodaniel.frostnap.ui.common.Page
import io.github.apollodaniel.frostnap.ui.common.openLink
import io.github.apollodaniel.frostnap.ui.profiles.NewProfileButton
import io.github.apollodaniel.frostnap.ui.profiles.profileList
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme

private const val SHIZUKU_DOWNLOAD = "https://shizuku.rikka.app/download/"

private enum class Tab(val tag: String, @param:StringRes val title: Int, @param:DrawableRes val icon: Int) {
    PROFILES("tab_profiles", R.string.profiles, R.drawable.ic_layers),
    APPS("tab_apps", R.string.apps, R.drawable.ic_apps)
}

/** What the lists of the home screen can ask for. */
class HomeActions(
    val onFreezeApp: (AppItem) -> Unit = {},
    val onUnfreezeApp: (AppItem) -> Unit = {},
    val onOpenApp: (AppItem) -> Unit = {},
    val onFreezeProfile: (Profile) -> Unit = {},
    val onUnfreezeProfile: (Profile) -> Unit = {},
    val onOpenProfile: (Profile) -> Unit = {},
    val onNewProfile: () -> Unit = {},
    val onRequestPermission: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onChooseAccess: () -> Unit = {},
    val onOpenOwner: () -> Unit = {},
    val onFreezeAgain: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onOpenAbout: () -> Unit = {}
)

/** With access, the profiles and the apps. Without it, the one step that is missing. */
@Composable
fun HomeScreen(
    access: AccessKind,
    state: AccessState,
    profiles: List<ProfileItem>?,
    apps: List<AppItem>?,
    busy: Set<String>,
    windowOpen: Boolean,
    snackbar: SnackbarHostState,
    on: HomeActions,
    modifier: Modifier = Modifier
) {
    var tab by rememberSaveable { mutableStateOf(Tab.PROFILES) }
    val lists = rememberSaveableStateHolder()
    val title = stringResource(R.string.app_name)
    val actions: @Composable RowScope.() -> Unit = {
        IconButton(onClick = on.onOpenSettings, modifier = Modifier.testTag("openSettings")) {
            Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings))
        }
        IconButton(onClick = on.onOpenAbout, modifier = Modifier.testTag("openAbout")) {
            Icon(painterResource(R.drawable.ic_info), stringResource(R.string.about))
        }
    }
    if (state !is AccessState.Ready) {
        Page(title, modifier, actions = actions) { AccessCard(access, state, on) }
        return
    }

    val tabs: @Composable () -> Unit = {
        NavigationBar {
            Tab.entries.forEach {
                NavigationBarItem(
                    selected = tab == it,
                    onClick = { tab = it },
                    icon = { Icon(painterResource(it.icon), contentDescription = null) },
                    label = { Text(stringResource(it.title)) },
                    modifier = Modifier.testTag(it.tag)
                )
            }
        }
    }
    // Each list keeps its own place, and the search, while the other is open.
    lists.SaveableStateProvider(tab) {
        when (tab) {
            Tab.PROFILES -> ListPage(
                title = title,
                snackbar = snackbar,
                modifier = modifier,
                actions = actions,
                bottomBar = tabs,
                mainAction = { if (!profiles.isNullOrEmpty()) NewProfileButton(on.onNewProfile) }
            ) {
                item(key = "status") { if (windowOpen) WindowLine(on.onFreezeAgain) else ReadyLine(access, state) }
                profileList(profiles, busy, on)
            }

            Tab.APPS -> {
                var query by rememberSaveable { mutableStateOf("") }
                var withSystem by rememberSaveable { mutableStateOf(false) }
                val shown = remember(apps, query, withSystem) { apps?.matching(query, withSystem) }
                ListPage(title, snackbar, modifier, actions = actions, bottomBar = tabs) {
                    item(key = "status") { if (windowOpen) WindowLine(on.onFreezeAgain) else ReadyLine(access, state) }
                    item(key = "filters") { AppFilters(query, { query = it }, withSystem, { withSystem = it }) }
                    when {
                        shown == null -> item(key = "loading") { Loading() }

                        shown.isEmpty() -> item(key = "empty") { NoAppFound() }

                        else -> items(shown, key = { it.name }) { app ->
                            AppRow(app, app.name in busy, { on.onFreezeApp(app) }, { on.onUnfreezeApp(app) }, { on.onOpenApp(app) })
                        }
                    }
                }
            }
        }
    }
}

/** While the apps are free, this is what matters most. */
@Composable
private fun WindowLine(onFreezeAgain: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("status_ready")
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(stringResource(R.string.window_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.window_text), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onFreezeAgain, modifier = Modifier.align(Alignment.End).testTag("freezeAgain")) {
                Text(stringResource(R.string.freeze_again))
            }
        }
    }
}

@Composable
private fun ReadyLine(access: AccessKind, state: AccessState.Ready) {
    val look = lookOf(access, state, HomeActions())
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
                Text(stringResource(titleOf(access, state)), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(look.text), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** How one state looks: what is going on, and the only button that helps. */
internal class Look(
    val tag: String,
    @param:DrawableRes val icon: Int,
    @param:StringRes val title: Int,
    @param:StringRes val text: Int,
    @param:StringRes val action: Int? = null,
    val onAction: (Context) -> Unit = {}
)

internal fun lookOf(access: AccessKind, state: AccessState, on: HomeActions): Look = when (access) {
    AccessKind.SHIZUKU -> lookOfShizuku(state, on.onRequestPermission, on.onRetry)
    AccessKind.ROOT -> lookOfRoot(state, on.onRetry)
    AccessKind.DHIZUKU -> lookOfDhizuku(state, on)
    AccessKind.OWNER -> lookOfOwner(state, on)
}

/** The tags are the same as for Shizuku, because each one means the same. */
private fun lookOfRoot(state: AccessState, onRetry: () -> Unit): Look = when (state) {
    AccessState.NotInstalled -> Look(
        tag = "status_notInstalled",
        icon = R.drawable.ic_error_outline,
        title = R.string.root_missing_title,
        text = R.string.root_missing_text,
        action = R.string.try_again,
        onAction = { onRetry() }
    )

    AccessState.NeedsPermission, AccessState.Blocked -> Look(
        tag = "status_blocked",
        icon = R.drawable.ic_lock_open,
        title = R.string.root_refused_title,
        text = R.string.root_refused_text,
        action = R.string.try_again,
        onAction = { onRetry() }
    )

    AccessState.Connecting -> Look(
        tag = "status_connecting",
        icon = R.drawable.ic_ac_unit,
        title = R.string.connecting_title,
        text = R.string.root_connecting_text
    )

    AccessState.NotRunning, AccessState.Outdated, AccessState.Failed -> Look(
        tag = "status_failed",
        icon = R.drawable.ic_error_outline,
        title = R.string.failed_title,
        text = R.string.root_failed_text,
        action = R.string.try_again,
        onAction = { onRetry() }
    )

    is AccessState.Ready -> Look(
        tag = "status_ready",
        icon = R.drawable.ic_check_circle,
        title = R.string.ready_title,
        text = R.string.root_ready_text
    )
}

private fun lookOfShizuku(state: AccessState, onRequestPermission: () -> Unit, onRetry: () -> Unit): Look = when (state) {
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
fun AccessCard(access: AccessKind, state: AccessState, on: HomeActions) {
    val look = lookOf(access, state, on)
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
            if (state != AccessState.Connecting) {
                TextButton(onClick = on.onChooseAccess, modifier = Modifier.testTag("chooseAccess")) {
                    Text(stringResource(R.string.access_other))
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
    val game = AppItem("com.example.game", "Game", system = false, state = AppState.Frozen(FreezeMode.SUSPEND, 0))
    val profile = ProfileItem(Profile("1", "Games", ProfileColor.PURPLE, apps = setOf(game.name)), active = true, listOf(game))
    HomeScreen(
        AccessKind.SHIZUKU,
        AccessState.Ready(Privilege.ADB),
        listOf(profile),
        listOf(game),
        emptySet(),
        true,
        SnackbarHostState(),
        HomeActions()
    )
}
