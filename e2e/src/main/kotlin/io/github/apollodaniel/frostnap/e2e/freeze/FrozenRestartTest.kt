package io.github.apollodaniel.frostnap.e2e.freeze

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** An app that is frozen while the device restarts. The runner restarts it between the two halves. */
open class FrozenRestartTest : E2eTest() {
    private val app = Sleeper(2)

    @Test
    fun before_freezes() {
        app.reset()
        Frostnap.openConnected()
        Frostnap.search(app.label)
        Frostnap.tap("freeze_${app.name}")
        Frostnap.waitForFrozen(app)
        // Android writes the state of the packages a while after it changes, and a restart does not wait for it.
        SystemClock.sleep(15_000)
    }

    @Test
    fun after_isStillFrozenAndCanBeUnfrozen() {
        assertTrue("The restart unfroze the app", app.isSuspended())
        assertEquals("ignore", app.background())
        startAccess()
        Frostnap.openConnected()
        Frostnap.search(app.label)
        Frostnap.waitForFrozen(app)
        Frostnap.tap("unfreeze_${app.name}")
        Frostnap.waitForFree(app)
        assertFalse("Still suspended", app.isSuspended())
        // An app where nobody ever set this comes back as "allow", which is what the system uses by default.
        assertNotEquals("Still restricted", "ignore", app.background())
        app.wake()
    }
}
