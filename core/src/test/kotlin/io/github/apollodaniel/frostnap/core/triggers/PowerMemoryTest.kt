package io.github.apollodaniel.frostnap.core.triggers

import io.github.apollodaniel.frostnap.core.profiles.Profile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class PowerMemoryTest {
    private val connected = Profile("in", "In", onChargerConnected = true)
    private val disconnected = Profile("out", "Out", onChargerDisconnected = true)
    private val low = Profile("low", "Low", belowBattery = 20)
    private val all = listOf(connected, disconnected, low, Profile("none", "None"))

    private var memory = PowerMemory()

    /** The identifiers of the profiles that start. */
    private fun read(charging: Boolean, level: Int, profiles: List<Profile> = all): List<String> {
        // Through the disk each time, as when the app is closed between two readings.
        val change = PowerMemoryCodec.decode(PowerMemoryCodec.encode(memory)).next(PowerReading(charging, level), profiles)
        memory = change.memory
        return change.fired.map { it.id }
    }

    /** What starts at each level, without the charger. */
    private fun levels(vararg levels: Int, profiles: List<Profile> = all) = levels.filter { read(false, it, profiles).isNotEmpty() }

    @Test
    fun `the first reading is where it starts`() {
        assertEquals(emptyList<String>(), read(charging = true, level = 5))
        assertEquals(PowerReading(true, 5), memory.last)
    }

    @Test
    fun `the charger starts a profile once for each change`() {
        read(false, 50)
        assertEquals(listOf("in"), read(true, 50))
        assertEquals(emptyList<String>(), read(true, 50))
        assertEquals(emptyList<String>(), read(true, 51))
        assertEquals(listOf("out"), read(false, 51))
        assertEquals(emptyList<String>(), read(false, 50))
        assertEquals(listOf("in"), read(true, 50))
    }

    @Test
    fun `the battery starts a profile only when it crosses the limit`() {
        assertEquals(listOf(19), levels(50, 21, 20, 19, 18, 5))
    }

    @Test
    fun `the battery fires again only after it was above the limit`() {
        assertEquals(listOf(19), levels(21, 19, 20, 19, 20, 20, 18))
        assertEquals(listOf(19), levels(21, 20, 19))
    }

    @Test
    fun `a battery that was already low has to go above the limit first`() {
        assertEquals(listOf(10), levels(15, 20, 19, 21, 10))
    }

    @Test
    fun `a large fall fires every limit it crosses`() {
        val limits = listOf(low, Profile("half", "Half", belowBattery = 50), Profile("few", "Few", belowBattery = 10))
        read(false, 80, limits)
        assertEquals(listOf("low", "half"), read(false, 15, limits))
    }

    @Test
    fun `one change fires a profile once, even for two reasons`() {
        val both = listOf(Profile("both", "Both", onChargerDisconnected = true, belowBattery = 20))
        read(true, 20, both)
        assertEquals(listOf("both"), read(false, 19, both))
    }

    @Test
    fun `a limit that changes is not a change of the battery`() {
        read(false, 30)
        read(false, 15)
        // Raised above the battery: it did not fall.
        assertEquals(emptyList<String>(), read(false, 14, listOf(low.copy(belowBattery = 50))))
        // Lowered under it: the old limit does not count anymore.
        assertEquals(listOf("low"), read(false, 9, listOf(low.copy(belowBattery = 10))))
    }

    @Test
    fun `what a newer version wrote is ignored, and a broken file is reported`() {
        assertEquals(PowerMemory(), PowerMemoryCodec.decode("""{"new":1}"""))
        assertThrows(CorruptPowerException::class.java) { PowerMemoryCodec.decode("{") }
    }
}
