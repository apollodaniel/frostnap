package io.github.apollodaniel.frostnap.e2e.screen

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Hotspot
import io.github.apollodaniel.frostnap.e2e.support.Output
import io.github.apollodaniel.frostnap.e2e.support.Radio
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import io.github.apollodaniel.frostnap.e2e.support.Status
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The radios, the sensors and the battery saver, which change with the screen and return with it. */
class SwitchTest : E2eTest() {
    private val radios = listOf(Radio.WIFI, Radio.MOBILE_DATA, Radio.BLUETOOTH).filter { it in Radio.there }

    @Before
    fun prepare() {
        Doze.reset()
        Device.run("dumpsys battery unplug")
        Frostnap.clearData()
        Radio.reset()
        Frostnap.allowNotifications()
        Frostnap.openConnected()
    }

    /** Before the data is cleared, because Frostnap would not know any more what to give back. */
    @After
    fun reset() {
        Doze.reset()
        Frostnap.clearData()
        Radio.reset()
    }

    @Test
    fun eachSwitch_changesBeforeDoze_andReturnsWithTheScreen() {
        Frostnap.turnOnDoze()
        Frostnap.turnOff(Radio.there)
        Doze.screenOff()
        Device.waitUntil("Doze") { Doze.deep() == Doze.IDLE }
        assertEquals("Not changed before Doze", emptyList<Radio>(), Radio.there.filter { !it.isAsleep() })

        val start = SystemClock.uptimeMillis()
        Doze.screenOn()
        Device.waitUntil("the radios to return", RETURN_MS) { radios.none { it.isAsleep() } }
        Output.note("switches.txt", "The radios returned after ${SystemClock.uptimeMillis() - start} ms")
        Device.waitUntil("everything to return", RETURN_MS) { Radio.there.none { it.isAsleep() } }

        Frostnap.reopen()
        Frostnap.tap("openSettings")
        Frostnap.tap("openHistory")
        Frostnap.find("run")
        assertTrue(Frostnap.hasTag("runTurnedOff"))
        assertTrue(Frostnap.hasTag("runBatterySaver"))
        assertTrue("Android refused one", !Frostnap.hasTag("runNotTurnedOff"))
    }

    @Test
    fun whatWasOff_staysOff() {
        val before = listOf(Radio.BLUETOOTH, Radio.LOCATION, Radio.BATTERY_SAVER).filter { it in Radio.there }
        before.forEach { it.set(it.asleep) }
        Device.waitUntil("the phone to be ready") { before.all { it.isAsleep() } }
        Frostnap.turnOff(Radio.there)
        Doze.screenOff()
        Device.waitUntil("everything to rest") { Radio.there.all { it.isAsleep() } }
        Doze.screenOn()
        Device.waitUntil("the others to return") { (Radio.there - before.toSet()).none { it.isAsleep() } }
        SystemClock.sleep(2_000)
        assertEquals("It changed what was not its own", before, Radio.there.filter { it.isAsleep() })
    }

    @Test
    fun connection_staysForMusicAndForWhoSharesIt() {
        Frostnap.turnOff(radios + Radio.LOCATION)
        val player = Sleeper(1)
        player.reset()
        player.play()
        try {
            connectionStays("music")
        } finally {
            player.reset()
        }
        Hotspot.start()
        try {
            connectionStays("the hotspot")
        } finally {
            Hotspot.stop()
        }
    }

    private fun connectionStays(what: String) {
        Device.ui.pressHome()
        // A phone with only one Wi-Fi radio, such as the emulator, leaves its network to share the connection.
        SystemClock.sleep(3_000)
        val before = radios.filter { !it.isAsleep() }
        assertTrue("Only $before are on, so this proves nothing", before.size >= 2)
        Doze.screenOff()
        // It is the last one, so the others had their turn.
        Device.waitUntil("the location to be off") { Radio.LOCATION.isAsleep() }
        SystemClock.sleep(1_000)
        assertEquals("Turned off in spite of $what", before, radios.filter { !it.isAsleep() })
        Doze.screenOn()
        Device.waitUntil("the location to return") { !Radio.LOCATION.isAsleep() }
    }

    @Test
    fun screenTurnedOnAtAnyMoment_leavesNothingOff() {
        Frostnap.turnOff(Radio.there)
        for (wait in listOf(0L, 150, 400, 800, 1_500)) {
            Doze.screenOff()
            SystemClock.sleep(wait)
            Doze.screenOn()
            // Nothing that began before may finish later.
            SystemClock.sleep(2_000)
            Device.waitUntil("everything to be on after $wait ms") { Radio.there.none { it.isAsleep() } }
        }
    }

    @Test
    fun appClosedInTheMiddle_givesEverythingBackWhenItOpens() {
        Frostnap.turnOff(Radio.there)
        for (wait in listOf(200L, 500, 900, 3_000)) {
            Frostnap.waitForStatus(Status.READY)
            Doze.screenOff()
            SystemClock.sleep(wait)
            Frostnap.forceStop()
            val off = Radio.there.count { it.isAsleep() }
            Output.note("switches.txt", "Closed after $wait ms, with $off changed")
            if (wait == 3_000L) assertTrue("Nothing had changed yet, so this proves nothing", off > 0)
            Doze.screenOn()
            Frostnap.open()
            Device.waitUntil("everything to be back after $wait ms") { Radio.there.none { it.isAsleep() } }
        }
    }

    private companion object {
        const val RETURN_MS = 3_000L
    }
}
