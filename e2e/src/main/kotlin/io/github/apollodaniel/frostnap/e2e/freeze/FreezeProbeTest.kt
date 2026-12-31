package io.github.apollodaniel.frostnap.e2e.freeze

import android.os.Build
import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** What Android itself lets the ADB user do, without Frostnap in between. The app relies on every answer here. */
class FreezeProbeTest : E2eTest() {
    private val app = Sleeper(1)

    @Before
    fun reset() = app.reset()

    @Test
    fun modes() {
        app.wake()
        suspend(app)
        SystemClock.sleep(3_000)
        assertFalse("The service came back while suspended", app.isRunning())
        unsuspend(app)
        app.wake()

        val before = app.enabledState()
        Device.run("am force-stop ${app.name}")
        val disabled = Device.run("pm disable-user --user 0 ${app.name}")
        assertEquals(disabled, DISABLED_USER, app.enabledState())
        val enabled = Device.run("pm default-state --user 0 ${app.name}")
        assertEquals(enabled, before, app.enabledState())
        app.wake()
    }

    @Test
    fun exemption() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        app.setExempt(true)
        try {
            assertTrue("The mark was not set", app.isExempt())
            Device.run("pm suspend --user 0 ${app.name}")
            assertFalse("Android suspended an app with the mark", app.isSuspended())
        } finally {
            app.setExempt(false)
        }
        suspend(app)
        unsuspend(app)
    }

    private fun suspend(app: Sleeper) {
        Device.run("cmd appops set ${app.name} RUN_ANY_IN_BACKGROUND ignore")
        Device.run("am force-stop ${app.name}")
        val answer = Device.run("pm suspend --user 0 ${app.name}")
        assertTrue("Not suspended: $answer", app.isSuspended())
        assertFalse("Still running: ${app.name}", app.isRunning())
        assertFalse("Suspending left the exemption on", app.isExempt())
    }

    private fun unsuspend(app: Sleeper) {
        val answer = Device.run("pm unsuspend --user 0 ${app.name}")
        Device.run("cmd appops set ${app.name} RUN_ANY_IN_BACKGROUND default")
        assertFalse("Still suspended: $answer", app.isSuspended())
        assertFalse("Unsuspending left the exemption on", app.isExempt())
    }

    private companion object {
        /** `PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER`. */
        const val DISABLED_USER = 3
    }
}
