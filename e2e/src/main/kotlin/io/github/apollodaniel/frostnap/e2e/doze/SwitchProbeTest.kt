package io.github.apollodaniel.frostnap.e2e.doze

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Output
import io.github.apollodaniel.frostnap.e2e.support.Radio
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** What Android lets the ADB user turn off, without Frostnap in between. */
class SwitchProbeTest : E2eTest() {
    @Before
    fun prepare() {
        Device.run("dumpsys battery unplug")
        Radio.reset()
    }

    @After
    fun reset() {
        Radio.reset()
        Device.run("dumpsys battery reset")
    }

    @Test
    fun eachSwitch_turnsOffAndReturns() {
        val problems = mutableListOf<String>()
        for (radio in Radio.there) {
            for (on in listOf(radio.asleep, !radio.asleep)) {
                val start = SystemClock.uptimeMillis()
                var answer = radio.set(on).trim()
                var asked = start
                while (radio.isOn() != on && SystemClock.uptimeMillis() - start < LIMIT_MS) {
                    SystemClock.sleep(50)
                    // Android 12 forgets it when the Bluetooth is still turning off.
                    if (SystemClock.uptimeMillis() - asked > ASK_AGAIN_MS) {
                        answer += " again " + radio.set(on).trim()
                        asked = SystemClock.uptimeMillis()
                    }
                }
                val line = "${radio.tag} on=$on: ${radio.isOn()} after ${SystemClock.uptimeMillis() - start} ms $answer"
                Output.note("switches.txt", line)
                if (radio.isOn() != on) problems += line
            }
        }
        assertEquals(emptyList<String>(), problems)
    }

    /** Android turns it off with the charger and remembers to turn it on again, so that has to be taken back too. */
    @Test
    fun batterySaver_doesNotComeBackAfterTheCharger() {
        val saver = { Device.run("settings get global low_power").trim() == "1" }
        Radio.BATTERY_SAVER.set(true)
        Device.waitUntil("the battery saver") { saver() }
        Device.run("dumpsys battery set ac 1")
        Device.waitUntil("the charger to end it") { !saver() }
        assertTrue("Android did not remember it", Radio.BATTERY_SAVER.isOn())
        Radio.BATTERY_SAVER.set(false)
        Device.run("dumpsys battery unplug")
        SystemClock.sleep(2_000)
        assertFalse("It came back", saver())
    }

    private companion object {
        /** Android 12 can need this long when the Bluetooth is turned on right after it was turned off. */
        const val LIMIT_MS = 15_000L
        const val ASK_AGAIN_MS = 5_000L
    }
}
