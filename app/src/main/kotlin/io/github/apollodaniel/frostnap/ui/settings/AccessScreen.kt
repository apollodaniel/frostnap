package io.github.apollodaniel.frostnap.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.access.HeldChange
import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.ui.common.Heading
import io.github.apollodaniel.frostnap.ui.common.Page
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme

/** One way to get access, as the person sees it. Without a line here, it cannot be chosen. */
private class Way(val kind: AccessKind, @param:StringRes val name: Int, @param:StringRes val text: Int)

private val WAYS = listOf(
    Way(AccessKind.SHIZUKU, R.string.access_shizuku, R.string.access_shizuku_text),
    Way(AccessKind.ROOT, R.string.access_root, R.string.access_root_text),
    Way(AccessKind.DHIZUKU, R.string.access_dhizuku, R.string.access_dhizuku_text),
    Way(AccessKind.OWNER, R.string.access_owner, R.string.access_owner_text)
)

/** The choice between the ways to get access. Nothing changes until the person taps one. */
@Composable
fun AccessScreen(
    chosen: AccessKind,
    suggested: AccessKind,
    held: HeldChange?,
    onChoose: (AccessKind) -> Unit,
    onChooseAnyway: (AccessKind) -> Unit,
    onGiveUp: () -> Unit,
    onOpenOwner: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Page(title = stringResource(R.string.access), modifier = modifier, onBack = onBack) {
        if (held != null) Held(held, onChooseAnyway, onGiveUp)
        Column(Modifier.selectableGroup()) {
            WAYS.forEach { way ->
                ListItem(
                    leadingContent = { RadioButton(selected = way.kind == chosen, onClick = null) },
                    supportingContent = { Text(stringResource(way.text)) },
                    overlineContent = { if (way.kind == suggested) Text(stringResource(R.string.access_suggested)) },
                    modifier = Modifier
                        .selectable(way.kind == chosen, role = Role.RadioButton) {
                            // The steps come first, and the way out is in the same place.
                            if (way.kind == AccessKind.OWNER) {
                                onOpenOwner()
                            } else if (way.kind != chosen) {
                                onChoose(way.kind)
                            }
                        }
                        .testTag("access_${way.kind.name.lowercase()}")
                ) {
                    Text(stringResource(way.name))
                }
            }
        }
        Text(
            text = stringResource(R.string.access_change_text),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp).testTag("accessChange")
        )
    }
}

/** The line in the settings that leads there. */
@Composable
fun AccessSettings(chosen: AccessKind, onOpen: () -> Unit) {
    Column {
        Heading(stringResource(R.string.access))
        ListItem(
            supportingContent = { Text(stringResource(R.string.access_open_text)) },
            modifier = Modifier.clickable(role = Role.Button, onClick = onOpen).testTag("openAccess")
        ) {
            WAYS.firstOrNull { it.kind == chosen }?.let { Text(stringResource(it.name)) }
        }
    }
}

@Composable
private fun Held(held: HeldChange, onAnyway: (AccessKind) -> Unit, onGiveUp: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("accessHeld")
    ) {
        Column(
            Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            Arrangement.spacedBy(8.dp)
        ) {
            val title = if (held.radios) {
                stringResource(R.string.access_radios)
            } else {
                pluralStringResource(R.plurals.access_held, held.apps, held.apps)
            }
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(if (held.radios) R.string.access_radios_text else R.string.access_held_text))
            Button(onClick = onGiveUp, modifier = Modifier.testTag("accessKeep")) { Text(stringResource(R.string.access_keep)) }
            TextButton(onClick = { onAnyway(held.to) }, modifier = Modifier.testTag("accessAnyway")) {
                Text(stringResource(R.string.access_anyway))
            }
        }
    }
}

@Preview
@Composable
private fun AccessPreview() = FrostnapTheme {
    AccessScreen(AccessKind.SHIZUKU, AccessKind.ROOT, HeldChange(AccessKind.ROOT, 2), {}, {}, {}, {}, {})
}
