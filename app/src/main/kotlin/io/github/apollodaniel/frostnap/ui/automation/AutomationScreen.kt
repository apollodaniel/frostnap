package io.github.apollodaniel.frostnap.ui.automation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.automation.Callers
import io.github.apollodaniel.frostnap.core.automation.AllowedApp
import io.github.apollodaniel.frostnap.core.automation.AutomationSettings
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.triggers.say
import io.github.apollodaniel.frostnap.ui.apps.AppIcon
import io.github.apollodaniel.frostnap.ui.common.Heading
import io.github.apollodaniel.frostnap.ui.common.Page
import io.github.apollodaniel.frostnap.ui.common.SwitchItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The line of the settings that leads here. */
@Composable
fun AutomationItem(onOpen: () -> Unit) = ListItem(
    supportingContent = { Text(stringResource(R.string.automation_text)) },
    modifier = Modifier.clickable(role = Role.Button, onClick = onOpen).testTag("openAutomation")
) {
    Text(stringResource(R.string.automation))
}

/** Which apps may start profiles, and what they need to know. */
@Composable
fun AutomationScreen(
    settings: Settings,
    onChange: ((AutomationSettings) -> AutomationSettings) -> Unit,
    onAdd: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val automation = settings.automation
    Page(title = stringResource(R.string.automation), modifier = modifier, onBack = onBack) {
        SwitchItem(
            stringResource(R.string.automation_on),
            stringResource(R.string.automation_on_text),
            automation.on,
            "automationOn"
        ) { on -> onChange { it.copy(on = on) } }
        Column {
            Heading(stringResource(R.string.automation_allowed))
            automation.allowed.forEach { app -> Allowed(app) { onChange { it.remove(app) } } }
            if (automation.allowed.isEmpty()) {
                Text(stringResource(R.string.automation_none), Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("noneAllowed"))
            }
            Button(onClick = onAdd, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("allowApp")) {
                Text(stringResource(R.string.automation_add))
            }
        }
        if (settings.profiles.isNotEmpty()) Identifiers(settings.profiles)
    }
}

/** What Android says now about an app that was allowed. */
private data class Now(val labels: String, val same: Boolean)

@Composable
private fun Allowed(app: AllowedApp, onRemove: () -> Unit) {
    val context = LocalContext.current
    val name = app.packages.firstOrNull().orEmpty()
    val now by produceState(Now(app.packages.joinToString(), same = true), app) {
        value = withContext(Dispatchers.IO) {
            val callers = Callers(context)
            Now(app.packages.joinToString { callers.labelOf(it) }, same = callers.of(name)?.isStill(app) == true)
        }
    }
    val remove = stringResource(R.string.automation_remove_app, now.labels)
    ListItem(
        leadingContent = { AppIcon(name, frozen = false, size = 40.dp) },
        supportingContent = if (now.same) null else ({ Text(stringResource(R.string.automation_changed)) }),
        trailingContent = {
            TextButton(
                onClick = onRemove,
                modifier = Modifier.semantics { contentDescription = remove }.testTag("disallow_$name")
            ) { Text(stringResource(R.string.automation_remove)) }
        },
        modifier = Modifier.testTag("allowed_$name")
    ) {
        Text(now.labels)
    }
}

@Composable
private fun Identifiers(profiles: List<Profile>) {
    val context = LocalContext.current
    Column {
        Heading(stringResource(R.string.automation_ids))
        Text(
            text = stringResource(R.string.automation_ids_text),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        profiles.forEach { profile ->
            ListItem(
                supportingContent = { Text(profile.id, Modifier.testTag("id_${profile.name}")) },
                modifier = Modifier.clickable(role = Role.Button) { context.copy(profile.id) }.testTag("copy_${profile.name}")
            ) {
                Text(profile.name)
            }
        }
    }
}

private fun Context.copy(text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(getString(R.string.automation_ids), text))
    // Android 13 and later say it by themselves.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) say(getString(R.string.automation_copied))
}
