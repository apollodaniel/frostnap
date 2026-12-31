package io.github.apollodaniel.frostnap.ui.apps

import androidx.compose.foundation.clickable
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.AppState

/** One app of the list. The button is there only when Frostnap can do something. */
@Composable
fun AppRow(app: AppItem, busy: Boolean, onFreeze: () -> Unit, onUnfreeze: () -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val state = app.state
    val text = textOf(state)
    ListItem(
        leadingContent = { AppIcon(app.name, frozen = state is AppState.Frozen || state == AppState.FrozenElsewhere, size = 40.dp) },
        supportingContent = text?.let { { Text(stringResource(it), Modifier.testTag("state_${app.name}")) } },
        trailingContent = {
            // With only "Freeze", a screen reader would say the same for every button of the list.
            when (state) {
                AppState.Free -> {
                    val description = stringResource(R.string.freeze_app, app.label)
                    FilledTonalButton(
                        onClick = onFreeze,
                        enabled = !busy,
                        modifier = Modifier.testTag("freeze_${app.name}").semantics { contentDescription = description }
                    ) { Text(stringResource(R.string.freeze)) }
                }

                is AppState.Frozen -> {
                    val description = stringResource(R.string.unfreeze_app, app.label)
                    OutlinedButton(
                        onClick = onUnfreeze,
                        enabled = !busy,
                        modifier = Modifier.testTag("unfreeze_${app.name}").semantics { contentDescription = description }
                    ) { Text(stringResource(R.string.unfreeze)) }
                }

                AppState.FrozenElsewhere, is AppState.Protected -> Unit
            }
        },
        modifier = modifier.clickable(onClick = onOpen).testTag("app_${app.name}")
    ) {
        Text(app.label)
    }
}
