package io.github.apollodaniel.frostnap.ui.profiles

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.backup.MAX_TEXT
import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.AppState
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.freeze.matching
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.profiles.ProfileColor
import io.github.apollodaniel.frostnap.core.screen.Switch
import io.github.apollodaniel.frostnap.ui.apps.AppFilters
import io.github.apollodaniel.frostnap.ui.apps.AppIcon
import io.github.apollodaniel.frostnap.ui.apps.Loading
import io.github.apollodaniel.frostnap.ui.apps.NoAppFound
import io.github.apollodaniel.frostnap.ui.common.Heading
import io.github.apollodaniel.frostnap.ui.common.ListPage
import io.github.apollodaniel.frostnap.ui.common.SwitchItem
import io.github.apollodaniel.frostnap.ui.settings.SwitchChoices
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme
import java.util.UUID

@StringRes
private fun nameOf(color: ProfileColor): Int = when (color) {
    ProfileColor.BLUE -> R.string.color_blue
    ProfileColor.GREEN -> R.string.color_green
    ProfileColor.ORANGE -> R.string.color_orange
    ProfileColor.PINK -> R.string.color_pink
    ProfileColor.PURPLE -> R.string.color_purple
    ProfileColor.GRAY -> R.string.color_gray
}

/** Android can keep a list when it closes the app, but not a set. */
val namesSaver = listSaver<Set<String>, String>(save = { it.toList() }, restore = { it.toSet() })

/** Creates a profile, or changes [profile]. Nothing happens to the apps until it is saved. */
@Composable
fun ProfileEditor(
    profile: Profile?,
    apps: List<AppItem>?,
    canHide: Boolean,
    canDisable: Boolean,
    onSave: (Profile) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** The access in use can also force Doze and turn off the radios. */
    changesSystem: Boolean = true,
    /** What a new profile begins with. It gets the identifier that is given. */
    start: (String) -> Profile = { Profile(it, name = "") }
) {
    val id = rememberSaveable { profile?.id ?: UUID.randomUUID().toString() }
    val original = remember(profile) { profile ?: start(id) }
    var name by rememberSaveable { mutableStateOf(original.name) }
    var color by rememberSaveable { mutableStateOf(original.color) }
    var mode by rememberSaveable { mutableStateOf(original.mode) }
    var chosen by rememberSaveable(stateSaver = namesSaver) { mutableStateOf(original.apps) }
    var onScreenOff by rememberSaveable { mutableStateOf(original.onScreenOff) }
    var untilScreenOn by rememberSaveable { mutableStateOf(original.untilScreenOn) }
    var doze by rememberSaveable { mutableStateOf(original.doze) }
    var turnOff by rememberSaveable(stateSaver = namesSaver) { mutableStateOf(original.turnOff) }
    var onConnected by rememberSaveable { mutableStateOf(original.onChargerConnected) }
    var onDisconnected by rememberSaveable { mutableStateOf(original.onChargerDisconnected) }
    var belowBattery by rememberSaveable { mutableStateOf(original.belowBattery) }
    var query by rememberSaveable { mutableStateOf("") }
    var withSystem by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }

    val draft = original.copy(
        name = name.trim(),
        color = color,
        mode = mode,
        apps = chosen,
        onScreenOff = onScreenOff,
        untilScreenOn = untilScreenOn,
        doze = doze,
        turnOff = turnOff,
        onChargerConnected = onConnected,
        onChargerDisconnected = onDisconnected,
        belowBattery = belowBattery
    )
    val back = { if (draft == original) onBack() else leaving = true }
    // The chosen ones are always there, so they can be taken out.
    val shown = remember(apps, query, withSystem, chosen) {
        apps?.matching(query, withSystem, always = chosen)?.filter { it.state !is AppState.Protected || it.name in chosen }
    }

    BackHandler(onBack = back)
    ListPage(
        title = stringResource(if (profile == null) R.string.new_profile else R.string.edit_profile),
        snackbar = null,
        modifier = modifier,
        onBack = back,
        bottomBar = { SaveBar(enabled = draft.name.isNotEmpty()) { onSave(draft) } }
    ) {
        item(key = "name") {
            TextField(
                value = name,
                // The longest that a backup takes back.
                onValueChange = { name = it.take(MAX_TEXT) },
                label = { Text(stringResource(R.string.profile_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("profileName")
            )
        }
        item(key = "color") { Colors(color) { color = it } }
        item(key = "mode") { Modes(mode, canHide, canDisable) { mode = it } }
        item(key = "screen") {
            WithScreen(onScreenOff, untilScreenOn, onScreenOff = { onScreenOff = it }, onUntilScreenOn = { untilScreenOn = it })
        }
        if (onScreenOff && changesSystem) {
            item(key = "saver") {
                Saver(doze, turnOff) { newDoze, newTurnOff ->
                    // Who saves the battery with the screen off wants the phone as it was with it on.
                    if ((newDoze && !doze) || newTurnOff.size > turnOff.size) untilScreenOn = true
                    doze = newDoze
                    turnOff = newTurnOff
                }
            }
        }
        item(key = "power") {
            WithPower(onConnected, onDisconnected, belowBattery, { onConnected = it }, { onDisconnected = it }, { belowBattery = it })
        }
        item(key = "chosen") { Heading(pluralStringResource(R.plurals.chosen_apps, chosen.size, chosen.size)) }
        item(key = "filters") { AppFilters(query, { query = it }, withSystem, { withSystem = it }) }
        when {
            shown == null -> item(key = "loading") { Loading() }

            shown.isEmpty() -> item(key = "empty") { NoAppFound() }

            else -> items(shown, key = { it.name }) { app ->
                Choice(app, app.name in chosen) { on -> chosen = if (on) chosen + app.name else chosen - app.name }
            }
        }
    }
    if (leaving) {
        Question(
            title = stringResource(R.string.discard_title),
            answer = stringResource(R.string.discard),
            onAnswer = onBack,
            onCancel = { leaving = false },
            modifier = modifier
        )
    }
}

/** It stays under the keyboard, which leaves more room for the list. */
@Composable
fun SaveBar(enabled: Boolean, onSave: () -> Unit) {
    Surface(tonalElevation = 3.dp) {
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), Alignment.Center) {
            Button(onClick = onSave, enabled = enabled, modifier = Modifier.widthIn(max = 568.dp).fillMaxWidth().testTag("saveProfile")) {
                Text(stringResource(R.string.save))
            }
        }
    }
}

@Composable
private fun Colors(chosen: ProfileColor, onChoose: (ProfileColor) -> Unit) {
    Column {
        Heading(stringResource(R.string.profile_color))
        FlowRow(Modifier.padding(horizontal = 12.dp).selectableGroup()) {
            ProfileColor.entries.forEach { color ->
                val description = stringResource(nameOf(color))
                val selected = color == chosen
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .selectable(selected, role = Role.RadioButton) { onChoose(color) }
                        .semantics { contentDescription = description }
                        .testTag("color_${color.name.lowercase()}")
                ) {
                    val edge = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent
                    Surface(
                        color = color.tone,
                        contentColor = Color.White,
                        shape = CircleShape,
                        modifier = Modifier.size(40.dp).border(2.dp, edge, CircleShape).padding(4.dp)
                    ) {
                        if (selected) Icon(painterResource(R.drawable.ic_check_circle), null, Modifier.padding(4.dp))
                    }
                }
            }
        }
    }
}

/** The name, and what it does. */
private fun textsOf(mode: FreezeMode): Pair<Int, Int> = when (mode) {
    FreezeMode.SUSPEND -> R.string.suspend to R.string.suspend_text
    FreezeMode.DISABLE -> R.string.disable to R.string.disable_text
    FreezeMode.HIDE -> R.string.hide to R.string.hide_text
}

@Composable
private fun Modes(chosen: FreezeMode, canHide: Boolean, canDisable: Boolean, onChoose: (FreezeMode) -> Unit) {
    Column(Modifier.selectableGroup(), Arrangement.Top) {
        Heading(stringResource(R.string.profile_mode))
        // A profile that came from another access still shows what it has.
        val offered = FreezeMode.entries.filter {
            when (it) {
                chosen, FreezeMode.SUSPEND -> true
                FreezeMode.DISABLE -> canDisable
                FreezeMode.HIDE -> canHide
            }
        }
        offered.forEach { mode ->
            val (name, text) = textsOf(mode)
            ListItem(
                leadingContent = { RadioButton(selected = mode == chosen, onClick = null) },
                supportingContent = { Text(stringResource(text)) },
                modifier = Modifier
                    .selectable(mode == chosen, role = Role.RadioButton) { onChoose(mode) }
                    .testTag("mode_${mode.name.lowercase()}")
            ) {
                Text(stringResource(name))
            }
        }
    }
}

@Composable
private fun WithScreen(off: Boolean, untilOn: Boolean, onScreenOff: (Boolean) -> Unit, onUntilScreenOn: (Boolean) -> Unit) {
    Column {
        Heading(stringResource(R.string.screen_off))
        SwitchItem(
            stringResource(R.string.freeze_on_screen_off),
            stringResource(R.string.freeze_on_screen_off_text),
            off,
            "onScreenOff",
            onScreenOff
        )
        if (off) {
            SwitchItem(
                stringResource(R.string.until_screen_on),
                stringResource(R.string.until_screen_on_text),
                untilOn,
                "untilScreenOn",
                onUntilScreenOn
            )
        }
    }
}

/** What the profile does to the phone, besides its apps. All of it ends when the screen turns on. */
@Composable
private fun Saver(doze: Boolean, turnOff: Set<String>, onChange: (doze: Boolean, turnOff: Set<String>) -> Unit) {
    val sensors = Switch.SENSORS.id
    Column {
        Heading(stringResource(R.string.saver))
        Text(
            text = stringResource(R.string.saver_text),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        SwitchItem(stringResource(R.string.enter_doze), stringResource(R.string.enter_doze_text), doze, "profileDoze") { on ->
            // The strongest one, and the next switch makes it lighter.
            onChange(on, if (on) turnOff + sensors else turnOff - sensors)
        }
        SwitchItem(
            stringResource(R.string.aggressive_doze),
            stringResource(R.string.aggressive_doze_text),
            sensors in turnOff,
            "aggressiveDoze"
        ) { on ->
            if (on) onChange(true, turnOff + sensors) else onChange(doze, turnOff - sensors)
        }
        SwitchChoices(turnOff, "profileTurnOff", leftOut = setOf(Switch.SENSORS)) { switch, on ->
            onChange(doze, if (on) turnOff + switch.id else turnOff - switch.id)
        }
    }
}

@Composable
private fun WithPower(
    connected: Boolean,
    disconnected: Boolean,
    below: Int?,
    onConnected: (Boolean) -> Unit,
    onDisconnected: (Boolean) -> Unit,
    onBelow: (Int?) -> Unit
) {
    Column {
        Heading(stringResource(R.string.power))
        SwitchItem(
            stringResource(R.string.on_charger_connected),
            stringResource(R.string.freeze_on_screen_off_text),
            connected,
            "onChargerConnected",
            onConnected
        )
        SwitchItem(
            stringResource(R.string.on_charger_disconnected),
            stringResource(R.string.freeze_on_screen_off_text),
            disconnected,
            "onChargerDisconnected",
            onDisconnected
        )
        SwitchItem(
            stringResource(R.string.below_battery),
            stringResource(R.string.below_battery_text),
            below != null,
            "belowBattery"
        ) { on -> onBelow(if (on) DEFAULT_LIMIT else null) }
        if (below != null) {
            FlowRow(Modifier.padding(horizontal = 16.dp).selectableGroup(), Arrangement.spacedBy(8.dp)) {
                LIMITS.forEach { limit ->
                    FilterChip(
                        selected = limit == below,
                        onClick = { onBelow(limit) },
                        label = { Text(stringResource(R.string.percentage, limit)) },
                        modifier = Modifier.testTag("battery_$limit")
                    )
                }
            }
        }
    }
}

/** Percentages of the battery. */
private val LIMITS = listOf(10, 15, 20, 30, 50)
private const val DEFAULT_LIMIT = 20

@Composable
fun Choice(app: AppItem, chosen: Boolean, text: String? = null, onChange: (Boolean) -> Unit) {
    ListItem(
        supportingContent = text?.let { { Text(it, Modifier.testTag("use_${app.name}")) } },
        leadingContent = { AppIcon(app.name, frozen = false, size = 40.dp) },
        trailingContent = { Checkbox(checked = chosen, onCheckedChange = null) },
        modifier = Modifier.toggleable(chosen, role = Role.Checkbox, onValueChange = onChange).testTag("choose_${app.name}")
    ) {
        Text(app.label)
    }
}

@Preview
@Composable
private fun EditorPreview() = FrostnapTheme {
    val app = AppItem("com.example.game", "Game", system = false, state = AppState.Free)
    ProfileEditor(Profile("1", "Games", apps = setOf(app.name)), listOf(app), canHide = true, canDisable = true, {}, {})
}
