package io.github.apollodaniel.frostnap.ui.owner

import android.content.ClipData
import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.ui.common.Heading
import io.github.apollodaniel.frostnap.ui.common.Page
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme
import kotlinx.coroutines.launch

/** What the screen shows: whether Frostnap owns the device, uses that, and may know which app is open. */
data class OwnerStatus(
    val owner: Boolean,
    val inUse: Boolean,
    val knowsOpenApp: Boolean,
    val stopping: Boolean = false,
    val failed: Boolean = false
)

/** How to make Frostnap the device owner, what that cannot do, and the only safe way out of it. */
@Composable
fun OwnerScreen(
    status: OwnerStatus,
    command: String,
    onUse: () -> Unit,
    onStop: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Page(title = stringResource(R.string.owner), modifier = modifier, onBack = onBack) {
        Line(R.string.owner_text)
        if (!status.owner) Steps(command)
        Limits()
        if (status.owner) {
            OpenApp(status.knowsOpenApp)
            if (!status.inUse) {
                Button(onClick = onUse, modifier = Modifier.padding(horizontal = 16.dp).testTag("useOwner")) {
                    Text(stringResource(R.string.owner_use))
                }
            }
            Stop(status.failed, status.stopping, onStop)
        }
    }
}

@Composable
private fun Line(@StringRes text: Int) =
    Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))

@Composable
private fun Steps(command: String) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val label = stringResource(R.string.owner)

    Heading(stringResource(R.string.owner_steps))
    Line(R.string.owner_step_accounts)
    Line(R.string.owner_step_command)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    ) {
        SelectionContainer {
            Text(command, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(16.dp).testTag("ownerCommand"))
        }
    }
    OutlinedButton(
        onClick = { scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(label, command))) } },
        modifier = Modifier.padding(horizontal = 16.dp).testTag("copyCommand")
    ) {
        Text(stringResource(R.string.owner_copy))
    }
    Line(R.string.owner_step_back)
}

@Composable
private fun Limits() {
    Heading(stringResource(R.string.owner_limits))
    Line(R.string.owner_limit_doze)
    Line(R.string.owner_limit_close)
    Line(R.string.owner_limit_uninstall)
}

/** Without it, freezing with the screen would also take the app that is open. */
@Composable
private fun OpenApp(known: Boolean) {
    val context = LocalContext.current
    Heading(stringResource(R.string.screen_off))
    Line(if (known) R.string.usage_allowed else R.string.usage_needed)
    if (!known) {
        OutlinedButton(
            onClick = { context.startActivity(Intent(AndroidSettings.ACTION_USAGE_ACCESS_SETTINGS)) },
            modifier = Modifier.padding(horizontal = 16.dp).testTag("openUsage")
        ) {
            Text(stringResource(R.string.usage_open))
        }
    }
}

@Composable
private fun Stop(failed: Boolean, stopping: Boolean, onStop: () -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    Heading(stringResource(R.string.owner_stop))
    Line(R.string.owner_stop_text)
    if (failed) {
        Text(
            stringResource(R.string.owner_stop_failed),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 16.dp).testTag("ownerStopFailed").semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
    OutlinedButton(
        onClick = { asking = true },
        enabled = !stopping,
        modifier = Modifier.padding(horizontal = 16.dp).testTag("stopOwner")
    ) {
        Text(stringResource(R.string.owner_stop))
    }
    if (!asking) return
    AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.owner_stop_title)) },
        text = { Text(stringResource(R.string.owner_stop_text)) },
        confirmButton = {
            TextButton(
                onClick = {
                    asking = false
                    onStop()
                },
                modifier = Modifier.testTag("confirmStopOwner")
            ) {
                Text(stringResource(R.string.owner_stop))
            }
        },
        dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) } },
        // The window of a dialog does not get this from the screen below it.
        modifier = Modifier.semantics { testTagsAsResourceId = true }
    )
}

@Preview
@Composable
private fun GuidePreview() = FrostnapTheme {
    OwnerScreen(OwnerStatus(owner = false, inUse = false, knowsOpenApp = false), "adb shell dpm set-device-owner", {}, {}, {})
}

@Preview
@Composable
private fun OwnerPreview() = FrostnapTheme {
    Column(verticalArrangement = Arrangement.Top) {
        OwnerScreen(OwnerStatus(owner = true, inUse = true, knowsOpenApp = false, failed = true), "", {}, {}, {})
    }
}
