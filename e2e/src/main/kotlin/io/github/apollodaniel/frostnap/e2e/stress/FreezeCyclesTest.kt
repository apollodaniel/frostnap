package io.github.apollodaniel.frostnap.e2e.stress

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Freezes and unfreezes the same app 100 times. The runner restarts the device and repeats it, because
 * an app that was frozen once may refuse it later (Hail issue 412).
 */
class FreezeCyclesTest : E2eTest() {
    override val limitMinutes get() = 20L

    private val app = Sleeper(1)
    private val leftFrozen = Sleeper(2)

    @Test
    fun cycles_100Times() {
        app.install()
        leftFrozen.install()
        Frostnap.openConnected()
        Frostnap.search(leftFrozen.label)
        if (leftFrozen.isSuspended()) unfreeze(leftFrozen)

        Frostnap.search(app.label)
        repeat(100) { round ->
            if (round % 5 == 4) {
                Frostnap.tap("app_${app.name}")
                Frostnap.tap("disable")
                Frostnap.find("unfreeze")
                assertEquals("Round $round", 3, app.enabledState())
                Frostnap.tap("back")
            } else {
                freeze(app, round)
            }
            unfreeze(app)
        }

        // This one goes through the restart frozen, and the other one free.
        Frostnap.search(leftFrozen.label)
        freeze(leftFrozen, 100)
        SystemClock.sleep(15_000)
    }

    private fun freeze(app: Sleeper, round: Int) {
        Frostnap.tap("freeze_${app.name}")
        Frostnap.waitForFrozen(app)
        assertTrue("Round $round: not suspended", app.isSuspended())
        assertFalse("Round $round: the exemption appeared", app.isExempt())
    }

    private fun unfreeze(app: Sleeper) {
        Frostnap.tap("unfreeze_${app.name}")
        Frostnap.waitForFree(app)
        assertFalse("Still suspended", app.isSuspended())
    }
}
