package io.github.apollodaniel.frostnap.ui.backup

import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.backup.BackupState
import io.github.apollodaniel.frostnap.backup.Backups
import io.github.apollodaniel.frostnap.core.backup.BackupProblem
import io.github.apollodaniel.frostnap.ui.apps.Loading
import io.github.apollodaniel.frostnap.ui.common.Heading
import io.github.apollodaniel.frostnap.ui.common.Page
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme

/** The line in the settings that opens all of this. */
@Composable
internal fun BackupItem(onOpen: () -> Unit) =
    ActionItem(stringResource(R.string.backup), stringResource(R.string.backup_text), "openBackup", onOpen)

/** Saves a copy of the settings, and brings in one of Frostnap or of the apps that it replaces. */
@Composable
fun BackupScreen(backups: Backups, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by backups.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val saver = rememberLauncherForActivityResult(SaveInDownloads()) { to ->
        if (to != null) backups.save(to)
    }
    // Hail has two files.
    val chooser = rememberLauncherForActivityResult(ChooseFromDownloads()) { from ->
        if (from.isNotEmpty()) backups.read(from)
    }
    val leave = {
        backups.reset()
        onBack()
    }

    when (val current = state) {
        is BackupState.Ready -> {
            BackHandler(onBack = backups::reset)
            ImportScreen(current.plan, onImport = { backups.apply(current) }, onBack = backups::reset, modifier = modifier)
        }

        is BackupState.Done -> {
            BackHandler(onBack = leave)
            DoneScreen(remember { otherApps(context) }, onOpen = { context.openPageOf(it) }, onBack = leave, modifier = modifier)
        }

        else -> {
            BackHandler(onBack = leave)
            StartScreen(
                state = current,
                onSave = { saver.open(FILE_NAME) },
                // Other apps call a JSON file by many types, and its content is checked anyway.
                onChoose = { chooser.open(arrayOf("*/*")) },
                onPaste = { backups.read(context.copiedText()) },
                onBack = leave,
                modifier = modifier
            )
        }
    }
}

private const val FILE_NAME = "frostnap.json"

@Composable
private fun StartScreen(
    state: BackupState,
    onSave: () -> Unit,
    onChoose: () -> Unit,
    onPaste: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Page(title = stringResource(R.string.backup), modifier = modifier, onBack = onBack) {
        // At the top, where it can be seen with any size of text.
        if (state == BackupState.Working) Loading()
        messageOf(state)?.let { message ->
            Text(
                text = stringResource(message),
                color = if (state == BackupState.Saved) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }.testTag("backupMessage")
            )
        }
        ActionItem(stringResource(R.string.backup_save), stringResource(R.string.backup_save_text), "saveBackup", onSave)
        Heading(stringResource(R.string.import_heading))
        Text(stringResource(R.string.import_intro), Modifier.padding(horizontal = 16.dp))
        ActionItem(stringResource(R.string.import_file), stringResource(R.string.import_file_text), "chooseBackup", onChoose)
        ActionItem(stringResource(R.string.import_paste), stringResource(R.string.import_paste_text), "pasteBackup", onPaste)
    }
}

@StringRes
private fun messageOf(state: BackupState): Int? = when (state) {
    BackupState.Saved -> R.string.backup_saved

    BackupState.NotSaved -> R.string.backup_not_saved

    is BackupState.Refused -> when (state.problem) {
        BackupProblem.UNREADABLE -> R.string.import_unreadable
        BackupProblem.TOO_BIG -> R.string.import_too_big
        BackupProblem.UNKNOWN -> R.string.import_unknown
        BackupProblem.DAMAGED -> R.string.import_damaged
        BackupProblem.NEWER -> R.string.import_newer
        BackupProblem.ONLY_TAGS -> R.string.import_only_tags
        BackupProblem.MIXED -> R.string.import_mixed
    }

    else -> null
}

/** [others] are the apps that Frostnap replaces and are still installed, by package, with the name of each one. */
@Composable
private fun DoneScreen(others: Map<String, String>, onOpen: (String) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Page(title = stringResource(R.string.backup), modifier = modifier, onBack = onBack) {
        Text(
            text = stringResource(R.string.import_done),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }.testTag("importDone")
        )
        if (others.isNotEmpty()) {
            Heading(stringResource(R.string.import_turn_off))
            Text(stringResource(R.string.import_turn_off_text), Modifier.padding(horizontal = 16.dp))
            for ((name, label) in others) {
                ListItem(
                    trailingContent = { Icon(painterResource(R.drawable.ic_open_in_new), contentDescription = null) },
                    modifier = Modifier.clickable(role = Role.Button) { onOpen(name) }.testTag("turnOff_$name")
                ) {
                    Text(stringResource(R.string.import_open_page, label))
                }
            }
        }
    }
}

@Composable
private fun ActionItem(title: String, text: String, tag: String, onClick: () -> Unit) {
    ListItem(
        supportingContent = { Text(text) },
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick).testTag(tag)
    ) {
        Text(title)
    }
}

/** Where a copy is easy to find again. Only a suggestion: a phone that does not know this folder opens the last one. */
private val downloads =
    DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:${Environment.DIRECTORY_DOWNLOADS}")

private class SaveInDownloads : ActivityResultContracts.CreateDocument("application/json") {
    override fun createIntent(context: Context, input: String) =
        super.createIntent(context, input).putExtra(DocumentsContract.EXTRA_INITIAL_URI, downloads)
}

private class ChooseFromDownloads : ActivityResultContracts.OpenMultipleDocuments() {
    override fun createIntent(context: Context, input: Array<String>) =
        super.createIntent(context, input).putExtra(DocumentsContract.EXTRA_INITIAL_URI, downloads)
}

private val OTHERS = mapOf("com.aistra.hail" to "Hail", "com.akylas.enforcedoze" to "EnforceDoze")

private fun otherApps(context: Context): Map<String, String> {
    val installed = context.packageManager.getInstalledApplications(0).map { it.packageName }.toSet()
    return OTHERS.filterKeys { it in installed }
}

private fun Context.openPageOf(name: String) {
    try {
        startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", name, null)))
    } catch (e: ActivityNotFoundException) {
        Log.w("FrostnapBackup", "No page of $name", e)
    }
}

/** A phone without an app for files has nothing to choose from. */
private fun <T> ManagedActivityResultLauncher<T, *>.open(input: T) {
    try {
        launch(input)
    } catch (e: ActivityNotFoundException) {
        Log.w("FrostnapBackup", "No app shows the files", e)
    }
}

/** Empty when nothing was copied, or not a text. */
private fun Context.copiedText(): String =
    getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString().orEmpty()

@Preview
@Composable
private fun StartPreview() = FrostnapTheme {
    StartScreen(BackupState.Refused(BackupProblem.DAMAGED), {}, {}, {}, {})
}

@Preview
@Composable
private fun DonePreview() = FrostnapTheme { DoneScreen(OTHERS, {}, {}) }
