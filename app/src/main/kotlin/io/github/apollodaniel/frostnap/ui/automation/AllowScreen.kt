package io.github.apollodaniel.frostnap.ui.automation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.automation.Callers
import io.github.apollodaniel.frostnap.core.automation.AllowedApp
import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.matching
import io.github.apollodaniel.frostnap.ui.apps.AppFilters
import io.github.apollodaniel.frostnap.ui.apps.AppIcon
import io.github.apollodaniel.frostnap.ui.apps.Loading
import io.github.apollodaniel.frostnap.ui.apps.NoAppFound
import io.github.apollodaniel.frostnap.ui.common.ListPage
import io.github.apollodaniel.frostnap.ui.profiles.Question
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Finds the app to allow, and asks before it is. */
@Composable
fun AllowScreen(onAllow: (AllowedApp) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val callers = remember(context) { Callers(context) }
    val apps by produceState<List<AppItem>?>(null, callers) { value = withContext(Dispatchers.IO) { callers.candidates() } }
    var query by rememberSaveable { mutableStateOf("") }
    var withSystem by rememberSaveable { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = remember(apps, query, withSystem) { apps?.matching(query, withSystem) }

    ListPage(title = stringResource(R.string.automation_add), snackbar = null, modifier = modifier, onBack = onBack) {
        item(key = "filters") { AppFilters(query, { query = it }, withSystem, { withSystem = it }) }
        when {
            shown == null -> item(key = "loading") { Loading() }

            shown.isEmpty() -> item(key = "empty") { NoAppFound() }

            else -> items(shown, key = { it.name }) { app ->
                ListItem(
                    leadingContent = { AppIcon(app.name, frozen = false, size = 40.dp) },
                    modifier = Modifier.clickable(role = Role.Button) { asking = app.name }.testTag("allow_${app.name}")
                ) {
                    Text(app.label)
                }
            }
        }
    }
    // What is shown is what is allowed: the identity is read once, before the question.
    val caller = remember(asking) { asking?.let(callers::of) } ?: return
    val others = if (caller.packages.size == 1) {
        ""
    } else {
        "\n\n" + stringResource(R.string.automation_allow_shared, caller.packages.joinToString { callers.labelOf(it) })
    }
    Question(
        title = stringResource(R.string.automation_allow_title, callers.labelOf(asking.orEmpty())),
        answer = stringResource(R.string.automation_allow),
        onAnswer = { onAllow(caller.toAllowed()) },
        onCancel = { asking = null },
        modifier = modifier,
        text = stringResource(R.string.automation_allow_text) + others
    )
}
