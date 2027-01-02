package io.github.apollodaniel.frostnap.triggers

import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.access.Privilege
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.core.triggers.PowerReading
import io.github.apollodaniel.frostnap.freeze.CHAT
import io.github.apollodaniel.frostnap.freeze.FakePhone
import io.github.apollodaniel.frostnap.freeze.Freezer
import io.github.apollodaniel.frostnap.freeze.GAME
import io.github.apollodaniel.frostnap.freeze.MAIL
import io.github.apollodaniel.frostnap.freeze.RecordStore
import io.github.apollodaniel.frostnap.settings.SettingsStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class PowerTriggersTest {
    @TempDir
    lateinit var folder: File

    private val phone = FakePhone()
    private var access: AccessState = AccessState.Ready(Privilege.ADB)
    private val settings by lazy { SettingsStore(File(folder, "settings.json")) }
    private val freezer by lazy {
        Freezer(RecordStore(File(folder, "frozen.json")), settings, MutableStateFlow(phone), phone::read, io = Dispatchers.Unconfined)
    }
    private val triggers by lazy { PowerTriggers(settings, freezer, PowerStore(File(folder, "power.json"))) { access } }

    private val charging = Profile("1", "Games", apps = setOf(GAME, CHAT), onChargerConnected = true)
    private val low = Profile("2", "Mail", apps = setOf(MAIL), belowBattery = 20)

    private fun test(action: suspend () -> Unit) = runBlocking {
        settings.update { Settings(profiles = listOf(charging, low)) }
        triggers.read(PowerReading(charging = false, level = 50))
        action()
    }

    @Test
    fun `each change freezes the profile that waits for it, once`() = test {
        assertEquals(emptySet<String>(), phone.frozen())
        triggers.read(PowerReading(true, 50))
        assertEquals(setOf(GAME, CHAT), phone.frozen())
        freezer.unfreezeProfile("1")
        triggers.read(PowerReading(true, 49))
        assertEquals(emptySet<String>(), phone.frozen())
        triggers.read(PowerReading(true, 19))
        assertEquals(setOf(MAIL), phone.frozen())
    }

    @Test
    fun `the one that starts takes the place of the one before, and the first of two wins`() = test {
        settings.update { Settings(profiles = listOf(low, charging, charging.copy(id = "3", apps = setOf(MAIL)))) }
        freezer.choose("2")
        triggers.read(PowerReading(true, 50))
        assertEquals(setOf("1"), freezer.active())
        assertEquals(setOf(GAME, CHAT), phone.frozen())
    }

    @Test
    fun `apps in use are left alone`() = test {
        phone.inUse = mapOf(GAME to "IN_USE")
        triggers.read(PowerReading(true, 50))
        assertEquals(setOf(CHAT), phone.frozen())
    }

    @Test
    fun `when nobody knows what is in use, nothing is frozen`() = test {
        phone.inUse = null
        triggers.read(PowerReading(true, 50))
        assertEquals(emptySet<String>(), phone.frozen())
        assertEquals(emptySet<String>(), freezer.active())
    }

    @Test
    fun `a change without access is not repeated when it comes back`() = test {
        access = AccessState.NotRunning
        triggers.read(PowerReading(true, 50))
        access = AccessState.Ready(Privilege.ADB)
        triggers.read(PowerReading(true, 50))
        assertEquals(emptySet<String>(), phone.frozen())
    }

    @Test
    fun `what happened while nobody listened does not count`() = test {
        triggers.forget()
        triggers.read(PowerReading(true, 10))
        assertEquals(emptySet<String>(), phone.frozen())
    }
}
