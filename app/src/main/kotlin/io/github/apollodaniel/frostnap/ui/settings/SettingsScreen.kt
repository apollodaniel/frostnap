package io.github.apollodaniel.frostnap.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.core.settings.ThemeMode
import io.github.apollodaniel.frostnap.ui.common.Page
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme

@StringRes
private fun nameOf(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

@Composable
fun SettingsScreen(settings: Settings, onChange: ((Settings) -> Settings) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Page(title = stringResource(R.string.settings), modifier = modifier, onBack = onBack) {
        Text(
            text = stringResource(R.string.theme),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() }
        )
        Column(Modifier.selectableGroup()) {
            ThemeMode.entries.forEach { mode ->
                val selected = settings.theme == mode
                ListItem(
                    leadingContent = { RadioButton(selected = selected, onClick = null) },
                    modifier = Modifier
                        .selectable(selected, role = Role.RadioButton) { onChange { it.copy(theme = mode) } }
                        .testTag("theme_${mode.name.lowercase()}")
                ) {
                    Text(stringResource(nameOf(mode)))
                }
            }
        }
        ListItem(
            supportingContent = { Text(stringResource(R.string.dynamic_color_text)) },
            trailingContent = { Switch(checked = settings.dynamicColor, onCheckedChange = null) },
            modifier = Modifier
                .toggleable(settings.dynamicColor, role = Role.Switch) { on -> onChange { it.copy(dynamicColor = on) } }
                .testTag("dynamicColor")
        ) {
            Text(stringResource(R.string.dynamic_color))
        }
    }
}

@Preview
@Composable
private fun SettingsPreview() = FrostnapTheme {
    SettingsScreen(Settings(), {}, {})
}
