package io.github.apollodaniel.frostnap.e2e.screen

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.Assert.assertTrue
import org.junit.Test

/** In two parts, with a restart of the device between them. */
open class ScreenRestartTest : E2eTest() {
    private val app = Sleeper(3)

    @Test
    fun before_choosesWhatToDo() {
        app.reset()
        Frostnap.allowNotifications()
        Frostnap.openConnected()
        Frostnap.turnOnDoze()
        Frostnap.createProfile("Restart", listOf(app), listOf("onScreenOff"))
        // Android writes what it knows about the packages a while after it changes.
        SystemClock.sleep(5_000)
    }

    @Test
    fun after_worksWithoutOpeningTheApp() {
        Device.waitUntil("Frostnap to start by itself", 60_000) {
            "ScreenService" in
                Device.run("dumpsys activity services ${Device.target}")
        }
        if (!asRoot) Shizuku.start()
        // Android 17 does not tell Frostnap that Shizuku started. It finds out when the screen turns off or on.
        Doze.screenOff()
        Doze.screenOn()
        Device.waitUntil("the privileged process", 30_000) { Device.processNamed("${Device.target}:privileged") != null }
        Device.run("dumpsys battery unplug")
        try {
            Doze.screenOff()
            Device.waitUntil("Doze", 10_000) { Doze.deep() == Doze.IDLE }
            assertTrue("The app was not frozen", app.isSuspended())
        } finally {
            Doze.reset()
        }
        app.reset()
    }
}
