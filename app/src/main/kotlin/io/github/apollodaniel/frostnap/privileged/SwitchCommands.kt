package io.github.apollodaniel.frostnap.privileged

import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import io.github.apollodaniel.frostnap.core.screen.Switch

/**
 * Turns off what can be turned off with the screen. The commands are the ones Android gives to the ADB user, and nothing
 * from outside goes into them. Only the sensors have no command.
 */
class SwitchCommands(private val system: SystemCalls) {
    fun state(id: String): Int = Switch.of(listOf(id)).firstOrNull()?.let(::isOn).let { if (it == null) UNKNOWN else code(it) }

    /** Some of them take a moment to change, so this waits for the one that was asked for. */
    fun set(id: String, on: Boolean, limitMs: Int): Int {
        val switch = Switch.of(listOf(id)).firstOrNull() ?: return UNKNOWN
        change(switch, on)
        val end = SystemClock.uptimeMillis() + limitMs.coerceAtMost(MOST_MS)
        while (true) {
            val now = isOn(switch) ?: return UNKNOWN
            if (now == on || SystemClock.uptimeMillis() >= end) return code(now)
            SystemClock.sleep(STEP_MS)
        }
    }

    /** Null when the phone does not have it, or does not say. */
    private fun isOn(switch: Switch): Boolean? = when (switch) {
        Switch.WIFI -> reportOf("cmd", "wifi", "status").let {
            when {
                "Wifi is enabled" in it -> true
                "Wifi is disabled" in it -> false
                else -> null
            }
        }

        Switch.MOBILE_DATA -> if (system.packages.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) isDataOn() else null

        Switch.BLUETOOTH -> if (system.packages.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)) setting("bluetooth_on") else null

        Switch.LOCATION -> reportOf("cmd", "location", "is-location-enabled").toBooleanStrictOrNull()

        Switch.SENSORS -> sensors.let { !(it.javaClass.getMethod("isSensorPrivacyEnabled").invoke(it) as Boolean) }

        // With the charger, Android turns it off and remembers to turn it on again. That counts as on.
        Switch.BATTERY_SAVER -> setting("low_power") || setting("low_power_sticky")
    }

    private fun change(switch: Switch, on: Boolean) {
        val enable = if (on) "enable" else "disable"
        when (switch) {
            Switch.WIFI -> reportOf("cmd", "wifi", "set-wifi-enabled", "${enable}d")

            Switch.MOBILE_DATA -> reportOf("cmd", "phone", "data", enable)

            Switch.BLUETOOTH -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                reportOf("cmd", "bluetooth_manager", enable)
            } else {
                reportOf("svc", "bluetooth", enable)
            }

            Switch.LOCATION -> reportOf("cmd", "location", "set-location-enabled", "$on")

            Switch.SENSORS -> sensors.let {
                it.javaClass.getMethod("setSensorPrivacy", Boolean::class.javaPrimitiveType).invoke(it, !on)
            }

            Switch.BATTERY_SAVER -> {
                reportOf("cmd", "power", "set-mode", if (on) "1" else "0")
                // While the phone charges, the command does not change what Android remembers.
                if (!on && setting("low_power_sticky")) reportOf("settings", "put", "global", "low_power_sticky", "0")
            }
        }
    }

    /**
     * The setting has another name for each SIM card, and the phone service knows which one is in use. It is called directly,
     * because TelephonyManager needs something that Android only prepares in the process of an app.
     */
    private fun isDataOn(): Boolean {
        val int = Int::class.javaPrimitiveType
        val cards = system.service("isub", "com.android.internal.telephony.ISub")
        val card = cards.javaClass.getMethod("getDefaultDataSubId").invoke(cards)
        val phone = system.service("phone", "com.android.internal.telephony.ITelephony")
        return phone.javaClass.getMethod("isDataEnabledForReason", int, int).invoke(phone, card, CHOSEN_BY_USER) as Boolean
    }

    private val sensors get() = system.service("sensor_privacy", "android.hardware.ISensorPrivacyManager")

    private fun setting(name: String): Boolean = reportOf("settings", "get", "global", name) == "1"

    private fun code(on: Boolean) = if (on) 1 else 0

    private companion object {
        const val UNKNOWN = -1

        /** `TelephonyManager.DATA_ENABLED_REASON_USER`. */
        const val CHOSEN_BY_USER = 0
        const val MOST_MS = 5_000
        const val STEP_MS = 50L
    }
}
