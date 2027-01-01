package io.github.apollodaniel.frostnap.e2e.updates

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.Assert.assertFalse
import org.junit.Test

/** In two parts, with a restart of the device between them. */
class UpdateRestartTest : E2eTest() {
    override val limitMinutes get() = 10L

    private val app = Sleeper(1)

    @Test
    fun before_opensTheWindow() {
        app.reset()
        Sleeper.store.install()
        // A window that a failure left open would change what the list shows.
        Frostnap.clearData()
        Frostnap.allowNotifications()
        Frostnap.openConnected()
        Frostnap.search(app.label)
        Frostnap.tap("freeze_${app.name}")
        Frostnap.waitForFrozen(app)
        Frostnap.tap("openSettings")
        Frostnap.tap("update_droidify")
        Device.waitUntil("the app to be free") { !app.isSuspended() }
        // Android and Shizuku write what changed, such as the permission just given, up to 10 seconds later.
        SystemClock.sleep(15_000)
    }

    /** Without opening Frostnap. The 5 minutes count from the moment when the screen turns off. */
    @Test
    fun after_theAppsFreezeAgain() {
        Device.waitUntil("Frostnap to start by itself", 60_000) {
            "UpdateService" in Device.run("dumpsys activity services ${Device.target}")
        }
        assertFalse("The app is already frozen", app.isSuspended())
        Shizuku.start()
        try {
            Doze.screenOff()
            Device.waitUntil("the app to be frozen again", 6 * 60_000) { app.isSuspended() }
        } finally {
            Doze.reset()
            Sleeper.store.uninstall()
        }
        app.reset()
    }
}
