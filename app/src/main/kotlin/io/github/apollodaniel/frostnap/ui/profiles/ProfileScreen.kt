package io.github.apollodaniel.frostnap.ui.profiles

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.AppState
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.profiles.ProfileItem
import io.github.apollodaniel.frostnap.freeze.FreezeActions
import io.github.apollodaniel.frostnap.ui.apps.AppIcon
import io.github.apollodaniel.frostnap.ui.apps.problemOf
import io.github.apollodaniel.frostnap.ui.apps.textOf
import io.github.apollodaniel.frostnap.ui.common.ListPage
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme

/**
 * One profile: what is going on with each app, and the button that changes all of them. [onPin] is null when the home screen
 * of the phone takes no shortcuts.
 */
@Composable
fun ProfileScreen(
    item: ProfileItem,
    problems: Map<String, FreezeResult>,
    busy: Set<String>,
    snackbar: SnackbarHostState,
    onChoose: () -> Unit,
    onChooseNone: () -> Unit,
    onOpenApp: (AppItem) -> Unit,
    onOpenForNow: (AppItem) -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onPin: (() -> Unit)?,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = item.profile
    val waiting = profile.id in busy || FreezeActions.NO_PROFILE in busy
    var deleting by rememberSaveable { mutableStateOf(false) }
    ListPage(
        title = profile.name,
        snackbar = snackbar,
        modifier = modifier,
        onBack = onBack,
        actions = {
            IconButton(onClick = onEdit, enabled = !waiting, modifier = Modifier.testTag("editProfile")) {
                Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.edit_profile))
            }
            IconButton(onClick = onDuplicate, enabled = !waiting, modifier = Modifier.testTag("duplicateProfile")) {
                Icon(painterResource(R.drawable.ic_content_copy), stringResource(R.string.duplicate_profile))
            }
            IconButton(onClick = { deleting = true }, enabled = !waiting, modifier = Modifier.testTag("deleteProfile")) {
                Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete_profile))
            }
        }
    ) {
        item(key = "profile") { Summary(item, waiting, onChoose, onChooseNone, onPin) }
        items(item.apps, key = { it.name }) { app ->
            val problem = problems[app.name].takeIf { item.active }
            ProfileAppRow(app, problem, waiting || app.name in busy, { onOpenApp(app) }, { onOpenForNow(app) })
        }
    }
    if (deleting) {
        Question(
            title = stringResource(R.string.delete_profile_title, profile.name),
            text = stringResource(R.string.delete_profile_text),
            answer = stringResource(R.string.delete),
            onAnswer = {
                deleting = false
                onDelete()
            },
            onCancel = { deleting = false },
            modifier = modifier
        )
    }
}

@Composable
private fun Summary(item: ProfileItem, busy: Boolean, onChoose: () -> Unit, onChooseNone: () -> Unit, onPin: (() -> Unit)?) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ProfileBadge(item.profile, 56.dp)
            Column {
                Text(
                    text = if (item.active) stateOf(item) else stringResource(R.string.not_chosen),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.testTag("profileState")
                )
                if (!item.active) Text(stateOf(item), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (item.active) {
            if (item.incomplete) {
                Button(onClick = onChoose, enabled = !busy, modifier = Modifier.testTag("freezeRest")) {
                    Text(stringResource(R.string.freeze_rest))
                }
            }
            OutlinedButton(onClick = onChooseNone, enabled = !busy, modifier = Modifier.testTag("chooseNone")) {
                Text(stringResource(R.string.choose_none))
            }
        } else if (item.apps.isNotEmpty()) {
            Button(onClick = onChoose, enabled = !busy, modifier = Modifier.testTag("chooseProfile")) {
                Text(stringResource(R.string.choose))
            }
        }
        if (onPin != null) {
            // In line with the buttons above it.
            TextButton(onClick = onPin, contentPadding = PaddingValues(), modifier = Modifier.testTag("pinProfile")) {
                Text(stringResource(R.string.pin_profile))
            }
        }
    }
}

@Composable
private fun ProfileAppRow(app: AppItem, problem: FreezeResult?, busy: Boolean, onOpen: () -> Unit, onOpenForNow: () -> Unit) {
    val state = app.state
    val text = if (state == AppState.Free && problem != null) problemOf(problem) else textOf(state) ?: R.string.state_free
    ListItem(
        leadingContent = { AppIcon(app.name, frozen = state is AppState.Frozen || state == AppState.FrozenElsewhere, size = 40.dp) },
        supportingContent = {
            Column {
                Text(stringResource(text), Modifier.testTag("state_${app.name}"))
                if (state is AppState.Frozen) {
                    val description = stringResource(R.string.open_app_for_now, app.label)
                    TextButton(
                        onClick = onOpenForNow,
                        enabled = !busy,
                        // In line with the text above it.
                        contentPadding = PaddingValues(),
                        modifier = Modifier.testTag("openForNow_${app.name}").semantics { contentDescription = description }
                    ) { Text(stringResource(R.string.open_for_now)) }
                }
            }
        },
        modifier = Modifier.clickable(onClick = onOpen).testTag("app_${app.name}")
    ) {
        Text(app.label)
    }
}

/** Asks before something that cannot be undone. [modifier] is the one of the screen, because a dialog is a window of its own. */
@Composable
fun Question(
    title: String,
    answer: String,
    onAnswer: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null
) = AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(title) },
    text = text?.let { { Text(it) } },
    confirmButton = { TextButton(onClick = onAnswer, modifier = Modifier.testTag("confirm")) { Text(answer) } },
    dismissButton = { TextButton(onClick = onCancel, modifier = Modifier.testTag("cancel")) { Text(stringResource(R.string.cancel)) } },
    modifier = modifier
)

@Preview
@Composable
private fun ProfilePreview() = FrostnapTheme {
    val apps = listOf(
        AppItem("com.example.game", "Game", system = false, state = AppState.Frozen(FreezeMode.SUSPEND, 0)),
        AppItem("com.example.chat", "Chat", system = false, state = AppState.Free)
    )
    val item = ProfileItem(Profile("1", "Games", apps = apps.map { it.name }.toSet()), active = true, apps)
    ProfileScreen(item, mapOf("com.example.chat" to FreezeResult.EXEMPT), emptySet(), SnackbarHostState(), {
    }, {}, {}, {}, {}, {}, {}, {}, {})
}
