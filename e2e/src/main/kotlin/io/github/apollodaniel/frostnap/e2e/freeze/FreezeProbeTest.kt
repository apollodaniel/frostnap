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
    override val limitMinutes get() = 10L

    private val cycled = Sleeper(1)
    private val leftFrozen = Sleeper(2)

    @Before
    fun install() {
        cycled.install()
        leftFrozen.install()
    }

    @Test
    fun modes() {
        cycled.wake()
        suspend(cycled)
        SystemClock.sleep(3_000)
        assertFalse("The service came back while suspended", cycled.isRunning())
        unsuspend(cycled)
        cycled.wake()

        val before = cycled.enabledState()
        Device.run("am force-stop ${cycled.name}")
        val disabled = Device.run("pm disable-user --user 0 ${cycled.name}")
        assertEquals(disabled, DISABLED_USER, cycled.enabledState())
        val enabled = Device.run("pm default-state --user 0 ${cycled.name}")
        assertEquals(enabled, before, cycled.enabledState())
        cycled.wake()
    }

    @Test
    fun exemption() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        cycled.setExempt(true)
        try {
            assertTrue("The mark was not set", cycled.isExempt())
            Device.run("pm suspend --user 0 ${cycled.name}")
            assertFalse("Android suspended an app with the mark", cycled.isSuspended())
        } finally {
            cycled.setExempt(false)
        }
        suspend(cycled)
        unsuspend(cycled)
    }

    /** Runs before each restart. One app crosses the restart frozen, and the other one free. */
    @Test
    fun cycles() {
        if (leftFrozen.isSuspended()) unsuspend(leftFrozen)
        repeat(10) {
            cycled.wake()
            suspend(cycled)
            unsuspend(cycled)
        }
        suspend(leftFrozen)
        // Android writes the state of the packages a while after it changes.
        SystemClock.sleep(15_000)
    }

    @Test
    fun afterRestart() {
        assertTrue("The restart unfroze the app", leftFrozen.isSuspended())
        unsuspend(leftFrozen)
        suspend(cycled)
        unsuspend(cycled)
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
