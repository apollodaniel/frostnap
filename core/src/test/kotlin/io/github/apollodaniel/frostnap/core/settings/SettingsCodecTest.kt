package io.github.apollodaniel.frostnap.core.settings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class SettingsCodecTest {
    @Test
    fun `what is written is read back`() {
        val settings = Settings(theme = ThemeMode.DARK, dynamicColor = false)
        assertEquals(settings, SettingsCodec.decode(SettingsCodec.encode(settings)))
    }

    @Test
    fun `the format of version 1 stays readable`() {
        val file = """{"version":1,"theme":"dark","dynamicColor":false}"""
        assertEquals(Settings(theme = ThemeMode.DARK, dynamicColor = false), SettingsCodec.decode(file))
        assertEquals(file, SettingsCodec.encode(Settings(theme = ThemeMode.DARK, dynamicColor = false)))
    }

    @Test
    fun `missing fields take the default`() {
        assertEquals(Settings(), SettingsCodec.decode("{}"))
    }

    @Test
    fun `fields and values from a newer version are ignored`() {
        assertEquals(Settings(dynamicColor = false), SettingsCodec.decode("""{"theme":"sepia","dynamicColor":false,"new":[1]}"""))
    }

    @Test
    fun `a broken file is reported as such`() {
        listOf("", "{", "[]", "not json").forEach {
            assertThrows(CorruptSettingsException::class.java, { SettingsCodec.decode(it) }, it)
        }
    }
}
