package io.github.apollodaniel.frostnap.e2e.access

import android.os.Build
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/**
 * The connection has to work and to come back by itself.
 *
 * The runner also starts [readyWithAdbAccess] with Shizuku out of reach, and there it must fail.
 * A test that passes without Shizuku would prove nothing.
 */
class ConnectionTest : E2eTest() {
    private val service = "${Device.target}:privileged"

    @Before
    fun connected() {
        if (!canary) Frostnap.openConnected()
    }

    @Test
    fun readyWithAdbAccess() {
        if (canary) Frostnap.reopen()
        Frostnap.waitForStatus(Status.READY)
        assertEquals("shell", Device.processNamed(service)?.user)
    }

    @Test
    fun serviceKilled_connectsAgain() {
        val before = Device.waitFor("the privileged process") { Device.processNamed(service) }
        Device.run("kill -9 ${before.pid}")
        val after = Device.waitFor("a new privileged process") { Device.processNamed(service)?.takeIf { it.pid != before.pid } }
        assertNotEquals(before.pid, after.pid)
        Frostnap.waitForRecovery()

        // The app gives each try 15 s. That limit must end with the try, and not drop a connection that works.
        val before15s = timeouts()
        SystemClock.sleep(17_000)
        assertEquals("The app dropped a connection that worked", before15s, timeouts())
        Frostnap.waitForStatus(Status.READY)
    }

    /** In the background Android frees memory, and with it any reference the app forgot to hold. */
    @Test
    fun serviceKilledInTheBackground_connectsAgain() {
        val before = Device.waitFor("the privileged process") { Device.processNamed(service) }
        Device.ui.pressHome()
        SystemClock.sleep(8_000)
        Device.run("kill -9 ${before.pid}")
        Device.waitUntil("a new privileged process") { Device.processNamed(service).let { it != null && it.pid != before.pid } }
        Frostnap.open()
        Frostnap.waitForStatus(Status.READY)
    }

    /** What a person does: leaves to start Shizuku, and comes back. */
    @Test
    fun shizukuStartedWhileAway_connectsOnReturn() {
        Shizuku.stop()
        Frostnap.waitForStatus(Status.NOT_RUNNING)
        Device.ui.pressHome()
        Shizuku.start()
        Frostnap.open()
        Frostnap.waitForStatus(Status.READY)
    }

    @Test
    fun shizukuStoppedAndStarted_connectsAgainWithoutATap() {
        // On Android 17, Shizuku 13.6.0 does not tell the apps on the screen: RikkaApps/Shizuku issue 1988.
        assumeTrue(Build.VERSION.SDK_INT < 37)
        Shizuku.stop()
        Frostnap.waitForStatus(Status.NOT_RUNNING)
        Shizuku.start()
        Frostnap.waitForStatus(Status.READY)
    }

    @Test
    fun appReopened_isReadyWithoutAsking() {
        Frostnap.reopen()
        Frostnap.waitForStatus(Status.READY)
    }

    @Test
    fun appClosed_leavesNoPrivilegedProcess() {
        Frostnap.forceStop()
        Device.waitUntil("the privileged process to end") { Device.processNamed(service) == null }
    }

    /** Then Shizuku is not there to end it. */
    @Test
    fun appClosedAfterShizukuStopped_leavesNoPrivilegedProcess() {
        Shizuku.stop()
        Frostnap.forceStop()
        Device.waitUntil("the privileged process to end") { Device.processNamed(service) == null }
    }

    private companion object {
        val canary = InstrumentationRegistry.getArguments().getString("canary") == "true"
    }

    private fun timeouts() = Device.run("logcat -d -s FrostnapAccess").lines().count { "did not answer" in it }
}
