package io.github.apollodaniel.frostnap.e2e.screen

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Calls
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Hotspot
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** What holds the sequence with the screen off, and that it goes on by itself after it. */
open class ExceptionTest : E2eTest() {
    private val app = Sleeper(1)
    private val player = Sleeper(2)

    @Before
    fun prepare() {
        Doze.reset()
        Calls.end()
        Device.run("dumpsys battery unplug")
        listOf(app, player).forEach { it.reset() }
        Frostnap.clearData()
        Frostnap.allowNotifications()
        Frostnap.openConnected()
        Frostnap.turnOnDoze()
        Frostnap.createProfile("Night", listOf(app, player), listOf("onScreenOff"))
    }

    @After
    fun reset() {
        Calls.end()
        Doze.reset()
        Frostnap.clearData()
        listOf(app, player).forEach { it.reset() }
    }

    @Test
    fun aCallHolds_andItGoesOnWhenItEnds() {
        Calls.start()
        staysAwake()
        assertTrue("The call did not last", Calls.isOn())
        Calls.end()
        goesOn()
        assertTrue(app.isSuspended() && player.isSuspended())
        historyHas("held_call")
    }

    @Test
    fun musicHolds_whenChosen() {
        choose("waitForMusic")
        player.play()
        staysAwake()
        assertTrue(player.isRunning())
        player.forceStop()
        goesOn()
        historyHas("held_playing")
    }

    @Test
    fun theSharedConnectionHolds_whenChosen() {
        choose("waitForSharing")
        Hotspot.start()
        try {
            staysAwake()
        } finally {
            Hotspot.stop()
        }
        goesOn()
        historyHas("held_sharing")
    }

    @Test
    fun theChargerHolds_whenChosen() {
        choose("waitForCharger")
        Device.run("dumpsys battery set ac 1")
        staysAwake()
        Device.run("dumpsys battery unplug")
        goesOn()
        historyHas("held_charging")
    }

    private fun choose(tag: String) {
        Frostnap.tap("openSettings")
        Frostnap.findWhole(tag)
        Frostnap.tap(tag)
        Frostnap.waitUntilChosen(tag)
        Frostnap.tap("back")
    }

    /** Longer than it takes to freeze and to enter Doze. */
    private fun staysAwake() {
        Device.ui.pressHome()
        Doze.screenOff()
        Device.waitUntil("the screen to turn off") { Doze.read("screen") == "false" }
        SystemClock.sleep(5_000)
        assertFalse("It froze an app", app.isSuspended() || player.isSuspended())
        assertNotEquals("It entered Doze", Doze.IDLE, Doze.deep())
    }

    private fun goesOn() {
        Device.waitUntil("Doze after it", 30_000) { Doze.deep() == Doze.IDLE }
        assertEquals("The screen turned on", "false", Doze.read("screen"))
        assertTrue("Doze began before the app was frozen", app.isSuspended())
    }

    private fun historyHas(tag: String) {
        Doze.screenOn()
        Frostnap.reopen()
        Frostnap.tap("openSettings")
        Frostnap.tap("openHistory")
        Frostnap.find("run")
        assertTrue("The history does not say why", Frostnap.hasTag(tag))
    }
}
