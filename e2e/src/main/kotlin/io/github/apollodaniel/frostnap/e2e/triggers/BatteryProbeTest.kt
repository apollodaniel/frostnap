package io.github.apollodaniel.frostnap.e2e.triggers

import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Notices
import io.github.apollodaniel.frostnap.e2e.support.Output
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Which notices of charger and battery a running app gets, and how many for each change. */
class BatteryProbeTest : E2eTest() {
    @Before
    @After
    fun reset() = Doze.reset()

    @Test
    fun screenOn() = changes("screen on")

    @Test
    fun inDoze() {
        Doze.screenOff()
        Doze.force()
        changes("in Doze")
        assertEquals("Doze ended", Doze.IDLE, Doze.deep())
    }

    private fun changes(name: String) {
        Notices(
            Intent.ACTION_BATTERY_CHANGED,
            Intent.ACTION_POWER_CONNECTED,
            Intent.ACTION_POWER_DISCONNECTED,
            Intent.ACTION_BATTERY_LOW,
            Intent.ACTION_BATTERY_OKAY
        ) { intent ->
            if (intent.action != Intent.ACTION_BATTERY_CHANGED) return@Notices ""
            "level=${intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)} plugged=${intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)}"
        }.use { notices ->
            fun after(command: String): List<String> {
                Device.run("dumpsys battery $command")
                SystemClock.sleep(2_000)
                return notices.take().also { note("$name, $command: $it") }
            }
            SystemClock.sleep(1_000)
            note("$name, at the start: ${notices.take()}")
            assertEquals(1, after("unplug").count { it == "ACTION_POWER_DISCONNECTED" })
            after("unplug")
            assertTrue("No notice of the level", after("set level 50").any { "level=50" in it })
            after("set level 50")
            after("set level 49")
            after("set level 10")
            after("set level 9")
            after("set level 90")
            assertEquals(1, after("set ac 1").count { it == "ACTION_POWER_CONNECTED" })
            after("reset")
        }
    }

    private fun note(text: String) = Output.note("battery.txt", "[${Build.VERSION.SDK_INT}] $text")
}
