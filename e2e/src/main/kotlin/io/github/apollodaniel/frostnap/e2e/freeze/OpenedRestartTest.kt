package io.github.apollodaniel.frostnap.e2e.freeze

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.Assert.assertFalse
import org.junit.Test

/** The device restarts while an app is open only for now. The runner restarts it between the two halves. */
open class OpenedRestartTest : E2eTest() {
    private val app = Sleeper(3)

    @Test
    fun before_opens() {
        app.reset()
        Frostnap.openConnected()
        Frostnap.search(app.label)
        Frostnap.tap("freeze_${app.name}")
        Frostnap.waitForFrozen(app)
        Frostnap.tap("app_${app.name}")
        Frostnap.tap("openForNow")
        Device.waitUntil("the app to open") { !app.isSuspended() && app.isRunning() }
        // Android writes the state of the packages a while after it changes, and a restart does not wait for it.
        SystemClock.sleep(15_000)
        assertFalse("It is still on the screen", app.isSuspended())
    }

    /** Nobody opens Frostnap. */
    @Test
    fun after_freezesByItself() {
        startAccess()
        Device.ui.pressHome()
        Device.waitUntil("the app to be frozen again", 90_000) { app.isSuspended() }
        app.reset()
    }
}
