package io.github.apollodaniel.frostnap.e2e.owner

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Owner
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import io.github.apollodaniel.frostnap.e2e.support.Status
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The reason to be the device owner: after a restart there is nothing to start. The runner restarts between the two halves. */
class OwnerRestartTest : E2eTest() {
    private val app = Sleeper(2)

    /** It leaves the device with an owner, on purpose. [after_worksWithNothingToStart] ends it. */
    @Test
    fun before_freezes() {
        app.reset()
        Frostnap.clearData()
        Owner.openAsOwner()
        Frostnap.search(app.label)
        Frostnap.tap("freeze_${app.name}")
        Frostnap.waitForFrozen(app)
        // Android writes the state of the packages a while after it changes, and a restart does not wait for it.
        SystemClock.sleep(15_000)
    }

    @Test
    fun after_worksWithNothingToStart() {
        val cleanup = Owner.Cleanup()
        try {
            assertFalse("Shizuku is running", Shizuku.isRunning())
            assertTrue("The restart unfroze the app. ${whatAndroidHas()}", app.isSuspended())
            Frostnap.open()
            Frostnap.waitForStatus(Status.READY)
            Frostnap.search(app.label)
            Frostnap.waitForFrozen(app)
            Frostnap.tap("unfreeze_${app.name}")
            Frostnap.waitForFree(app)
            assertFalse("Still suspended", app.isSuspended())
            app.wake()
        } finally {
            cleanup.finish()
        }
    }

    /** The owner has a list of its own, apart from the state of each app. Both should have it. */
    private fun whatAndroidHas(): String {
        val owner = Device.run("dumpsys device_policy").lines().filter { "uspended" in it }
        val app = Device.run("dumpsys package ${app.name}").lines().filter { "suspend" in it }
        return (owner + app).joinToString(" / ") { it.trim() }
    }
}
