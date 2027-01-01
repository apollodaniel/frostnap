package io.github.apollodaniel.frostnap.screen

import io.github.apollodaniel.frostnap.core.screen.Switch
import io.github.apollodaniel.frostnap.freeze.FakePhone
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class SwitchesTest {
    @TempDir
    lateinit var folder: File

    private val phone = FakePhone()
    private val before = phone.switches.toMap()
    private val service = MutableStateFlow<IPrivilegedService?>(phone)
    private val file by lazy { File(folder, "switches.json") }
    private val switches by lazy { Switches(file, service, Dispatchers.Unconfined) }

    @Test
    fun `all of them change, and return in the opposite order`() = runBlocking {
        val result = switches.turnOff(Switch.entries)
        assertEquals(Switch.entries.toSet(), result.turnedOff)
        assertTrue(Switch.entries.all { phone.switches[it.id] == if (it.asleep) 1 else 0 })
        val off = phone.events.map { it.substringBefore("=") }
        phone.events.clear()
        switches.giveBack()
        assertEquals(off.reversed(), phone.events.map { it.substringBefore("=") })
        assertEquals(before, phone.switches)
        assertFalse(switches.pending.first())
    }

    @Test
    fun `what was off stays off, and a battery saver that was on stays on`() = runBlocking {
        phone.switches["wifi"] = 0
        phone.switches["battery_saver"] = 1
        switches.turnOff(listOf(Switch.WIFI, Switch.BATTERY_SAVER))
        switches.giveBack()
        assertEquals(emptyList<String>(), phone.events)
    }

    @Test
    fun `each one is on the disk before it changes`() = runBlocking {
        phone.onSwitch = { assertTrue(phone.events.last().substringBefore("=") in file.readText()) }
        switches.turnOff(Switch.entries)
        assertEquals(Switch.entries.size, phone.events.size)
    }

    @Test
    fun `one that android does not change is undone and told`() = runBlocking {
        phone.stuckSwitches += "bluetooth"
        val result = switches.turnOff(listOf(Switch.BLUETOOTH, Switch.LOCATION))
        assertEquals(setOf(Switch.BLUETOOTH), result.refused)
        assertEquals(setOf(Switch.LOCATION), result.turnedOff)
        assertEquals(listOf("location"), switches.recorded())
    }

    @Test
    fun `one that is still on its way back is turned off again`() = runBlocking {
        switches.turnOff(listOf(Switch.WIFI))
        phone.events.clear()
        // It was asked to return, and Android still says that it is off.
        switches.turnOff(listOf(Switch.WIFI))
        assertEquals(listOf("wifi=0"), phone.events)
        switches.giveBack()
        assertEquals(before, phone.switches)
    }

    @Test
    fun `the ones to leave alone, and the ones the phone does not have, are not touched`() = runBlocking {
        phone.switches.remove("mobile_data")
        switches.turnOff(listOf(Switch.WIFI, Switch.MOBILE_DATA, Switch.LOCATION), leaveAlone = setOf(Switch.WIFI))
        assertEquals(listOf("location=0"), phone.events)
    }

    @Test
    fun `without an answer it stays on the disk until there is one`() = runBlocking {
        phone.onSwitch = { phone.answers = false }
        switches.turnOff(listOf(Switch.WIFI, Switch.LOCATION))
        assertEquals(listOf("wifi=0"), phone.events)
        switches.giveBack()
        service.value = null
        switches.giveBack()
        assertTrue(switches.pending.first())

        phone.onSwitch = {}
        phone.answers = true
        service.value = phone
        switches.giveBack()
        assertEquals(before, phone.switches)
        assertFalse(switches.pending.first())
    }

    @Test
    fun `one that does not return is tried again`() = runBlocking {
        switches.turnOff(listOf(Switch.WIFI, Switch.LOCATION))
        phone.stuckSwitches += "location"
        switches.giveBack()
        assertEquals(1, phone.switches["wifi"])
        assertEquals(listOf("location"), switches.recorded())
        phone.stuckSwitches.clear()
        switches.confirm()
        assertEquals(before, phone.switches)
    }

    @Test
    fun `after the app was closed in the middle, the sequence goes on and everything returns`() = runBlocking {
        file.writeText("""{"version":1,"changed":["wifi","bluetooth"]}""")
        // The bluetooth was written and not changed yet.
        phone.switches["wifi"] = 0
        val result = switches.turnOff(listOf(Switch.WIFI, Switch.BLUETOOTH))
        assertEquals(setOf(Switch.WIFI, Switch.BLUETOOTH), result.turnedOff)
        switches.giveBack()
        assertEquals(before, phone.switches)
    }

    @Test
    fun `a switch that android does not know yet, as after a restart, is not forgotten`() = runBlocking {
        switches.turnOff(listOf(Switch.WIFI))
        phone.switches.remove("wifi")
        switches.giveBack()
        assertTrue(switches.pending.first())
        phone.switches["wifi"] = 0
        switches.giveBack()
        assertEquals(before, phone.switches)
    }

    @Test
    fun `what someone turned on in the meantime is not changed again`() = runBlocking {
        switches.turnOff(listOf(Switch.WIFI))
        phone.switches["wifi"] = 1
        phone.events.clear()
        switches.giveBack()
        assertEquals(emptyList<String>(), phone.events)
        assertFalse(switches.pending.first())
    }

    @Test
    fun `a damaged record starts empty, with a copy`() = runBlocking {
        file.writeText("{")
        assertFalse(switches.pending.first())
        assertEquals("{", File(folder, "switches.json.damaged").readText())
    }

    private fun Switches.recorded() = Switch.entries.map { it.id }.filter { it in file.readText() }
}
