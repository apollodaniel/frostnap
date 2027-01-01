package io.github.apollodaniel.frostnap.e2e.screen

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Output
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** What happens when the screen turns off, on a phone that is not charging. */
open class ScreenOffTest : E2eTest() {
    private val apps = List(3) { Sleeper(it + 1) }

    @Before
    fun prepare() {
        Doze.reset()
        Device.run("dumpsys battery unplug")
        apps.forEach { it.reset() }
        Frostnap.clearData()
        Frostnap.allowNotifications()
        Frostnap.openConnected()
    }

    @After
    fun reset() {
        Doze.reset()
        Frostnap.clearData()
        apps.forEach { it.reset() }
    }

    @Test
    fun appsAreFrozen_andThenThePhoneEntersDoze() {
        apps.forEach { it.wake() }
        Frostnap.open()
        Frostnap.turnOnDoze()
        Frostnap.createProfile("Night", apps, listOf("onScreenOff"))
        Device.ui.pressHome()

        val start = SystemClock.uptimeMillis()
        Doze.screenOff()
        Device.waitUntil("Doze", LIMIT_MS) { Doze.deep() == Doze.IDLE }
        val time = SystemClock.uptimeMillis() - start
        assertTrue("Doze began before the apps were frozen", apps.all { it.isSuspended() })
        Output.note("screen-off.txt", "${apps.size} apps frozen and in Doze after $time ms")
        Device.waitUntil("nothing to stay forced") { !Doze.isForced() }
        assertEquals(Doze.IDLE, Doze.deep())

        Doze.screenOn()
        Device.waitUntil("Doze to end", LIMIT_MS) { Doze.deep() == Doze.ACTIVE }
        assertTrue("The apps did not stay frozen", apps.all { it.isSuspended() })
        openHistory()
        assertTrue(apps.all { it.label in Frostnap.textOf("runFrozen") })
        assertTrue(Frostnap.hasTag("runDoze"))
    }

    @Test
    fun screenTurnedOnAtAnyMoment_neverLeavesDozeForced() {
        Frostnap.turnOnDoze()
        Frostnap.createProfile("Night", apps, listOf("onScreenOff", "untilScreenOn"))
        for (wait in listOf(0L, 100, 250, 400, 600, 900, 1_500)) {
            Doze.screenOff()
            SystemClock.sleep(wait)
            Doze.screenOn()
            Device.waitUntil("the phone to be awake after $wait ms", LIMIT_MS) { Doze.deep() == Doze.ACTIVE && !Doze.isForced() }
            Device.waitUntil("the apps to be free after $wait ms") { apps.none { it.isSuspended() } }
            // Nothing that began before may finish later.
            SystemClock.sleep(1_500)
            assertEquals("Doze came back after $wait ms", Doze.ACTIVE, Doze.deep())
            assertFalse("Forced after $wait ms", Doze.isForced())
            assertTrue("Frozen after $wait ms", apps.none { it.isSuspended() })
        }
    }

    @Test
    fun appInUse_andAppThatPlays_areLeftAlone() {
        val (player, open, other) = apps
        Frostnap.createProfile("Night", apps, listOf("onScreenOff"))
        player.play()
        open.wake()
        Doze.screenOff()
        Device.waitUntil("${other.name} to be frozen") { other.isSuspended() }
        SystemClock.sleep(1_000)
        assertFalse("It froze the app that plays", player.isSuspended())
        assertFalse("It froze the app on the screen", open.isSuspended())
        assertTrue(player.isRunning())
        Doze.screenOn()
        openHistory()
        assertTrue(player.label in Frostnap.textOf("run_PLAYING"))
        assertTrue(open.label in Frostnap.textOf("run_IN_USE"))
    }

    @Test
    fun whileCharging_appsAreFrozenWithoutDoze() {
        Device.run("dumpsys battery reset")
        Device.run("dumpsys battery set ac 1")
        Frostnap.turnOnDoze()
        Frostnap.createProfile("Night", apps.take(1), listOf("onScreenOff"))
        Doze.screenOff()
        Device.waitUntil("the app to be frozen") { apps.first().isSuspended() }
        SystemClock.sleep(2_000)
        assertFalse(Doze.isForced())
        Doze.screenOn()
        openHistory()
        assertTrue(Frostnap.hasTag("runDoze"))
    }

    private fun openHistory() {
        Frostnap.reopen()
        Frostnap.tap("openSettings")
        Frostnap.tap("openHistory")
        Frostnap.find("run")
    }

    private companion object {
        const val LIMIT_MS = 5_000L
    }
}
