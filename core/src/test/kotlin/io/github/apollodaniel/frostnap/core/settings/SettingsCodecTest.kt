package io.github.apollodaniel.frostnap.core.settings

import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.profiles.ProfileColor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SettingsCodecTest {
    @Test
    fun `what is written is read back`() {
        val profile =
            Profile("1", "Work", ProfileColor.GREEN, FreezeMode.DISABLE, setOf("a.b"), onChargerConnected = true, belowBattery = 20)
        val settings = Settings(theme = ThemeMode.DARK, dynamicColor = false, profiles = listOf(profile), tileProfile = "1")
        assertEquals(settings, SettingsCodec.decode(SettingsCodec.encode(settings)))
    }

    @Test
    fun `the format of version 1 stays readable`() {
        val file = """{"version":1,"theme":"dark","dynamicColor":false}"""
        assertEquals(Settings(theme = ThemeMode.DARK, dynamicColor = false), SettingsCodec.decode(file))
    }

    @Test
    fun `a profile with a color of a newer version keeps the rest`() {
        val file = """{"profiles":[{"id":"1","name":"Work","color":"gold","apps":["a.b"],"new":true}]}"""
        assertEquals(listOf(Profile("1", "Work", apps = setOf("a.b"))), SettingsCodec.decode(file).profiles)
    }

    @Test
    fun `the access is shizuku until another is chosen`() {
        assertEquals(AccessKind.SHIZUKU, SettingsCodec.decode("""{"version":1}""").access)
        assertEquals(AccessKind.SHIZUKU, SettingsCodec.decode("""{"access":"magic"}""").access)
        AccessKind.entries.forEach { assertEquals(it, SettingsCodec.decode(SettingsCodec.encode(Settings(access = it))).access) }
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
    fun `the service runs for the screen and for the power`() {
        fun needs(settings: Settings) = listOf(settings.watchesScreen, settings.watchesPower, settings.needsService)

        fun needs(profile: Profile) = needs(Settings(profiles = listOf(profile)))
        val profile = Profile("1", "Work")
        assertEquals(listOf(false, false, false), needs(profile))
        assertEquals(listOf(true, false, true), needs(Settings(doze = true)))
        assertEquals(listOf(true, false, true), needs(profile.copy(onScreenOff = true)))
        assertEquals(listOf(false, true, true), needs(profile.copy(onChargerConnected = true)))
        assertEquals(listOf(false, true, true), needs(profile.copy(onChargerDisconnected = true)))
        assertEquals(listOf(false, true, true), needs(profile.copy(belowBattery = 20)))
    }

    @Test
    fun `a profile adds to what happens with the screen off`() {
        val night = Profile("1", "Night", onScreenOff = true, doze = true, turnOff = setOf("wifi", "sensors"))
        val settings = Settings(profiles = listOf(night), turnOff = setOf("bluetooth"))
        assertTrue(settings.forcesDoze)
        assertEquals(setOf("bluetooth", "wifi", "sensors"), settings.turnsOff)
        assertEquals(settings, SettingsCodec.decode(SettingsCodec.encode(settings)))

        // Without the screen, and with an access that only freezes, it counts for nothing.
        for (other in listOf(settings.copy(profiles = listOf(night.copy(onScreenOff = false))), settings.copy(access = AccessKind.OWNER))) {
            assertFalse(other.forcesDoze)
            assertEquals(if (other.changesSystem) setOf("bluetooth") else emptySet(), other.turnsOff)
        }
    }

    @Test
    fun `a broken file is reported as such`() {
        listOf("", "{", "[]", "not json").forEach {
            assertThrows(CorruptSettingsException::class.java, { SettingsCodec.decode(it) }, it)
        }
    }
}
