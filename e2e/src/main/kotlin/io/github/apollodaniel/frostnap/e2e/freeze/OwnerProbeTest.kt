package io.github.apollodaniel.frostnap.e2e.freeze

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import io.github.apollodaniel.frostnap.e2e.support.TestOwner
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * What the device owner and the ADB user, which Shizuku is, can undo of each other. The answer is nothing, in both directions,
 * and this is why the apps are unfrozen before a change of access, and before the owner leaves.
 */
class OwnerProbeTest : E2eTest() {
    private val app = Sleeper(1)

    @Before
    fun reset() = app.reset()

    /** One test leaves it frozen for good. */
    @After
    fun remove() = app.uninstall()

    @Test
    fun suspendedByTheOwner_staysForTheShell() = TestOwner.during(listOf(app)) {
        app.wake()
        assertEquals(emptyList<String>(), TestOwner.setSuspended(listOf(app), true))
        assertTrue("The owner did not suspend it", app.isSuspended())
        unsuspendAsShell()
        assertTrue("The shell undid what the owner did", app.isSuspended())
        assertEquals(emptyList<String>(), TestOwner.setSuspended(listOf(app), false))
        assertFalse("The owner did not undo it", app.isSuspended())
        app.wake()
    }

    @Test
    fun suspendedByTheShell_staysForTheOwner() = TestOwner.during(listOf(app)) {
        app.suspendOutside()
        // It says that all went well.
        assertEquals(emptyList<String>(), TestOwner.setSuspended(listOf(app), false))
        assertTrue("The owner undid what the shell did", app.isSuspended())
        unsuspendAsShell()
        assertFalse("The shell did not undo it", app.isSuspended())
    }

    @Test
    fun hiddenByTheOwner_staysForTheShell() = TestOwner.during(listOf(app)) {
        app.wake()
        assertTrue("The owner did not hide it", TestOwner.setHidden(app, true))
        Device.waitUntil("the hidden app to close") { !app.isRunning() }
        Device.run("pm unhide --user 0 ${app.name}")
        Device.run("pm default-state --user 0 ${app.name}")
        assertTrue("The shell showed it again", TestOwner.isHidden(app))
        assertTrue("The owner did not show it again", TestOwner.setHidden(app, false))
        app.wake()
    }

    @Test
    fun disabledByTheShell_staysForTheOwner() = TestOwner.during(listOf(app)) {
        Device.run("pm disable-user --user 0 ${app.name}")
        TestOwner.setHidden(app, false)
        assertTrue("The owner may enable an app", TestOwner.enable(app) is SecurityException)
        assertEquals(DISABLED_USER, app.enabledState())
        Device.run("pm default-state --user 0 ${app.name}")
        app.wake()
    }

    /** Only installing the app again would free it then. */
    @Test
    fun withoutTheOwner_whatItSuspendedStaysSuspended() {
        TestOwner.during(listOf(app)) {
            TestOwner.setSuspended(listOf(app), true)
            TestOwner.resign()
        }
        SystemClock.sleep(1_000)
        unsuspendAsShell()
        assertTrue("It is free", app.isSuspended())
    }

    private fun unsuspendAsShell() {
        Device.run("pm unsuspend --user 0 ${app.name}")
    }

    private companion object {
        /** `PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER`. */
        const val DISABLED_USER = 3
    }
}
