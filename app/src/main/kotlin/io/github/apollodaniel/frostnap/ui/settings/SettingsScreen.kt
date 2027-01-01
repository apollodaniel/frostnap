package io.github.apollodaniel.frostnap.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.access.Ability
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.core.settings.ThemeMode
import io.github.apollodaniel.frostnap.ui.automation.AutomationItem
import io.github.apollodaniel.frostnap.ui.backup.BackupItem
import io.github.apollodaniel.frostnap.ui.backup.delayText
import io.github.apollodaniel.frostnap.ui.common.Heading
import io.github.apollodaniel.frostnap.ui.common.Page
import io.github.apollodaniel.frostnap.ui.common.SwitchItem
import io.github.apollodaniel.frostnap.ui.doze.DozeLinks
import io.github.apollodaniel.frostnap.ui.doze.DozePage
import io.github.apollodaniel.frostnap.ui.owner.DozeUnavailable
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme
import io.github.apollodaniel.frostnap.updates.Store

@StringRes
private fun nameOf(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

@Composable
fun SettingsScreen(
    settings: Settings,
    stores: List<Store>,
    onChange: ((Settings) -> Settings) -> Unit,
    onUpdate: (Store) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAutomation: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenAccess: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDoze: (DozePage) -> Unit = {}
) {
    Page(title = stringResource(R.string.settings), modifier = modifier, onBack = onBack) {
        ScreenOffSettings(settings, onChange, onOpenHistory)
        if (settings.changesSystem) SwitchSettings(settings, onChange)
        if (settings.watchesScreen) ExceptionSettings(settings, onChange)
        if (settings.changesSystem) DozeLinks(onOpenDoze)
        UpdateSettings(settings, stores, onChange, onUpdate)
        TileSettings(settings) { id -> onChange { it.copy(tileProfile = id) } }
        AutomationItem(onOpenAutomation)
        AccessSettings(settings.access, onOpenAccess)
        Heading(stringResource(R.string.theme))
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
        SwitchItem(
            stringResource(R.string.dynamic_color),
            stringResource(R.string.dynamic_color_text),
            settings.dynamicColor,
            "dynamicColor"
        ) { on ->
            onChange { it.copy(dynamicColor = on) }
        }
        BackupItem(onOpenBackup)
    }
}

@Composable
private fun ScreenOffSettings(settings: Settings, onChange: ((Settings) -> Settings) -> Unit, onOpenHistory: () -> Unit) {
    Column {
        Heading(stringResource(R.string.screen_off))
        if (Ability.DOZE in settings.access.abilities) {
            val text = withProfiles(stringResource(R.string.enter_doze_text), settings.profilesThat { it.doze })
            SwitchItem(stringResource(R.string.enter_doze), text, settings.doze, "doze") { on ->
                onChange { it.copy(doze = on) }
            }
        } else {
            DozeUnavailable()
        }
        ListItem(
            supportingContent = { Text(stringResource(R.string.history_text)) },
            modifier = Modifier.clickable(role = Role.Button, onClick = onOpenHistory).testTag("openHistory")
        ) {
            Text(stringResource(R.string.history))
        }
        // Without Doze or a profile that freezes with the screen, there is nothing to delay.
        if (settings.watchesScreen) Delays(settings.screenOffDelay) { delay -> onChange { it.copy(screenOffDelay = delay) } }
    }
}

/** Which profile the tile switches. Without one, the tile only opens the app. */
@Composable
private fun TileSettings(settings: Settings, onChoose: (String?) -> Unit) {
    val chosen = settings.profiles.firstOrNull { it.id == settings.tileProfile }
    Column {
        Heading(stringResource(R.string.tile))
        Text(
            text = stringResource(R.string.tile_text),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        Column(Modifier.selectableGroup()) {
            (listOf(null) + settings.profiles).forEach { profile ->
                ListItem(
                    leadingContent = { RadioButton(selected = profile == chosen, onClick = null) },
                    modifier = Modifier
                        .selectable(profile == chosen, role = Role.RadioButton) { onChoose(profile?.id) }
                        .testTag(if (profile == null) "tileNone" else "tile_${profile.name}")
                ) {
                    Text(profile?.name ?: stringResource(R.string.tile_none))
                }
            }
        }
    }
}

@Composable
private fun Delays(chosen: Int, onChoose: (Int) -> Unit) {
    Heading(stringResource(R.string.screen_off_delay))
    Column(Modifier.selectableGroup()) {
        DELAYS.forEach { (seconds, text) ->
            ListItem(
                leadingContent = { RadioButton(selected = seconds == chosen, onClick = null) },
                modifier = Modifier.selectable(seconds == chosen, role = Role.RadioButton) { onChoose(seconds) }.testTag("delay_$seconds")
            ) {
                Text(stringResource(text))
            }
        }
        // One that came from EnforceDoze.
        if (DELAYS.none { (seconds) -> seconds == chosen }) {
            ListItem(
                leadingContent = { RadioButton(selected = true, onClick = null) },
                modifier = Modifier.selectable(true, role = Role.RadioButton) {}.testTag("delay_$chosen")
            ) {
                Text(delayText(chosen))
            }
        }
    }
}

/** In seconds. */
private val DELAYS = listOf(0 to R.string.delay_none, 30 to R.string.delay_30s, 60 to R.string.delay_1min, 300 to R.string.delay_5min)

@Preview
@Composable
private fun SettingsPreview() = FrostnapTheme {
    SettingsScreen(Settings(doze = true, updateReminder = true), Store.entries, {}, {}, {}, {}, {}, {}, {})
}
