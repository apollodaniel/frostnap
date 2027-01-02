package io.github.apollodaniel.frostnap.ui.backup

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.automation.Callers
import io.github.apollodaniel.frostnap.core.backup.BackupSource
import io.github.apollodaniel.frostnap.core.backup.ChangedOption
import io.github.apollodaniel.frostnap.core.backup.ImportPlan
import io.github.apollodaniel.frostnap.core.backup.Missing
import io.github.apollodaniel.frostnap.core.backup.PlannedProfile
import io.github.apollodaniel.frostnap.core.backup.ProfileFate
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.screen.Switch
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.core.settings.ThemeMode
import io.github.apollodaniel.frostnap.ui.common.Heading
import io.github.apollodaniel.frostnap.ui.common.ListPage
import io.github.apollodaniel.frostnap.ui.settings.namesOf
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the file brings, before anything changes. */
@Composable
internal fun ImportScreen(plan: ImportPlan, onImport: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    ListPage(
        title = stringResource(R.string.import_plan),
        snackbar = null,
        modifier = modifier,
        onBack = onBack,
        bottomBar = { ImportBar(enabled = !plan.changesNothing, onImport) }
    ) {
        if (plan.changesNothing) item { Text(stringResource(R.string.import_nothing), Modifier.padding(16.dp).testTag("importNothing")) }
        part(R.string.import_profiles, plan.profiles) { Planned(it) }
        part(R.string.import_options, plan.options.toList()) { option ->
            ListItem(supportingContent = {
                valueOf(option, plan.settings)?.let { Text(it) }
            }, modifier = Modifier.testTag("option_$option")) {
                Text(stringResource(nameOf(option)))
            }
        }
        part(R.string.import_missing, plan.missing.toList()) { missing ->
            ListItem(modifier = Modifier.testTag("missing_$missing")) { Text(stringResource(textOf(missing))) }
        }
        if (plan.unknown.isNotEmpty()) {
            // The names come from the file, so they can be of any length.
            val names = plan.unknown.take(MANY).joinToString { it.take(MANY) }
            item { Text(stringResource(R.string.import_unknown_options, names), Modifier.padding(16.dp).testTag("unknownOptions")) }
        }
        if (plan.notInstalled.isNotEmpty()) {
            item { Heading(stringResource(R.string.import_not_installed)) }
            item {
                Text(
                    stringResource(R.string.import_not_installed_text, plan.notInstalled.sorted().joinToString()),
                    Modifier.padding(16.dp).testTag("notInstalled")
                )
            }
        }
    }
}

private const val MANY = 40

/** Nothing of it is there when it is empty. */
private fun <T> LazyListScope.part(@StringRes title: Int, content: List<T>, line: @Composable (T) -> Unit) {
    if (content.isEmpty()) return
    item { Heading(stringResource(title)) }
    items(content) { line(it) }
}

@Composable
private fun Planned(planned: PlannedProfile) {
    val profile = planned.profile
    val apps = pluralStringResource(R.plurals.profile_apps, profile.apps.size, profile.apps.size)
    val context = LocalContext.current
    val names by produceState(profile.apps.sorted(), profile) {
        value = withContext(Dispatchers.IO) { profile.apps.map(Callers(context)::labelOf).sortedBy { it.lowercase() } }
    }
    ListItem(
        overlineContent = { Text(apps) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(textOf(planned)))
                // A file can come from anyone, so what it would do by itself is said before it comes in.
                Text(
                    (listOf(stringResource(nameOf(profile.mode))) + triggersOf(profile)).joinToString("\n"),
                    Modifier.testTag("does_${profile.name}")
                )
                if (names.isNotEmpty()) Text(names.joinToString())
            }
        },
        modifier = Modifier.testTag("planned_${profile.name}")
    ) {
        Text(profile.name)
    }
}

/** When it freezes by itself, in the words of the screen where it is chosen. */
@Composable
private fun triggersOf(profile: Profile): List<String> = listOfNotNull(
    stringResource(R.string.import_on_screen_off).takeIf { profile.onScreenOff },
    stringResource(R.string.import_until_screen_on).takeIf { profile.onScreenOff && profile.untilScreenOn },
    stringResource(R.string.enter_doze).takeIf { profile.onScreenOff && profile.doze },
    Switch.of(profile.turnOff).takeIf { profile.onScreenOff && it.isNotEmpty() }
        ?.let { stringResource(R.string.profile_turns_off, namesOf(it)) },
    stringResource(R.string.on_charger_connected).takeIf { profile.onChargerConnected },
    stringResource(R.string.on_charger_disconnected).takeIf { profile.onChargerDisconnected },
    profile.belowBattery?.let { stringResource(R.string.import_below_battery, it) }
)

@StringRes
private fun nameOf(mode: FreezeMode): Int = when (mode) {
    FreezeMode.SUSPEND -> R.string.suspend
    FreezeMode.DISABLE -> R.string.disable
    FreezeMode.HIDE -> R.string.hide
}

@StringRes
private fun textOf(planned: PlannedProfile): Int = when (planned.fate) {
    ProfileFate.NEW -> R.string.import_profile_new
    ProfileFate.REPLACES -> R.string.import_profile_replaces
    ProfileFate.SAME -> R.string.import_profile_same
    ProfileFate.KEPT -> R.string.import_profile_kept
}

@StringRes
private fun nameOf(option: ChangedOption): Int = when (option) {
    ChangedOption.DOZE -> R.string.enter_doze
    ChangedOption.DELAY -> R.string.screen_off_delay
    ChangedOption.REMINDER -> R.string.reminder
    ChangedOption.REMINDER_TIME -> R.string.reminder_time
    ChangedOption.THEME -> R.string.theme
    ChangedOption.COLORS -> R.string.dynamic_color
    ChangedOption.MUSIC -> R.string.wait_music
    ChangedOption.SHARING -> R.string.wait_sharing
    ChangedOption.CHARGER -> R.string.wait_charger
    ChangedOption.OPEN_APP -> R.string.keep_open_app
    ChangedOption.TILE -> R.string.import_tile
    ChangedOption.TURN_OFF -> R.string.turn_off
    ChangedOption.SILENT -> R.string.silent
    ChangedOption.OTHER -> R.string.import_other_options
}

@Composable
private fun valueOf(option: ChangedOption, settings: Settings): String? = when (option) {
    ChangedOption.DOZE -> onOrOff(settings.doze)

    ChangedOption.DELAY -> delayText(settings.screenOffDelay)

    ChangedOption.REMINDER -> onOrOff(settings.updateReminder)

    ChangedOption.REMINDER_TIME -> timeText(settings.updateTime)

    ChangedOption.THEME -> stringResource(
        when (settings.theme) {
            ThemeMode.SYSTEM -> R.string.theme_system
            ThemeMode.LIGHT -> R.string.theme_light
            ThemeMode.DARK -> R.string.theme_dark
        }
    )

    ChangedOption.COLORS -> onOrOff(settings.dynamicColor)

    ChangedOption.MUSIC -> onOrOff(settings.waitForMusic)

    ChangedOption.SHARING -> onOrOff(settings.waitForSharing)

    ChangedOption.CHARGER -> onOrOff(settings.waitForCharger)

    ChangedOption.OPEN_APP -> onOrOff(settings.keepOpenApp)

    ChangedOption.TILE -> settings.profiles.firstOrNull { it.id == settings.tileProfile }?.name

    ChangedOption.TURN_OFF -> Switch.of(settings.turnOff).takeIf { it.isNotEmpty() }?.let { namesOf(it) } ?: onOrOff(false)

    ChangedOption.SILENT -> settings.silentInDoze.size.let { pluralStringResource(R.plurals.profile_apps, it, it) }

    ChangedOption.OTHER -> null
}

@Composable
private fun onOrOff(on: Boolean) = stringResource(if (on) R.string.import_on else R.string.import_off)

@Composable
private fun timeText(minutes: Int): String {
    val time = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, minutes / 60)
        set(Calendar.MINUTE, minutes % 60)
    }
    return DateFormat.getTimeFormat(LocalContext.current).format(time.time)
}

/** As in "1 minute, 30 seconds". */
@Composable
internal fun delayText(seconds: Int): String {
    if (seconds == 0) return stringResource(R.string.delay_none)
    val parts = listOf(Measure(seconds / 60, MeasureUnit.MINUTE), Measure(seconds % 60, MeasureUnit.SECOND)).filter { it.number != 0 }
    return MeasureFormat.getInstance(LocalConfiguration.current.locales[0], MeasureFormat.FormatWidth.WIDE)
        .formatMeasures(*parts.toTypedArray())
}

@StringRes
private fun textOf(missing: Missing): Int = when (missing) {
    Missing.HAIL_TAGS -> R.string.missing_hail_tags
    Missing.HAIL_TAG_NAMES -> R.string.missing_hail_tag_names
    Missing.HAIL_OPTIONS -> R.string.missing_hail_options
    Missing.HAIL_PINNED -> R.string.missing_hail_pinned
    Missing.HAIL_WHITELIST -> R.string.missing_hail_whitelist
    Missing.AIRPLANE -> R.string.missing_airplane
    Missing.SENSOR_APP -> R.string.missing_sensor_app
    Missing.MOTION_SENSORS -> R.string.missing_motion_sensors
    Missing.BIOMETRICS -> R.string.missing_biometrics
    Missing.PERIODS -> R.string.missing_periods
    Missing.WHILE_CHARGING -> R.string.missing_while_charging
    Missing.LOCK_TIMEOUT -> R.string.missing_lock_timeout
    Missing.WAIT_FOR_UNLOCK -> R.string.missing_wait_for_unlock
    Missing.QUICK_DOZE -> R.string.missing_quick_doze
    Missing.DOZE_TIMES -> R.string.missing_doze_times
}

@Composable
private fun ImportBar(enabled: Boolean, onImport: () -> Unit) {
    Surface(tonalElevation = 3.dp) {
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), Alignment.Center) {
            Button(onClick = onImport, enabled = enabled, modifier = Modifier.widthIn(max = 568.dp).fillMaxWidth().testTag("applyImport")) {
                Text(stringResource(R.string.import_apply))
            }
        }
    }
}

@Preview
@Composable
private fun ImportPreview() = FrostnapTheme {
    val profile = Profile("1", "EnforceDoze", apps = setOf("com.example.game"), onScreenOff = true)
    ImportScreen(
        ImportPlan(
            source = BackupSource.ENFORCEDOZE,
            settings = Settings(doze = true, screenOffDelay = 90),
            profiles = listOf(PlannedProfile(profile, ProfileFate.NEW)),
            options = setOf(ChangedOption.DOZE, ChangedOption.DELAY),
            missing = setOf(Missing.AIRPLANE, Missing.PERIODS),
            unknown = emptySet(),
            notInstalled = setOf("com.example.game")
        ),
        {},
        {}
    )
}
