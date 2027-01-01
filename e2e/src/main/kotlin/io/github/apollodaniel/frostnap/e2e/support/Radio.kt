package io.github.apollodaniel.frostnap.e2e.support

import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry

/** What Frostnap can turn off with the screen, read and changed as the ADB user, without Frostnap. */
enum class Radio(val tag: String, private val feature: String? = null) {
    WIFI("wifi", PackageManager.FEATURE_WIFI) {
        override fun isOn() = "Wifi is enabled" in Device.run("cmd wifi status")

        override fun set(on: Boolean) = Device.run("cmd wifi set-wifi-enabled ${if (on) "enabled" else "disabled"}")
    },
    MOBILE_DATA("mobile_data", PackageManager.FEATURE_TELEPHONY) {
        override fun isOn() = Device.run("settings get global mobile_data").trim() == "1"

        override fun set(on: Boolean) = Device.run("cmd phone data ${if (on) "enable" else "disable"}")
    },
    BLUETOOTH("bluetooth", PackageManager.FEATURE_BLUETOOTH) {
        override fun isOn() = Device.run("settings get global bluetooth_on").trim() == "1"

        override fun set(on: Boolean): String {
            val what = if (on) "enable" else "disable"
            return Device.run(
                if (Build.VERSION.SDK_INT <
                    Build.VERSION_CODES.TIRAMISU
                ) {
                    "svc bluetooth $what"
                } else {
                    "cmd bluetooth_manager $what"
                }
            )
        }
    },
    LOCATION("location", PackageManager.FEATURE_LOCATION) {
        override fun isOn() = Device.run("cmd location is-location-enabled").trim() == "true"

        override fun set(on: Boolean) = Device.run("cmd location set-location-enabled $on")
    },
    SENSORS("sensors") {
        override fun isOn() = "on" in AsShell.sensors()

        override fun set(on: Boolean) = AsShell.sensors(on)
    },

    /** The other way around: the phone rests with it on. */
    BATTERY_SAVER("battery_saver") {
        override fun isOn() = listOf("low_power", "low_power_sticky").any { Device.run("settings get global $it").trim() == "1" }

        override fun set(on: Boolean): String {
            val answer = Device.run("cmd power set-mode ${if (on) 1 else 0}")
            // With the charger, Android keeps it for later, and the command does not change that.
            if (!on) Device.run("settings put global low_power_sticky 0")
            return answer
        }
    };

    abstract fun isOn(): Boolean

    abstract fun set(on: Boolean): String

    /** How it is while the phone rests. */
    val asleep: Boolean get() = this == BATTERY_SAVER

    fun isAsleep(): Boolean = isOn() == asleep

    fun isThere(): Boolean =
        feature == null || InstrumentationRegistry.getInstrumentation().context.packageManager.hasSystemFeature(feature)

    companion object {
        val there: List<Radio> by lazy { entries.filter { it.isThere() } }

        /** What the Bluetooth does, and not only what the setting asks of it. */
        fun isBluetoothWorking() =
            InstrumentationRegistry.getInstrumentation().context.getSystemService(BluetoothManager::class.java).adapter.isEnabled

        /** As a person has them during the day. */
        fun reset() = there.forEach { radio ->
            if (radio.isAsleep()) radio.set(!radio.asleep)
            Device.waitUntil("${radio.tag} to be as before") { !radio.isAsleep() }
        }
    }
}
