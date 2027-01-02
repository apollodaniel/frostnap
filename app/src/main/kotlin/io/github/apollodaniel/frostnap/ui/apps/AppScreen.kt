package io.github.apollodaniel.frostnap.ui.apps

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.AppState
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.ui.common.Page
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme

/** Everything about one app, and the choice between the ways to freeze it. */
@Composable
fun AppScreen(
    app: AppItem,
    canHide: Boolean,
    canDisable: Boolean,
    exempt: Boolean,
    busy: Boolean,
    snackbar: SnackbarHostState,
    onFreeze: (FreezeMode) -> Unit,
    onUnfreeze: () -> Unit,
    onOpenForNow: () -> Unit,
    onClearExemption: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** Free only until the person leaves it. */
    opened: Boolean = false,
    /** Without it, nobody can tell when the person leaves the app. */
    knowsOpenApp: Boolean = true,
    onKeepOpen: () -> Unit = {},
    /** Null when the home screen has no shortcuts. */
    onPin: (() -> Unit)? = null
) {
    val state = app.state
    Page(title = app.label, modifier = modifier, onBack = onBack, snackbar = snackbar) {
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app.name, frozen = state is AppState.Frozen || state == AppState.FrozenElsewhere, size = 56.dp)
                Column {
                    Text(app.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = stringResource(textOf(state) ?: R.string.state_free),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("appState")
                    )
                    if (state is AppState.Frozen) Text(since(state.since), style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (state == AppState.Free && opened) {
                Choice(if (knowsOpenApp) R.string.opened_text else R.string.opened_text_until_off) {
                    Button(onClick = onKeepOpen, enabled = !busy, modifier = Modifier.testTag("keepOpen")) {
                        Text(stringResource(R.string.keep_unfrozen))
                    }
                }
            }
            if (state == AppState.Free) {
                if (exempt) Exemption(busy, onClearExemption)
                Choice(R.string.suspend_text) {
                    Button(onClick = { onFreeze(FreezeMode.SUSPEND) }, enabled = !busy, modifier = Modifier.testTag("suspend")) {
                        Text(stringResource(R.string.suspend))
                    }
                }
                if (canDisable) {
                    Choice(R.string.disable_text) {
                        OutlinedButton(onClick = {
                            onFreeze(FreezeMode.DISABLE)
                        }, enabled = !busy, modifier = Modifier.testTag("disable")) {
                            Text(stringResource(R.string.disable))
                        }
                    }
                }
                if (canHide) {
                    Choice(R.string.hide_text) {
                        OutlinedButton(onClick = { onFreeze(FreezeMode.HIDE) }, enabled = !busy, modifier = Modifier.testTag("hide")) {
                            Text(stringResource(R.string.hide))
                        }
                    }
                }
            }
            if (state is AppState.Frozen) {
                Choice(if (knowsOpenApp) R.string.open_for_now_text else R.string.open_for_now_text_until_off) {
                    Button(onClick = onOpenForNow, enabled = !busy, modifier = Modifier.testTag("openForNow")) {
                        Text(stringResource(R.string.open_for_now))
                    }
                }
                Choice(R.string.unfreeze_text) {
                    OutlinedButton(onClick = onUnfreeze, enabled = !busy, modifier = Modifier.testTag("unfreeze")) {
                        Text(stringResource(R.string.unfreeze))
                    }
                }
            }
            if (state == AppState.FrozenElsewhere) Text(stringResource(R.string.elsewhere_text))
            if (state is AppState.Protected) Text(stringResource(R.string.protected_text))
            if (onPin != null && (state == AppState.Free || state is AppState.Frozen)) {
                Choice(R.string.pin_app_text) {
                    OutlinedButton(onClick = onPin, modifier = Modifier.testTag("pinApp")) { Text(stringResource(R.string.pin_app)) }
                }
            }
        }
    }
}

@Composable
private fun since(time: Long): String {
    val date = DateUtils.formatDateTime(LocalContext.current, time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)
    return stringResource(R.string.since, date)
}

/** What happens first, and then the button that does it. */
@Composable
private fun Choice(@StringRes text: Int, button: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
        button()
    }
}

@Composable
private fun Exemption(busy: Boolean, onClear: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().testTag("exemption")
    ) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.exempt_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.exempt_text))
            Button(onClick = onClear, enabled = !busy, modifier = Modifier.testTag("clearExemption")) {
                Text(stringResource(R.string.clear_exemption))
            }
        }
    }
}

@Preview
@Composable
private fun AppPreview() = FrostnapTheme {
    val app = AppItem("com.example.game", "Game", system = false, state = AppState.Free)
    AppScreen(app, canHide = true, canDisable = true, exempt = true, busy = false, SnackbarHostState(), {}, {}, {}, {}, {})
}
