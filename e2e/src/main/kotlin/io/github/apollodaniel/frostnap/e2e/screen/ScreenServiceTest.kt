package io.github.apollodaniel.frostnap.e2e.screen

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Output
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Two hours of a phone in the pocket and out of it. The argument "minutes" makes it shorter, to try it on a computer. */
class ScreenServiceTest : E2eTest() {
    override val limitMinutes get() = MINUTES + 10

    private val app = Sleeper(1)

    @Before
    fun prepare() {
        Doze.reset()
        Device.run("dumpsys battery unplug")
        app.reset()
        Frostnap.clearData()
        Frostnap.allowNotifications()
        Frostnap.openConnected()
        Frostnap.turnOnDoze()
        Frostnap.createProfile("Night", listOf(app), listOf("onScreenOff", "untilScreenOn"))
        Device.ui.pressHome()
    }

    @After
    fun reset() {
        Doze.reset()
        Frostnap.clearData()
        app.reset()
    }

    @Test
    fun androidNeverStopsTheService() {
        val minutes = InstrumentationRegistry.getArguments().getString("minutes")?.toLong() ?: MINUTES
        val end = SystemClock.elapsedRealtime() + minutes * 60_000
        val process = Frostnap.pid()
        var round = 0
        while (SystemClock.elapsedRealtime() < end) {
            round++
            Doze.screenOff()
            Device.waitUntil("Doze, round $round", 10_000) { Doze.deep() == Doze.IDLE }
            assertTrue("Free in Doze, round $round", app.isSuspended())
            // Short and long ones, as in a day.
            SystemClock.sleep(if (round % 10 == 0) 120_000 else 10_000)
            Doze.screenOn()
            Device.waitUntil("the phone to be awake, round $round", 10_000) { Doze.deep() == Doze.ACTIVE && !app.isSuspended() }
            assertFalse("Forced, round $round", Doze.isForced())
            assertEquals("Android stopped Frostnap, round $round", process, Frostnap.pid())
            SystemClock.sleep(5_000)
        }
        Output.note("screen-off.txt", "$round rounds in $minutes minutes, always in the process $process")
    }

    /** The first wait is of one minute, and it counts only while the phone is awake. */
    @Test
    fun phoneThatMoved_entersDozeAgain() {
        Doze.screenOff()
        Device.waitUntil("Doze", 10_000) { Doze.deep() == Doze.IDLE }
        Doze.ask("motion")
        Device.waitUntil("Doze to end", 10_000) { Doze.deep() != Doze.IDLE }
        Device.waitUntil("Doze to come back", 150_000) { Doze.deep() == Doze.IDLE }
        assertFalse(Doze.isForced())
    }

    private companion object {
        const val MINUTES = 120L
    }
}
