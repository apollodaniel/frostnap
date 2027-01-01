package io.github.apollodaniel.frostnap.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.screen.ScreenOffRun
import io.github.apollodaniel.frostnap.core.screen.Switch
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.screen.Switches
import io.github.apollodaniel.frostnap.ui.common.Heading
import io.github.apollodaniel.frostnap.ui.common.SwitchItem

/** Only what this phone has. */
@Composable
internal fun SwitchSettings(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    Column {
        Heading(stringResource(R.string.turn_off))
        SwitchChoices(settings.turnOff, "turnOff", also = { switch -> settings.profilesThat { switch.id in it.turnOff } }) { switch, on ->
            onChange { it.copy(turnOff = if (on) it.turnOff + switch.id else it.turnOff - switch.id) }
        }
    }
}

/** One for each that this phone has, but the ones in [leftOut]. [also] names the profiles that turn it off too. */
@Composable
internal fun SwitchChoices(
    chosen: Set<String>,
    tag: String,
    leftOut: Set<Switch> = emptySet(),
    also: (Switch) -> List<String> = { emptyList() },
    onChange: (Switch, Boolean) -> Unit
) {
    val context = LocalContext.current
    val available = remember { Switches.available(context) }
    for (switch in available - leftOut) {
        val title = if (switch == Switch.BATTERY_SAVER) R.string.turn_on_battery_saver else nameOf(switch)
        val text = withProfiles(stringResource(effectOf(switch)), also(switch))
        SwitchItem(stringResource(title), text, switch.id in chosen, "${tag}_${switch.id}") { on -> onChange(switch, on) }
    }
}

/** The names of the profiles that add something when the screen turns off. */
internal fun Settings.profilesThat(add: (Profile) -> Boolean): List<String> = profiles.filter { it.onScreenOff && add(it) }.map { it.name }

/** Something that is off for all can still happen because of a profile. */
@Composable
internal fun withProfiles(text: String, names: List<String>): String =
    if (names.isEmpty()) text else text + "\n" + stringResource(R.string.also_by_profile, names.joinToString())

/** What the history says about them. */
@Composable
internal fun SwitchLines(run: ScreenOffRun, line: @Composable (text: String, tag: String) -> Unit) {
    val done = Switch.of(run.turnedOff)
    val off = done.filter { it != Switch.BATTERY_SAVER }
    if (off.isNotEmpty()) line(stringResource(R.string.history_turned_off, namesOf(off)), "runTurnedOff")
    if (Switch.BATTERY_SAVER in done) line(stringResource(R.string.history_battery_saver), "runBatterySaver")
    val refused = Switch.of(run.notTurnedOff)
    if (refused.isNotEmpty()) line(stringResource(R.string.history_not_turned_off, namesOf(refused)), "runNotTurnedOff")
}

@Composable
internal fun namesOf(switches: List<Switch>): String = switches.map { stringResource(nameOf(it)) }.joinToString()

@StringRes
private fun nameOf(switch: Switch): Int = when (switch) {
    Switch.WIFI -> R.string.turn_off_wifi
    Switch.MOBILE_DATA -> R.string.turn_off_mobile_data
    Switch.BLUETOOTH -> R.string.turn_off_bluetooth
    Switch.LOCATION -> R.string.turn_off_location
    Switch.SENSORS -> R.string.turn_off_sensors
    Switch.BATTERY_SAVER -> R.string.battery_saver
}

@StringRes
private fun effectOf(switch: Switch): Int = when (switch) {
    Switch.WIFI -> R.string.turn_off_wifi_text
    Switch.MOBILE_DATA -> R.string.turn_off_mobile_data_text
    Switch.BLUETOOTH -> R.string.turn_off_bluetooth_text
    Switch.LOCATION -> R.string.turn_off_location_text
    Switch.SENSORS -> R.string.turn_off_sensors_text
    Switch.BATTERY_SAVER -> R.string.turn_on_battery_saver_text
}
