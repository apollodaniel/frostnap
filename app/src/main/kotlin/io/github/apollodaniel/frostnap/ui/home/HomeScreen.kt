package io.github.apollodaniel.frostnap.ui.home

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import io.github.apollodaniel.frostnap.ui.common.Page
import io.github.apollodaniel.frostnap.ui.common.openLink
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme

private const val SHIZUKU_DOWNLOAD = "https://shizuku.rikka.app/download/"

@Composable
fun HomeScreen(
    state: AccessState,
    onRequestPermission: () -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier
) {
    Page(
        title = stringResource(R.string.app_name),
        modifier = modifier,
        actions = {
            IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("openSettings")) {
                Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings))
            }
            IconButton(onClick = onOpenAbout, modifier = Modifier.testTag("openAbout")) {
                Icon(painterResource(R.drawable.ic_info), stringResource(R.string.about))
            }
        }
    ) {
        AccessCard(state, onRequestPermission, onRetry)
        Text(
            text = stringResource(R.string.early_version),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
        )
    }
}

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
    val ready = state is AccessState.Ready
    val colors = MaterialTheme.colorScheme

    Surface(
        color = if (ready) colors.primaryContainer else colors.secondaryContainer,
        contentColor = if (ready) colors.onPrimaryContainer else colors.onSecondaryContainer,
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
    HomeScreen(AccessState.NeedsPermission, {}, {}, {}, {})
}
