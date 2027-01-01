package io.github.apollodaniel.frostnap.e2e.triggers

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import io.github.apollodaniel.frostnap.e2e.support.Status
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The charger and the battery, as Android simulates them. */
class PowerTest : E2eTest() {
    private val app = Sleeper(1)
    private val open = Sleeper(2)

    @Before
    fun prepare() {
        Doze.reset()
        battery("unplug")
        battery("set level 50")
        listOf(app, open).forEach { it.reset() }
        Frostnap.clearData()
        Frostnap.allowNotifications()
        Frostnap.openConnected()
    }

    @After
    fun reset() {
        Doze.reset()
        Frostnap.clearData()
        listOf(app, open).forEach { it.reset() }
    }

    @Test
    fun charger_freezesOnceForEachChange() {
        Frostnap.createProfile("Power", listOf(app), listOf("onChargerConnected"))
        staysFree("The profile was made with the charger as it is")
        battery("set ac 1")
        waitUntilFrozen()
        unfreeze()

        battery("set ac 1")
        battery("set level 51")
        staysFree("The charger was already connected")
        Frostnap.reopen()
        Frostnap.waitForStatus(Status.READY)
        staysFree("The app was closed and opened")

        battery("unplug")
        staysFree("It was disconnected")
        battery("set ac 1")
        waitUntilFrozen()
    }

    @Test
    fun chargerDisconnected_freezesInDozeToo() {
        battery("set ac 1")
        Frostnap.createProfile("Power", listOf(app), listOf("onChargerDisconnected"))
        staysFree("The charger is still connected")
        Device.ui.pressHome()
        Doze.screenOff()
        Doze.force()
        battery("unplug")
        waitUntilFrozen()
    }

    @Test
    fun battery_freezesOnceEachTimeItFallsBelowTheLimit() {
        // Far from the 20% at which Android warns about the battery: the interface of the image of Android 15 closes there.
        battery("set level 60")
        Frostnap.createProfile("Power", listOf(app), listOf("belowBattery", "battery_50"))
        battery("set level 50")
        staysFree("It is at the limit, and not below it")
        battery("set level 49")
        waitUntilFrozen()
        unfreeze()

        for (level in listOf(48, 50, 49)) battery("set level $level")
        staysFree("It was never above the limit again")
        Frostnap.reopen()
        Frostnap.waitForStatus(Status.READY)
        staysFree("The app was closed and opened")

        battery("set level 51")
        battery("set level 49")
        waitUntilFrozen()
    }

    @Test
    fun appOnTheScreen_isLeftAlone() {
        Frostnap.createProfile("Power", listOf(app, open), listOf("onChargerConnected"))
        open.wake()
        battery("set ac 1")
        waitUntilFrozen()
        SystemClock.sleep(1_000)
        assertFalse("It froze the app on the screen", open.isSuspended())
    }

    @Test
    fun withoutShizuku_theNotificationSaysWhatIsMissing() {
        Frostnap.createProfile("Power", listOf(app), listOf("onChargerConnected"))
        Device.waitUntil("the notification") { "Waiting for the charger or the battery" in notifications() }
        Shizuku.stop()
        Device.waitUntil("what is missing") { "Start Shizuku" in notifications() }
        battery("set ac 1")
        staysFree("There is no access")
        assertTrue("The service stopped", "Start Shizuku" in notifications())
    }

    /** Longer than it takes to freeze one app. */
    private fun staysFree(why: String) {
        SystemClock.sleep(3_000)
        assertFalse("$why, and the app was frozen", app.isSuspended())
    }

    private fun waitUntilFrozen() = Device.waitUntil("the app to be frozen") { app.isSuspended() }

    private fun unfreeze() {
        Frostnap.tap("unfreezeProfile_Power")
        Device.waitUntil("the app to be free") { !app.isSuspended() }
    }

    private fun notifications() = Device.run("dumpsys notification --noredact")

    private fun battery(change: String) {
        Device.run("dumpsys battery $change")
    }
}
