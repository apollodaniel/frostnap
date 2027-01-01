package io.github.apollodaniel.frostnap.e2e.doze

import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Notices
import io.github.apollodaniel.frostnap.e2e.support.Output
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** How Android behaves when Doze is forced, without Frostnap in between. */
class DozeProbeTest : E2eTest() {
    private val power = InstrumentationRegistry.getInstrumentation().context.getSystemService(PowerManager::class.java)

    @Before
    @After
    fun reset() = Doze.reset()

    /** Also with the charger connected, and without touching the settings that other tools change. */
    @Test
    fun forced_rightAfterTheScreenTurnsOff() {
        val settings = constants()
        assertEquals("The charger", "true", Doze.read("charging"))
        repeat(5) { round ->
            Doze.screenOff()
            val start = SystemClock.elapsedRealtime()
            val answer = Doze.force()
            val answered = SystemClock.elapsedRealtime() - start
            Device.waitUntil("deep Doze") { Doze.deep() == Doze.IDLE }
            val asleep = SystemClock.elapsedRealtime() - start
            note("Round $round: \"$answer\" in $answered ms, read as IDLE after $asleep ms. ${Doze.summary()}")
            assertEquals(FORCED, answer)
            assertTrue("It took $asleep ms", asleep < 5_000)
            SystemClock.sleep(1_500)
            assertEquals("When the screen is off", Doze.IDLE, Doze.deep())
            Doze.reset()
        }
        assertEquals(settings, constants())
    }

    @Test
    fun screenOn_leavesItForced() {
        Doze.screenOff()
        Doze.force()
        Device.run("input keyevent KEYCODE_WAKEUP")
        Device.waitUntil("the screen to turn on") { Doze.read("screen") == "true" }
        SystemClock.sleep(3_000)
        note("Screen on while forced: ${Doze.summary()}")
        assertEquals(Doze.IDLE, Doze.deep())
        assertTrue("Not forced", Doze.isForced())
        val answer = Doze.unforce()
        note("unforce, screen on: $answer")
        assertTrue(answer, answer.lines().first() == "Light state: ACTIVE, deep state: ACTIVE")
        assertFalse("Still forced", Doze.isForced())
    }

    /** Without the charger, Android has no reason to wake up, so only the mark goes away. */
    @Test
    fun unforced_withTheScreenOff() {
        Device.run("dumpsys battery unplug")
        Doze.screenOff()
        Device.waitUntil("the screen to turn off") { Doze.read("screen") == "false" }
        Doze.force()
        val answer = Doze.unforce()
        note("unforce, screen off, no charger: $answer / ${Doze.summary()}")
        assertEquals(Doze.IDLE, Doze.deep())
        assertFalse("Still forced", Doze.isForced())
        Doze.screenOn()
        Device.waitUntil("Doze to end with the screen") { Doze.deep() == Doze.ACTIVE }
    }

    @Test
    fun charger_leavesItForced() {
        Device.run("dumpsys battery unplug")
        Doze.screenOff()
        Doze.force()
        for (change in listOf("reset", "unplug")) {
            Device.run("dumpsys battery $change")
            SystemClock.sleep(2_000)
            note("Charger, $change: ${Doze.summary()}")
            assertEquals("Charger, $change", Doze.IDLE, Doze.deep())
        }
    }

    /** The phone wakes up when it is moved, even if it is forced, and stays marked as forced. It has to be forced again. */
    @Test
    fun motion_endsIt() {
        Notices(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED) { "idle=${power.isDeviceIdleMode}" }.use { notices ->
            Doze.screenOff()
            Doze.force()
            Device.waitUntil("the app to know") { power.isDeviceIdleMode }
            val answer = Doze.ask("motion")
            Device.waitUntil("the app to know of the motion") { !power.isDeviceIdleMode }
            note("motion: $answer / ${Doze.summary()}")
            assertEquals("INACTIVE", Doze.deep())
            assertTrue("Not forced", Doze.isForced())
            note("force after the motion: ${Doze.force()} / ${Doze.summary()}")
            assertEquals(Doze.IDLE, Doze.deep())
            SystemClock.sleep(1_000)
            note("The app got: ${notices.take()}")
        }
    }

    /** Android waits for the person to unlock before it ends its own Doze. Releasing the forced one does not wait. */
    @Test
    fun screenOn_whileLocked() {
        Device.run("locksettings set-pin $PIN")
        try {
            Doze.screenOff()
            Doze.force()
            SystemClock.sleep(1_000)
            Device.run("input keyevent KEYCODE_WAKEUP")
            Device.waitUntil("the screen to turn on") { Doze.read("screen") == "true" }
            note("Locked: ${Doze.summary()}")
            val answer = Doze.unforce()
            note("unforce, locked: $answer / ${Doze.summary()}")
            assertEquals(Doze.ACTIVE, Doze.deep())
        } finally {
            Device.run("locksettings clear --old $PIN")
            Device.run("locksettings set-disabled true")
        }
    }

    /** Android opens a window from time to time, and the forced mode does not stop it. */
    @Test
    fun maintenance_isNotIdle() {
        Notices(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED) { "idle=${power.isDeviceIdleMode}" }.use { notices ->
            Doze.screenOff()
            save("active")
            Doze.force()
            Device.waitUntil("the app to know") { power.isDeviceIdleMode }
            save("forced")
            val step = Doze.ask("step deep")
            Device.waitUntil("the app to know of the window") { !power.isDeviceIdleMode }
            note("step: $step / ${Doze.summary()}")
            save("maintenance")
            assertEquals(Doze.MAINTENANCE, Doze.deep())
            assertTrue("Not forced", Doze.isForced())
            note("force in the window: ${Doze.force()} / ${Doze.summary()}")
            assertEquals(Doze.IDLE, Doze.deep())
            Doze.unforce()
            SystemClock.sleep(1_000)
            note("The app got: ${notices.take()}")
        }
    }

    @Test
    fun disabled_isRefused() {
        Doze.ask("disable")
        val answer = Doze.force()
        note("With Doze disabled: $answer / ${Doze.summary()}")
        assertEquals(Doze.ACTIVE, Doze.deep())
        Doze.ask("enable")
    }

    /** What the system and other tools changed, in the two places where it can be. */
    private fun constants() =
        Device.run("settings get global device_idle_constants").trim() + "\n" + Device.run("device_config list device_idle").trim()

    private fun save(state: String) = Output.note("deviceidle-${Build.VERSION.SDK_INT}-$state.txt", Device.run("dumpsys deviceidle"))

    private fun note(text: String) = Output.note("doze.txt", "[${Build.VERSION.SDK_INT}] $text")

    private companion object {
        const val PIN = "1234"
        const val FORCED = "Now forced in to deep idle mode"
    }
}
