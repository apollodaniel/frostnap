package io.github.apollodaniel.frostnap.e2e.freeze

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.HomeScreen
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** An app that is free only until the person leaves it. */
open class OpenedTest : E2eTest() {
    private val app = Sleeper(1)

    @Before
    fun disable() {
        HomeScreen.clear()
        app.reset()
        Frostnap.clearData()
        Frostnap.openConnected()
        Frostnap.search(app.label)
        Frostnap.tap("app_${app.name}")
        Frostnap.tap("disable")
        Frostnap.find("unfreeze")
    }

    @After
    fun reset() {
        Doze.reset()
        HomeScreen.clear()
        Frostnap.clearData()
        app.reset()
    }

    @Test
    fun openedApp_freezesAgainOnlyAfterThePersonLeaves() {
        open()
        // Longer than it takes to freeze, so the app that is open does not count as left.
        staysFree(40_000)

        // To another app, and back before the time is over.
        Device.ui.pressHome()
        staysFree(20_000)
        app.wake()
        staysFree(15_000)

        Device.ui.pressHome()
        waitUntilFrozen()
    }

    @Test
    fun screenTurnedOff_countsAsLeaving() {
        Device.run("dumpsys battery unplug")
        open()
        Doze.screenOff()
        waitUntilFrozen()
    }

    @Test
    fun keptApp_staysFree() {
        open()
        Frostnap.open()
        Frostnap.tap("keepOpen")
        Device.waitUntil("nothing to wait for") { !Frostnap.hasTag("keepOpen") }
        Device.ui.pressHome()
        staysFree(45_000)
    }

    /** The home screen takes away the icon of a disabled app, but not the one that Frostnap made. */
    @Test
    fun icon_opensTheAppWhileItIsFrozenAndStays() {
        Frostnap.tap("pinApp")
        HomeScreen.accept()
        closeApp()
        repeat(2) {
            HomeScreen.find(app.label).click()
            Device.waitUntil("the app to open") { !isFrozen() && app.isRunning() }
            Device.ui.pressHome()
            waitUntilFrozen()
        }
        assertFalse("Frostnap came to the screen", Frostnap.hasTag("unfreeze"))
    }

    private fun open() {
        Frostnap.tap("openForNow")
        Device.waitUntil("the app to open") { !isFrozen() && app.isRunning() }
    }

    private fun isFrozen() = app.enabledState() == DISABLED

    private fun staysFree(time: Long) {
        val end = SystemClock.uptimeMillis() + time
        while (SystemClock.uptimeMillis() < end) {
            assertFalse("Frozen too early", isFrozen())
            SystemClock.sleep(1_000)
        }
    }

    private fun waitUntilFrozen() {
        val start = SystemClock.uptimeMillis()
        Device.waitUntil("the app to be frozen again", 60_000) { isFrozen() }
        assertTrue("Frozen right away", SystemClock.uptimeMillis() - start > 20_000)
    }

    private companion object {
        /** `PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER`. */
        const val DISABLED = 3
    }
}
