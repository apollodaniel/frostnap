package io.github.apollodaniel.frostnap.core.screen

import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.core.settings.SettingsCodec
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SwitchTest {
    @Test
    fun `what was changed last returns first`() {
        val record = SwitchRecord().with(Switch.WIFI).with(Switch.SENSORS).with(Switch.BATTERY_SAVER)
        assertEquals(listOf(Switch.BATTERY_SAVER, Switch.SENSORS, Switch.WIFI), record.toGiveBack)
        assertEquals(listOf(Switch.BATTERY_SAVER, Switch.WIFI), record.without(Switch.SENSORS).toGiveBack)
    }

    @Test
    fun `a switch is written once`() {
        assertEquals(listOf("wifi"), SwitchRecord().with(Switch.WIFI).with(Switch.WIFI).changed)
    }

    @Test
    fun `the record survives the disk, and a name from a newer version is skipped`() {
        val record = SwitchRecord().with(Switch.WIFI).with(Switch.LOCATION)
        assertEquals(record, SwitchRecordCodec.decode(SwitchRecordCodec.encode(record)))
        val newer = SwitchRecordCodec.decode("""{"version":2,"changed":["wifi","nfc"],"more":1}""")
        assertEquals(listOf(Switch.WIFI), newer.toGiveBack)
    }

    @Test
    fun `a damaged record is told apart`() {
        assertThrows(CorruptSwitchesException::class.java) { SwitchRecordCodec.decode("{") }
    }

    @Test
    fun `the choices are off by default, keep their order and need the screen to be watched`() {
        val settings = SettingsCodec.decode("""{"version":1}""")
        assertEquals(emptySet<String>(), settings.turnOff)
        assertFalse(settings.watchesScreen)
        assertTrue(Settings(turnOff = setOf("wifi")).watchesScreen)
        assertEquals(listOf(Switch.WIFI, Switch.SENSORS), Switch.of(setOf("sensors", "nfc", "wifi")))
    }

    @Test
    fun `only the battery saver rests turned on`() {
        assertEquals(listOf(Switch.BATTERY_SAVER), Switch.entries.filter { it.asleep })
    }

    @Test
    fun `what was turned off is worth a line in the history`() {
        assertFalse(ScreenOffRun(1, turnedOff = setOf("wifi")).isEmpty)
        assertFalse(ScreenOffRun(1, notTurnedOff = setOf("wifi")).isEmpty)
    }
}
