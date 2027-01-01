package io.github.apollodaniel.frostnap.screen

import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.screen.DozeOutcome
import io.github.apollodaniel.frostnap.core.screen.ScreenOffRun
import io.github.apollodaniel.frostnap.core.screen.SkipReason
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.freeze.CHAT
import io.github.apollodaniel.frostnap.freeze.FakePhone
import io.github.apollodaniel.frostnap.freeze.Freezer
import io.github.apollodaniel.frostnap.freeze.GAME
import io.github.apollodaniel.frostnap.freeze.MAIL
import io.github.apollodaniel.frostnap.freeze.RecordStore
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.settings.SettingsStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ScreenOffTest {
    @TempDir
    lateinit var folder: File

    private val phone = FakePhone()
    private val screen = object : Phone {
        var on = false
        var charging = false

        override fun isScreenOn() = on

        override fun isCharging() = charging
    }
    private var time = 100L
    private val service = MutableStateFlow<IPrivilegedService?>(phone)
    private val settings by lazy { SettingsStore(File(folder, "settings.json")) }
    private val history by lazy { HistoryStore(File(folder, "history.json")) }
    private val freezer by lazy {
        Freezer(RecordStore(File(folder, "frozen.json")), settings, service, phone::read, now = { 7 }, io = Dispatchers.Unconfined)
    }
    private val screenOff by lazy { ScreenOff(settings, freezer, history, service, screen, now = { time++ }, io = Dispatchers.Unconfined) }

    private val games = Profile("1", "Games", apps = setOf(GAME, CHAT), onScreenOff = true)

    private suspend fun choose(vararg profiles: Profile, doze: Boolean = true, delay: Int = 0) =
        settings.update { Settings(profiles = profiles.toList(), doze = doze, screenOffDelay = delay) }

    private suspend fun runs() = history.history.first().runs

    private fun turnOn() {
        screen.on = true
        screenOff.interrupt()
    }

    @Test
    fun `it freezes first and enters doze after`() = runBlocking {
        choose(games, Profile("2", "Mail", apps = setOf(MAIL)))
        screenOff.turnedOff()
        assertEquals(listOf("freeze", "doze"), phone.events)
        assertEquals(setOf(GAME, CHAT), phone.frozen())
        assertEquals(listOf(ScreenOffRun(100, frozen = setOf(GAME, CHAT), doze = DozeOutcome.ENTERED, dozeSince = 101)), runs())

        turnOn()
        screenOff.turnedOn()
        assertEquals("awake", phone.events.last())
        assertEquals(1L, runs().single().dozeTime)
        assertEquals(setOf(GAME, CHAT), phone.frozen())
    }

    @Test
    fun `a profile that asks for it is unfrozen with the screen`() = runBlocking {
        choose(games.copy(untilScreenOn = true), Profile("2", "Mail", apps = setOf(MAIL), onScreenOff = true), doze = false)
        screenOff.turnedOff()
        assertEquals(setOf(GAME, CHAT, MAIL), phone.frozen())
        turnOn()
        screenOff.turnedOn()
        assertEquals(setOf(MAIL), phone.frozen())
        assertFalse("awake" in phone.events)
    }

    @Test
    fun `apps in use are left alone, and the history says why`() = runBlocking {
        phone.inUse = mapOf(GAME to "PLAYING", MAIL to "IN_USE")
        phone.refusals[CHAT] = FreezeResult.PROTECTED
        choose(games)
        screenOff.turnedOff()
        assertEquals(emptySet<String>(), phone.frozen())
        val run = runs().single()
        assertEquals(mapOf(GAME to SkipReason.PLAYING), run.skipped)
        assertEquals(mapOf(CHAT to "PROTECTED"), run.failed)
        assertEquals(DozeOutcome.ENTERED, run.doze)
    }

    @Test
    fun `the screen turning on while apps are frozen stops before doze`() = runBlocking {
        choose(games)
        phone.onFreeze = ::turnOn
        screenOff.turnedOff()
        screenOff.turnedOn()
        assertEquals(listOf("freeze"), phone.events)
        assertEquals(DozeOutcome.INTERRUPTED, runs().single().doze)
    }

    @Test
    fun `the screen turning on while doze starts ends it`() = runBlocking {
        choose()
        phone.onDoze = ::turnOn
        screenOff.turnedOff()
        assertTrue(runs().single().isOpen)
        screenOff.turnedOn()
        assertEquals(listOf("doze", "awake"), phone.events)
        assertEquals(DozeOutcome.INTERRUPTED, runs().single().doze)
        assertFalse(runs().single().isOpen)
    }

    @Test
    fun `doze is on the disk before android is asked`() = runBlocking {
        choose()
        phone.onDoze = { runBlocking { assertEquals(DozeOutcome.ASKED, runs().single().doze) } }
        screenOff.turnedOff()
        assertEquals(DozeOutcome.ENTERED, runs().single().doze)
    }

    @Test
    fun `doze is ended when shizuku comes back`() = runBlocking {
        choose()
        screenOff.turnedOff()
        service.value = null
        turnOn()
        screenOff.turnedOn()
        assertTrue(runs().single().isOpen)
        service.value = phone
        screenOff.turnedOn()
        assertEquals("awake", phone.events.last())
        assertFalse(runs().single().isOpen)
    }

    @Test
    fun `turning on during the delay does nothing at all`() = runBlocking {
        choose(games, delay = 60)
        launch {
            delay(50)
            // Off again right after. What counts is that it was on.
            screenOff.interrupt()
        }
        screenOff.turnedOff()
        assertEquals(emptyList<String>(), phone.events)
        assertEquals(emptyList<ScreenOffRun>(), runs())
    }

    @Test
    fun `without access it only says so`() = runBlocking {
        choose(games)
        service.value = null
        screenOff.turnedOff()
        assertEquals(listOf(ScreenOffRun(100, noAccess = true)), runs())
    }

    @Test
    fun `without knowing what is in use nothing is frozen`() = runBlocking {
        choose(games)
        phone.inUse = null
        screenOff.turnedOff()
        assertEquals(emptyList<String>(), phone.events)
        assertTrue(runs().single().noAccess)
    }

    @Test
    fun `with the charger there is no doze, and a refusal is told`() = runBlocking {
        choose(games)
        screen.charging = true
        screenOff.turnedOff()
        assertEquals(listOf("freeze"), phone.events)
        assertEquals(DozeOutcome.CHARGING, runs().first().doze)

        screen.charging = false
        phone.afterDoze = "ACTIVE"
        screenOff.turnedOff()
        assertEquals(DozeOutcome.FAILED, runs().first().doze)
    }

    @Test
    fun `nothing chosen leaves no trace`() = runBlocking {
        choose(games.copy(onScreenOff = false), doze = false)
        screenOff.turnedOff()
        screenOff.turnedOn()
        assertEquals(emptyList<String>(), phone.events)
        assertEquals(emptyList<ScreenOffRun>(), runs())
    }

    @Test
    fun `doze comes back when the phone is moved, but not in a maintenance moment`() = runBlocking {
        choose()
        screenOff.turnedOff()
        phone.events.clear()
        phone.doze = "IDLE_MAINTENANCE"
        screenOff.woke()
        assertEquals(emptyList<String>(), phone.events)
        phone.doze = "INACTIVE"
        screenOff.woke()
        assertEquals(listOf("doze"), phone.events)
        phone.doze = "INACTIVE"
        turnOn()
        screenOff.woke()
        assertEquals(listOf("doze"), phone.events)
    }
}
