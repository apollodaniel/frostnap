package io.github.apollodaniel.frostnap.e2e.stress

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Output
import io.github.apollodaniel.frostnap.e2e.support.Radio
import io.github.apollodaniel.frostnap.e2e.support.Status
import org.junit.After
import org.junit.Before
import org.junit.Test

/** Ends the app at a different moment each time. Another number of rounds goes in the argument "rounds". */
class SwitchCyclesTest : E2eTest() {
    override val limitMinutes get() = 40L

    private val rounds = InstrumentationRegistry.getArguments().getString("rounds")?.toInt() ?: 100

    @Before
    fun prepare() {
        Doze.reset()
        Device.run("dumpsys battery unplug")
        Frostnap.clearData()
        Radio.reset()
        Frostnap.allowNotifications()
        Frostnap.openConnected()
        Frostnap.turnOnDoze()
        Frostnap.turnOff(Radio.there)
    }

    @After
    fun reset() {
        Doze.reset()
        Frostnap.clearData()
        Radio.reset()
    }

    /** In one round while they turn off, and in the next while they return. */
    @Test
    fun appClosedInTheMiddle_losesNoChange() = repeat(rounds) { round ->
        val wait = round * STEP_MS % LONGEST_MS
        val returning = round % 2 == 1
        Frostnap.waitForStatus(Status.READY)
        Doze.screenOff()
        if (returning) {
            Device.waitUntil("everything to rest, round $round") { Radio.there.all { it.isAsleep() } }
            Doze.screenOn()
        }
        SystemClock.sleep(wait)
        Frostnap.forceStop()
        val off = Radio.there.count { it.isAsleep() }
        if (!returning) Doze.screenOn()
        Frostnap.open()
        Device.waitUntil("everything to be back, round $round, closed after $wait ms") { Radio.there.none { it.isAsleep() } }
        Output.note("switch-cycles.txt", "Round $round: closed after $wait ms, with $off changed")
    }

    private companion object {
        /** It has no common divisor with [LONGEST_MS], so that the moments do not repeat. */
        const val STEP_MS = 337L
        const val LONGEST_MS = 2_500L
    }
}
