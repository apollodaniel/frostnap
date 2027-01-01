package io.github.apollodaniel.frostnap.core.backup

import io.github.apollodaniel.frostnap.core.freeze.PackageNames
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.screen.Switch
import io.github.apollodaniel.frostnap.core.settings.Settings
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** The file that EnforceDoze saves: each option under its own name, with its type. */
internal object EnforceDozeFile {
    const val APP = "com.akylas.enforcedoze"
    private const val NAME = "EnforceDoze"
    private const val FORMAT = 1

    /** In seconds. */
    private val DELAYS = 0..1_800

    /** What an option becomes here. */
    private sealed interface Meaning

    /** The value is checked when the file is read, while nothing has changed. */
    private class Becomes(val missing: (Any) -> Missing?, val changeTo: (Any) -> (Settings) -> Settings) : Meaning

    private class Frozen(val profile: (Set<String>) -> Profile) : Meaning

    /** Nothing is lost with the value in [harmless]: the option is off, or Frostnap always works like that. */
    private class Lost(val what: Missing, val harmless: Any = false) : Meaning

    /** Only about EnforceDoze itself, such as its notifications and its log. */
    private data object Own : Meaning

    /**
     * Every option of EnforceDoze. When Frostnap gets one that it did not have, its line changes from [Lost] to [Becomes], as in
     * `"whitelistCurrentApp" to becomes<Boolean> { settings, on -> settings.copy(keepOpenApp = on) }`.
     */
    private fun meanings(newId: () -> String): Map<String, Meaning> = mapOf(
        // Frostnap keeps the phone awake while it waits, so it waits less than EnforceDoze can.
        "dozeEnterDelay" to becomes<Int>({ it in DELAYS }) { settings, seconds ->
            settings.copy(screenOffDelay = seconds.coerceAtMost(OwnFile.DELAYS.last))
        },
        "dozeAppBlockList" to Frozen { apps -> Profile(newId(), NAME, apps = apps, onScreenOff = true, untilScreenOn = true) },

        "turnOffWiFiInDoze" to becomes<Boolean> { settings, on -> settings.turning(Switch.WIFI, on) },
        "turnOffDataInDoze" to becomes<Boolean> { settings, on -> settings.turning(Switch.MOBILE_DATA, on) },
        "turnOnAirplaneInDoze" to Lost(Missing.AIRPLANE),
        "turnOffBluetoothInDoze" to becomes<Boolean> { settings, on -> settings.turning(Switch.BLUETOOTH, on) },
        "turnOffGPSInDoze" to becomes<Boolean> { settings, on -> settings.turning(Switch.LOCATION, on) },
        "turnOffAllSensorsInDoze" to becomes<Boolean> { settings, on -> settings.turning(Switch.SENSORS, on) },
        "sensorWhitelistPackage" to Lost(Missing.SENSOR_APP, harmless = ""),
        "disableMotionSensors" to Lost(Missing.MOTION_SENSORS),
        "turnOffBiometricsInDoze" to Lost(Missing.BIOMETRICS),
        "turnOnBatterySaverInDoze" to becomes<Boolean> { settings, on -> settings.turning(Switch.BATTERY_SAVER, on) },
        // Frostnap always leaves the networks on for a hotspot and for music.
        "ignoreIfHotspot" to Own,
        "whitelistMusicAppNetwork" to Own,
        "notificationBlockList" to becomes<Set<String>>({ it.all(PackageNames::isValid) }) { settings, apps ->
            settings.copy(silentInDoze = settings.silentInDoze + apps)
        },
        "customDozePeriods" to Lost(Missing.PERIODS, harmless = emptySet<String>()),
        "disableWhenCharging" to becomes<Boolean>(missing = { on -> Missing.WHILE_CHARGING.takeIf { !on } }) { settings, on ->
            settings.copy(waitForCharger = on)
        },
        "ignoreLockscreenTimeout" to Lost(Missing.LOCK_TIMEOUT, harmless = true),
        "waitForUnlock" to Lost(Missing.WAIT_FOR_UNLOCK),
        "useQuickDoze" to Lost(Missing.QUICK_DOZE),

        "whitelistCurrentApp" to becomes<Boolean> { settings, on -> settings.copy(keepOpenApp = on) },
        "executionMode" to Own,
        "showPersistentNotif" to Own,
        "showDisabledNotification" to Own,
        "showDozeWhitelistWarning" to Own,
        "autoRotateAndBrightnessFix" to Own,
        "disableStats" to Own,
        "disableLogcat" to Own,
        "isDozeDisabled" to Own
    ) + TIMES.mapValues { (_, normal) -> Lost(Missing.DOZE_TIMES, harmless = normal) }

    /** The Doze time settings, as texts, with what each one has until the person changes it. */
    private val TIMES = mapOf(
        "light_after_inactive_to" to "300000",
        "light_pre_idle_to" to "600000",
        "light_idle_to" to "300000",
        "light_idle_factor" to "2",
        "light_max_idle_to" to "900000",
        "light_idle_maintenance_min_budget" to "60000",
        "light_idle_maintenance_max_budget" to "300000",
        "min_light_maintenance_time" to "5000",
        "min_deep_maintenance_time" to "30000",
        "inactive_to" to "1800000",
        "sensing_to" to "240000",
        "locating_to" to "30000",
        "location_accuracy" to "20",
        "motion_inactive_to" to "600000",
        "idle_after_inactive_to" to "1800000",
        "idle_pending_to" to "300000",
        "max_idle_pending_to" to "600000",
        "idle_pending_factor" to "2",
        "idle_to" to "3600000",
        "max_idle_to" to "21600000",
        "idle_factor" to "2",
        "min_time_to_alarm" to "3600000",
        "max_temp_app_whitelist_duration" to "300000",
        "mms_temp_app_whitelist_duration" to "60000",
        "sms_temp_app_whitelist_duration" to "20000",
        "notification_whitelist_duration" to "20000"
    )

    private fun Settings.turning(switch: Switch, off: Boolean) = copy(turnOff = if (off) turnOff + switch.id else turnOff - switch.id)

    private inline fun <reified T : Any> becomes(
        crossinline valid: (T) -> Boolean = { true },
        /** What Frostnap does not do with this value. */
        crossinline missing: (T) -> Missing? = { null },
        crossinline change: (Settings, T) -> Settings
    ) = Becomes({ value -> (value as? T)?.let { missing(it) } }) { value ->
        val checked = (value as? T)?.takeIf { valid(it) } ?: damaged()
        val apply: (Settings) -> Settings = { change(it, checked) }
        apply
    }

    fun read(root: JsonObject, newId: () -> String): Backup {
        val format = (root["version"] as? JsonPrimitive)?.intOrNull ?: damaged()
        if (format > FORMAT) throw BackupException(BackupProblem.NEWER)
        val options = (root["prefs"] as? JsonObject ?: damaged()).mapValues { (_, option) -> valueOf(option) }
        val meanings = meanings(newId)

        // The file does not say if EnforceDoze was on, but to enter Doze is all that it is for.
        var changes: (Settings) -> Settings = { it.copy(doze = true) }
        val profiles = mutableListOf<Profile>()
        val missing = mutableSetOf<Missing>()
        for ((key, value) in options) {
            when (val meaning = meanings[key]) {
                is Becomes -> {
                    val before = changes
                    val change = meaning.changeTo(value)
                    changes = { change(before(it)) }
                    meaning.missing(value)?.let(missing::add)
                }

                is Frozen -> {
                    val names = (value as? Set<*> ?: damaged()).map { JsonPrimitive(it as String).packageName() }.toSet()
                    if (names.isNotEmpty()) profiles += meaning.profile(names)
                }

                is Lost -> {
                    if (!sameType(value, meaning.harmless)) damaged()
                    if (value != meaning.harmless) missing += meaning.what
                }

                Own, null -> Unit
            }
        }
        return Backup(BackupSource.ENFORCEDOZE, profiles, missing, options.keys - meanings.keys, changes)
    }

    private fun sameType(one: Any, other: Any) = if (other is Set<*>) one is Set<*> else one::class == other::class

    private fun valueOf(option: JsonElement): Any {
        val value = (option as? JsonObject)?.get("value") ?: damaged()
        if (option.text("type") == "stringSet") return (value as? JsonArray ?: damaged()).map { it.text ?: damaged() }.toSet()
        if (value !is JsonPrimitive) damaged()
        if (option.text("type") == "string") return value.text ?: damaged()
        if (value.isString) damaged()
        return when (option.text("type")) {
            "boolean" -> value.booleanOrNull
            "int" -> value.intOrNull
            "long" -> value.longOrNull
            "float" -> value.floatOrNull
            else -> null
        } ?: damaged()
    }
}
