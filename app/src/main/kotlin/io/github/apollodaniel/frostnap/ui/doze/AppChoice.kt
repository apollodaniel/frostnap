package io.github.apollodaniel.frostnap.ui.doze

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.matching
import io.github.apollodaniel.frostnap.ui.apps.AppFilters
import io.github.apollodaniel.frostnap.ui.apps.AppIcon
import io.github.apollodaniel.frostnap.ui.apps.Loading
import io.github.apollodaniel.frostnap.ui.apps.NoAppFound
import io.github.apollodaniel.frostnap.ui.common.ListPage

/** A list of apps to choose from, where each tap counts at once. The chosen ones are always there, so they can be taken out. */
@Composable
internal fun AppChoice(
    title: String,
    text: String,
    apps: List<AppItem>?,
    chosen: Set<String>,
    onChoose: (String, Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** The ones that cannot be changed, with the reason. */
    locked: Map<String, String> = emptyMap()
) {
    var query by rememberSaveable { mutableStateOf("") }
    var withSystem by rememberSaveable { mutableStateOf(false) }
    val shown = remember(apps, query, withSystem, chosen) { apps?.matching(query, withSystem, always = chosen) }
    ListPage(title = title, snackbar = null, modifier = modifier, onBack = onBack) {
        item(key = "text") { Text(text, Modifier.padding(16.dp)) }
        item(key = "filters") { AppFilters(query, { query = it }, withSystem, { withSystem = it }) }
        when {
            shown == null -> item(key = "loading") { Loading() }

            shown.isEmpty() -> item(key = "empty") { NoAppFound() }

            else -> items(shown, key = { it.name }) { app ->
                Choice(app, app.name in chosen, locked[app.name]) { onChoose(app.name, it) }
            }
        }
    }
}

@Composable
private fun Choice(app: AppItem, chosen: Boolean, locked: String?, onChange: (Boolean) -> Unit) {
    val open = locked == null
    ListItem(
        leadingContent = { AppIcon(app.name, frozen = false, size = 40.dp) },
        supportingContent = locked?.let { { Text(it, Modifier.testTag("locked_${app.name}")) } },
        trailingContent = { Checkbox(checked = chosen, onCheckedChange = null, enabled = open) },
        modifier = Modifier.toggleable(chosen, enabled = open, role = Role.Checkbox, onValueChange = onChange).testTag("choose_${app.name}")
    ) {
        Text(app.label)
    }
}
