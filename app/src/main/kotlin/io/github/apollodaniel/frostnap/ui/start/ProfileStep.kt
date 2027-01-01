package io.github.apollodaniel.frostnap.ui.start

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.AppState
import io.github.apollodaniel.frostnap.core.freeze.matching
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.usage.LastUse
import io.github.apollodaniel.frostnap.core.usage.rarelyUsed
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.ui.apps.AppFilters
import io.github.apollodaniel.frostnap.ui.apps.Loading
import io.github.apollodaniel.frostnap.ui.apps.NoAppFound
import io.github.apollodaniel.frostnap.ui.common.Heading
import io.github.apollodaniel.frostnap.ui.common.ListPage
import io.github.apollodaniel.frostnap.ui.profiles.Choice
import io.github.apollodaniel.frostnap.ui.profiles.SaveBar
import io.github.apollodaniel.frostnap.ui.profiles.namesSaver
import io.github.apollodaniel.frostnap.usage.UsageReader
import java.util.UUID

/** The first profile: the apps that are rarely used come first, and none of them is chosen for the person. */
@Composable
fun ProfileStep(
    title: @Composable () -> Unit,
    apps: List<AppItem>?,
    service: IPrivilegedService?,
    busy: Set<String>,
    onSave: (Profile) -> Unit,
    onSkip: @Composable () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val id = rememberSaveable { UUID.randomUUID().toString() }
    val suggestedName = stringResource(R.string.first_profile_name)
    var name by rememberSaveable { mutableStateOf(suggestedName) }
    var chosen by rememberSaveable(stateSaver = namesSaver) { mutableStateOf(emptySet()) }
    var query by rememberSaveable { mutableStateOf("") }
    var withSystem by rememberSaveable { mutableStateOf(false) }

    // Null while it is being read, so that the list does not change under the finger.
    val uses by produceState<Map<String, LastUse>?>(null, service) {
        if (service != null) value = UsageReader(context).read(service)
    }
    val rare = remember(apps, uses) { uses?.let { apps?.rarelyUsed(it) } }
    val others = remember(apps, rare, query, withSystem, chosen) {
        rare?.let { apart ->
            apps?.matching(query, withSystem, always = chosen)?.filter { it.state !is AppState.Protected && it !in apart }
        }
    }

    val choice: @Composable (AppItem) -> Unit = { app ->
        Choice(app, app.name in chosen, uses?.get(app.name)?.let { textOf(it) }) { on ->
            chosen = if (on) chosen + app.name else chosen - app.name
        }
    }
    ListPage(
        title = stringResource(R.string.app_name),
        snackbar = null,
        modifier = modifier,
        onBack = onBack,
        actions = { onSkip() },
        bottomBar = {
            SaveBar(enabled = name.isNotBlank() && chosen.isNotEmpty() && id !in busy) {
                onSave(Profile(id, name.trim(), apps = chosen))
            }
        }
    ) {
        item(key = "title") { title() }
        item(key = "name") {
            TextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.profile_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("profileName")
            )
        }
        if (rare == null || others == null) {
            item(key = "loading") { Loading() }
            return@ListPage
        }
        if (rare.isNotEmpty()) {
            item(key = "rare") { Heading(stringResource(R.string.rarely_used)) }
            item(key = "rareText") {
                Text(
                    text = stringResource(R.string.rarely_used_text),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
            items(rare, key = { it.name }) { choice(it) }
        }
        item(key = "others") { Heading(stringResource(if (rare.isEmpty()) R.string.apps else R.string.other_apps)) }
        item(key = "filters") { AppFilters(query, { query = it }, withSystem, { withSystem = it }) }
        if (others.isEmpty()) item(key = "empty") { NoAppFound() }
        items(others, key = { it.name }) { choice(it) }
    }
}

/** Null when Android remembers too little to say anything. */
@Composable
private fun textOf(use: LastUse): String? = when (use) {
    is LastUse.Ago if use.days == 0 -> stringResource(R.string.use_today)
    is LastUse.Ago -> pluralStringResource(R.plurals.use_days_ago, use.days, use.days)
    is LastUse.Never -> stringResource(R.string.use_never)
    is LastUse.Before -> if (use.days > 0) pluralStringResource(R.plurals.use_before, use.days, use.days) else null
}
