package io.github.apollodaniel.frostnap.e2e.triggers

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** In two parts, with a restart of the device between them. The emulator starts with the charger connected. */
class PowerRestartTest : E2eTest() {
    private val app = Sleeper(1)

    @Test
    fun before_freezesWithTheCharger() {
        app.reset()
        Device.run("dumpsys battery unplug")
        Frostnap.allowNotifications()
        Frostnap.openConnected()
        Frostnap.createProfile("Charger", listOf(app), listOf("onChargerConnected"))
        SystemClock.sleep(3_000)
        Device.run("dumpsys battery reset")
        Device.waitUntil("the app to be frozen") { app.isSuspended() }
        Frostnap.tap("unfreezeProfile_Charger")
        Device.waitUntil("the app to be free") { !app.isSuspended() }
        // Android writes what it knows about the packages a while after it changes, and Shizuku its permissions after 10 s.
        SystemClock.sleep(15_000)
    }

    @Test
    fun after_theSameChargerDoesNotFreezeAgain() {
        Device.waitUntil("Frostnap to start by itself", 60_000) {
            "ScreenService" in Device.run("dumpsys activity services ${Device.target}")
        }
        // A trigger without Shizuku would say in the log that it could not freeze, after waiting for the access.
        SystemClock.sleep(15_000)
        assertEquals("", Device.run("logcat -d -v raw -s FrostnapPower").lines().filter { "frozen" in it }.joinToString("\n"))
        Shizuku.start()
        // Android 17 does not tell Frostnap that Shizuku started. It finds out when the screen turns off or on.
        Doze.screenOff()
        Doze.screenOn()
        Device.waitUntil("the privileged process", 30_000) { Device.processNamed("${Device.target}:privileged") != null }
        SystemClock.sleep(3_000)
        assertFalse("The same charger froze it again", app.isSuspended())
        try {
            Device.run("dumpsys battery unplug")
            SystemClock.sleep(1_000)
            Device.run("dumpsys battery set ac 1")
            Device.waitUntil("a new change to freeze the app") { app.isSuspended() }
        } finally {
            Device.run("dumpsys battery reset")
        }
        app.reset()
    }
}
