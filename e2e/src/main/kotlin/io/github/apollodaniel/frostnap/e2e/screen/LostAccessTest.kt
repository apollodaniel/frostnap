package io.github.apollodaniel.frostnap.e2e.screen

import android.os.SystemClock
import androidx.test.uiautomator.By
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * On some phones ADB restarts when the screen turns off or on, and Shizuku ends with it. Something may start it again a few
 * seconds later, and then Frostnap has to finish what it was doing.
 */
class LostAccessTest : E2eTest() {
    override val limitMinutes get() = 5L

    private val apps = List(3) { Sleeper(it + 1) }

    @Before
    fun prepare() {
        Doze.reset()
        Device.run("dumpsys battery unplug")
        apps.forEach { it.reset() }
        Frostnap.clearData()
        Frostnap.allowNotifications()
        Frostnap.openConnected()
        Frostnap.turnOnDoze()
        Frostnap.createProfile("Night", apps, listOf("onScreenOff", "untilScreenOn"))
        Device.ui.pressHome()
    }

    @After
    fun reset() {
        Shizuku.start()
        Doze.reset()
        Frostnap.clearData()
        apps.forEach { it.reset() }
    }

    @Test
    fun shizukuStopsBeforeTheScreen_andTheHistoryHasOneLine() {
        loseEverything()
        Doze.screenOff()
        // The wait before it freezes is over, and it already knows that there is no access.
        SystemClock.sleep(3_000)
        assertTrue(apps.none { it.isSuspended() })
        Shizuku.start()
        waitUntilDone("after the screen")

        Doze.screenOn()
        waitUntilUndone("after the screen")
        Frostnap.reopen()
        Frostnap.tap("openSettings")
        Frostnap.tap("openHistory")
        Frostnap.find("held_access")
        assertEquals(1, Device.ui.findObjects(By.res("run")).size)
        assertTrue(apps.all { it.label in Frostnap.textOf("runFrozen") })
    }

    @Test
    fun shizukuStopsAtAnyMomentAfterTheScreen_andAllIsDoneInTheEnd() {
        for (wait in listOf(0L, 200, 500, 900, 1_500)) {
            Doze.screenOff()
            SystemClock.sleep(wait)
            loseEverything()
            Shizuku.start()
            waitUntilDone("$wait ms")
            Doze.screenOn()
            waitUntilUndone("$wait ms")
        }
    }

    @Test
    fun shizukuStopsWhenTheScreenTurnsOn_andTheAppsAreUnfrozen() {
        for (wait in listOf(0L, 100, 300)) {
            Doze.screenOff()
            waitUntilDone("before $wait ms")
            Doze.screenOn()
            SystemClock.sleep(wait)
            loseEverything()
            Shizuku.start()
            waitUntilUndone("$wait ms")
        }
    }

    /** As when ADB restarts: the process that Shizuku started for Frostnap ends too. */
    private fun loseEverything() {
        Device.processNamed("${Device.target}:privileged")?.let { Device.run("kill -9 ${it.pid}") }
        Shizuku.stop()
    }

    private fun waitUntilDone(moment: String) {
        Device.waitUntil("the apps to be frozen, $moment", LIMIT_MS) { apps.all { it.isSuspended() } }
        Device.waitUntil("Doze, $moment", LIMIT_MS) { Doze.deep() == Doze.IDLE }
    }

    private fun waitUntilUndone(moment: String) {
        Device.waitUntil("the apps to be free, $moment", LIMIT_MS) { apps.none { it.isSuspended() } }
        Device.waitUntil("Doze to end, $moment", LIMIT_MS) { Doze.deep() == Doze.ACTIVE && !Doze.isForced() }
    }

    private companion object {
        /** Connecting again can take a while: Shizuku may first wait for the process that it lost. */
        const val LIMIT_MS = 45_000L
    }
}
