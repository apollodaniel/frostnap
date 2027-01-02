package io.github.apollodaniel.frostnap.screen

import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.screen.DozeOutcome
import io.github.apollodaniel.frostnap.core.screen.HoldReason
import io.github.apollodaniel.frostnap.core.screen.PhoneUse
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
        var use = PhoneUse()

        override fun isScreenOn() = on

        override fun isCharging() = charging

        override fun use() = use.copy(charging = charging)
    }
    private var time = 100L
    private val service = MutableStateFlow<IPrivilegedService?>(phone)
    private val settings by lazy { SettingsStore(File(folder, "settings.json")) }
    private val history by lazy { HistoryStore(File(folder, "history.json")) }
    private val freezer by lazy {
        Freezer(RecordStore(File(folder, "frozen.json")), settings, service, phone::read, now = { 7 }, io = Dispatchers.Unconfined)
    }
    private val switches by lazy { Switches(File(folder, "switches.json"), service, Dispatchers.Unconfined) }
    private val work = object : DozeWork {
        override suspend fun start() {
            phone.events += "work"
        }

        override suspend fun end() {
            phone.events += "workEnded"
        }
    }
    private var inDoze = emptyList<DozeWork>()
    private val screenOff by lazy {
        ScreenOff(settings, freezer, history, service, screen, switches, inDoze, now = { time++ }, io = Dispatchers.Unconfined)
    }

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
        assertFalse(runs().single().isOpen)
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
    fun `a profile that saves battery does all of it, and the screen undoes it`() = runBlocking {
        choose(games.copy(untilScreenOn = true, doze = true, turnOff = setOf("wifi", "sensors")), doze = false)
        screenOff.turnedOff()
        assertEquals(setOf(GAME, CHAT), phone.frozen())
        val run = runs().single()
        assertEquals(DozeOutcome.ENTERED, run.doze)
        assertEquals(setOf("wifi", "sensors"), run.turnedOff)
        turnOn()
        screenOff.turnedOn()
        assertEquals(emptySet<String>(), phone.frozen())
        assertTrue("awake" in phone.events)
        assertFalse(switches.pending.first())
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
        assertEquals(listOf("doze"), phone.events)
        assertEquals(emptySet<String>(), phone.frozen())
        assertTrue(runs().single().useUnknown)
    }

    @Test
    fun `with the charger there is no doze, and a refusal is told`() = runBlocking {
        choose(games)
        screen.charging = true
        screenOff.turnedOff()
        assertEquals(listOf("freeze"), phone.events)
        assertEquals(DozeOutcome.CHARGING, runs().first().doze)

        turnOn()
        screenOff.turnedOn()
        screen.on = false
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
    fun `doze comes back after the phone is moved, and only the time in it counts`() = runBlocking {
        choose()
        screenOff.turnedOff()
        phone.events.clear()
        phone.doze = "IDLE_MAINTENANCE"
        assertFalse(screenOff.woke())
        assertEquals(101L, runs().single().dozeSince)

        phone.doze = "INACTIVE"
        time = 200
        assertTrue(screenOff.woke())
        assertEquals(99L, runs().single().dozeTime)
        time = 500
        assertFalse(screenOff.again())
        assertEquals(listOf("doze"), phone.events)
        time = 510
        turnOn()
        screenOff.turnedOn()
        assertEquals(109L, runs().single().dozeTime)
        assertFalse(screenOff.again())
    }

    @Test
    fun `a phone that moves in the very moment of doze gets another try`() = runBlocking {
        choose()
        phone.afterDoze = "INACTIVE"
        assertTrue(screenOff.turnedOff())
        assertEquals(DozeOutcome.FAILED, runs().single().doze)
        phone.afterDoze = "IDLE"
        assertFalse(screenOff.again())
        assertEquals(DozeOutcome.ENTERED, runs().single().doze)
        turnOn()
        screenOff.turnedOn()
        assertEquals("awake", phone.events.last())
    }

    @Test
    fun `nothing happens while the apps are being updated, and all of it after`() = runBlocking {
        choose(games)
        freezer.openWindow()
        assertFalse(screenOff.turnedOff())
        assertEquals(emptyList<String>(), phone.events)
        freezer.closeWindow()
        screenOff.turnedOff()
        assertEquals(listOf("freeze", "doze"), phone.events)
    }

    @Test
    fun `it tries again while the phone moves, and not while it charges`() = runBlocking {
        choose()
        screenOff.turnedOff()
        phone.doze = "INACTIVE"
        assertTrue(screenOff.woke())
        phone.afterDoze = "INACTIVE"
        assertTrue(screenOff.again())
        screen.charging = true
        phone.events.clear()
        assertFalse(screenOff.again())
        assertEquals(emptyList<String>(), phone.events)
    }

    @Test
    fun `a profile frozen by hand stays frozen when the screen turns on`() = runBlocking {
        choose(games.copy(untilScreenOn = true), doze = false)
        freezer.freezeProfile(games.id)
        screenOff.turnedOn()
        assertEquals(setOf(GAME, CHAT), phone.frozen())
        screenOff.turnedOff()
        turnOn()
        screenOff.turnedOn()
        assertEquals(setOf(GAME, CHAT), phone.frozen())
    }

    @Test
    fun `a profile of the screen is added to the chosen one, and only that one is left after it`() = runBlocking {
        choose(games.copy(untilScreenOn = true), doze = false)
        freezer.saveProfile(Profile("work", "Work", apps = setOf(MAIL)))
        freezer.choose("work")
        screenOff.turnedOff()
        assertEquals(setOf(GAME, CHAT, MAIL), phone.frozen())
        turnOn()
        screenOff.turnedOn()
        assertEquals(setOf(MAIL), phone.frozen())
        assertEquals(setOf("work"), freezer.active())
    }

    @Test
    fun `a profile of the screen that was chosen in the meantime stays`() = runBlocking {
        choose(games.copy(untilScreenOn = true), doze = false)
        screenOff.turnedOff()
        freezer.choose(games.id)
        turnOn()
        screenOff.turnedOn()
        assertEquals(setOf(GAME, CHAT), phone.frozen())
    }

    @Test
    fun `it goes on when shizuku comes back with the screen off, and only once`() = runBlocking {
        choose(games)
        service.value = null
        screenOff.turnedOff()
        service.value = phone
        repeat(2) { screenOff.turnedOff() }
        assertEquals(listOf("freeze", "doze"), phone.events)
        assertWaited()
    }

    /** Shizuku stops, also for a call that is being answered. */
    private fun stopShizuku() {
        phone.answers = false
        service.value = null
    }

    private fun startShizuku() {
        phone.answers = true
        service.value = phone
    }

    /** One line in the history for one time that the screen turned off, with all of it done in the end. */
    private suspend fun assertWaited() {
        val run = runs().single()
        assertEquals(setOf(HoldReason.ACCESS), run.held)
        assertFalse(run.noAccess)
        assertFalse(run.useUnknown)
        assertEquals(emptyMap<String, String>(), run.failed)
        assertEquals(DozeOutcome.ENTERED, run.doze)
        assertTrue(run.isOpen)
        assertEquals(setOf(GAME, CHAT), run.frozen)
        assertEquals(setOf(GAME, CHAT), phone.frozen())
    }

    /** The work begins, [stop] ends Shizuku somewhere in it, and after that nothing more is said to have been tried. */
    private suspend fun goesOnAfter(stop: (() -> Unit) -> Unit) {
        settings.update { Settings(profiles = listOf(games), doze = true, turnOff = setOf("wifi"), screenOffDelay = 0) }
        var stopped = false
        stop {
            if (!stopped) stopShizuku()
            stopped = true
        }
        assertFalse(screenOff.turnedOff())
        assertTrue(screenOff.waitsForAccess)
        val cut = runs().single()
        assertTrue(cut.noAccess)
        assertTrue(cut.isOpen)
        assertTrue(cut.doze == DozeOutcome.OFF || cut.doze == DozeOutcome.ASKED)

        startShizuku()
        // Whoever waited once does not wait again.
        settings.update { it.copy(screenOffDelay = 600) }
        repeat(2) { screenOff.turnedOff() }
        assertFalse(screenOff.waitsForAccess)
        assertWaited()
        assertEquals(setOf("wifi"), runs().single().turnedOff)
        turnOn()
        screenOff.turnedOn()
        assertEquals(1, phone.switches["wifi"])
        assertFalse(switches.pending.first())
        assertFalse(runs().single().isOpen)
    }

    @Test
    fun `it goes on when shizuku stops while it looks for the apps in use`() = runBlocking { goesOnAfter { phone.onInUse = it } }

    @Test
    fun `it goes on when shizuku stops before the apps are frozen`() = runBlocking { goesOnAfter { phone.onFreeze = it } }

    @Test
    fun `it goes on when shizuku stops after the apps were frozen, without an answer`() = runBlocking {
        goesOnAfter { stop ->
            phone.afterFreeze = {
                stop()
                check(phone.answers) { "Shizuku stopped" }
            }
        }
    }

    @Test
    fun `it goes on when shizuku stops between two switches`() = runBlocking { goesOnAfter { phone.onSwitch = it } }

    @Test
    fun `it goes on when shizuku stops while doze starts`() = runBlocking { goesOnAfter { phone.onDoze = it } }

    @Test
    fun `it goes on also when the notice that shizuku stopped comes late`() = runBlocking {
        choose(games)
        phone.answers = false
        screenOff.turnedOff()
        assertTrue(screenOff.waitsForAccess)
        service.value = null
        startShizuku()
        screenOff.turnedOff()
        assertWaited()
    }

    @Test
    fun `the screen turning on while shizuku is gone ends the wait`() = runBlocking {
        choose(games)
        phone.onInUse = ::stopShizuku
        screenOff.turnedOff()
        turnOn()
        screenOff.turnedOn()
        phone.onInUse = {}
        startShizuku()
        screenOff.turnedOn()
        assertFalse(screenOff.waitsForAccess)
        assertFalse(screenOff.turnedOff())
        assertEquals(emptyList<String>(), phone.events)
        assertFalse(runs().single().isOpen)
        assertTrue(runs().single().noAccess)
    }

    @Test
    fun `what is unfrozen with the screen is finished when shizuku stops in the middle`() = runBlocking {
        choose(games.copy(untilScreenOn = true))
        screenOff.turnedOff()
        turnOn()
        phone.onUnfreeze = ::stopShizuku
        screenOff.turnedOn()
        assertTrue(runs().single().isOpen)
        assertEquals(setOf(GAME, CHAT), phone.frozen())
        phone.onUnfreeze = {}
        startShizuku()
        screenOff.turnedOn()
        assertEquals(emptySet<String>(), phone.frozen())
        assertEquals(emptySet<String>(), freezer.active())
        assertFalse(runs().single().isOpen)
    }

    @Test
    fun `doze is tried again as soon as shizuku is back, and not minutes later`() = runBlocking {
        choose()
        phone.afterDoze = "ACTIVE"
        assertTrue(screenOff.turnedOff())
        phone.afterDoze = "IDLE"
        phone.onDoze = ::stopShizuku
        assertFalse(screenOff.again())
        phone.onDoze = {}
        startShizuku()
        screenOff.turnedOff()
        assertEquals(DozeOutcome.ENTERED, runs().single().doze)
    }

    @Test
    fun `doze that android refused is tried again when shizuku comes back later`() = runBlocking {
        choose(games)
        phone.afterDoze = "ACTIVE"
        assertTrue(screenOff.turnedOff())
        stopShizuku()
        startShizuku()
        // The wait of the service is over with this event, so another one has to begin.
        assertTrue(screenOff.turnedOff())
        phone.afterDoze = "IDLE"
        assertFalse(screenOff.turnedOff())
        assertEquals(DozeOutcome.ENTERED, runs().single().doze)
        assertEquals(1, phone.freezes)
    }

    @Test
    fun `a step that always ends shizuku is not repeated forever`() = runBlocking {
        settings.update { Settings(profiles = listOf(games), doze = true, turnOff = setOf("wifi")) }
        phone.onSwitch = {
            phone.switches["wifi"] = 1
            stopShizuku()
        }
        repeat(20) {
            startShizuku()
            screenOff.turnedOff()
        }
        assertEquals(4, phone.events.count { it == "wifi=0" })
        assertFalse(screenOff.waitsForAccess)
        phone.onSwitch = {}
        startShizuku()
        turnOn()
        screenOff.turnedOn()
        assertEquals(1, phone.switches["wifi"])

        // The next time begins again.
        screen.on = false
        screenOff.turnedOff()
        assertEquals(DozeOutcome.ENTERED, runs().first().doze)
    }

    @Test
    fun `doze that always ends shizuku is not repeated forever`() = runBlocking {
        choose()
        phone.afterDoze = "ACTIVE"
        screenOff.turnedOff()
        phone.onDoze = ::stopShizuku
        repeat(20) {
            startShizuku()
            screenOff.turnedOff()
        }
        assertEquals(5, phone.events.count { it == "doze" })
    }

    @Test
    fun `doze without an answer is ended also when the screen turns on before it is asked for again`() = runBlocking {
        choose(games)
        phone.onDoze = ::stopShizuku
        screenOff.turnedOff()
        phone.onDoze = {}
        startShizuku()
        phone.onInUse = ::turnOn
        screenOff.turnedOff()
        screenOff.turnedOn()
        assertEquals("awake", phone.events.last())
    }

    @Test
    fun `apps that froze without an answer are in the history also after a second loss`() = runBlocking {
        choose(games)
        phone.afterFreeze = {
            stopShizuku()
            error("Shizuku stopped")
        }
        screenOff.turnedOff()
        phone.afterFreeze = {}
        startShizuku()
        phone.onInUse = ::stopShizuku
        screenOff.turnedOff()
        // One reason is enough.
        assertTrue(runs().single().let { it.noAccess && !it.useUnknown })
        phone.onInUse = {}
        startShizuku()
        screenOff.turnedOff()
        assertWaited()
    }

    @Test
    fun `doze that ends while shizuku is gone is noticed when it is back`() = runBlocking {
        choose()
        screenOff.turnedOff()
        phone.doze = "INACTIVE"
        stopShizuku()
        assertFalse(screenOff.woke())
        startShizuku()
        assertTrue(screenOff.turnedOff())
        assertEquals(null, runs().single().dozeSince)
        screenOff.again()
        assertEquals("IDLE", phone.doze)
    }

    @Test
    fun `what could not be undone is undone the next time`() = runBlocking {
        choose(games.copy(untilScreenOn = true))
        screenOff.turnedOff()
        turnOn()
        service.value = null
        screenOff.turnedOn()
        screen.on = false
        service.value = phone
        screenOff.turnedOff()
        turnOn()
        screenOff.turnedOn()
        assertEquals(emptySet<String>(), phone.frozen())
        assertTrue(runs().none { it.isOpen })
    }

    @Test
    fun `after the app was closed, nobody knows how long doze was`() = runBlocking {
        choose(games.copy(untilScreenOn = true))
        screenOff.turnedOff()
        time = 9_000
        screen.on = true
        ScreenOff(settings, freezer, history, service, screen, switches, now = { time }, io = Dispatchers.Unconfined).turnedOn()
        assertEquals(0L, runs().single().dozeTime)
        assertFalse(runs().single().isOpen)
        assertEquals(emptySet<String>(), phone.frozen())
    }

    @Test
    fun `the screen turning on while it waits for its turn freezes nothing`() = runBlocking {
        choose(games)
        phone.onBefore = ::turnOn
        screenOff.turnedOff()
        assertEquals(emptyList<String>(), phone.events)
        assertEquals(emptySet<String>(), freezer.active())
        assertEquals(DozeOutcome.INTERRUPTED, runs().single().doze)
    }

    @Test
    fun `a call holds everything, which goes on after it without the delay`() = runBlocking {
        choose(games)
        screen.use = PhoneUse(inCall = true)
        assertFalse(screenOff.turnedOff())
        assertEquals(emptyList<String>(), phone.events)
        assertTrue(screenOff.isHeld)
        assertFalse(screenOff.canGoOn())
        // Shizuku may come back in the middle of the call.
        screenOff.turnedOff()
        assertEquals(emptyList<String>(), phone.events)

        settings.update { it.copy(screenOffDelay = 600) }
        screen.use = PhoneUse()
        assertTrue(screenOff.canGoOn())
        screenOff.turnedOff()
        assertEquals(listOf("freeze", "doze"), phone.events)
        assertFalse(screenOff.isHeld)
        val run = runs().single()
        assertEquals(setOf(HoldReason.CALL), run.held)
        assertEquals(DozeOutcome.ENTERED, run.doze)
    }

    @Test
    fun `a call that ends with the screen on brings nothing back`() = runBlocking {
        choose(games)
        screen.use = PhoneUse(inCall = true)
        screenOff.turnedOff()
        turnOn()
        screenOff.turnedOn()
        screen.use = PhoneUse()
        assertFalse(screenOff.isHeld)
        assertFalse(screenOff.canGoOn())
        assertEquals(listOf(ScreenOffRun(100, held = setOf(HoldReason.CALL), ended = 101)), runs())
        assertEquals(emptyList<String>(), phone.events)
    }

    @Test
    fun `a call that begins while apps are frozen holds doze`() = runBlocking {
        choose(games.copy(untilScreenOn = true))
        phone.onFreeze = { screen.use = PhoneUse(inCall = true) }
        assertFalse(screenOff.turnedOff())
        assertEquals(listOf("freeze"), phone.events)
        assertTrue(screenOff.isHeld)
        screen.use = PhoneUse()
        screenOff.turnedOff()
        assertEquals("doze", phone.events.last())
        val run = runs().single()
        assertEquals(setOf(GAME, CHAT), run.frozen)
        assertEquals(DozeOutcome.ENTERED, run.doze)
        turnOn()
        screenOff.turnedOn()
        assertEquals(emptySet<String>(), phone.frozen())
    }

    @Test
    fun `doze that ends because of a call comes back after it`() = runBlocking {
        choose(games)
        screenOff.turnedOff()
        phone.events.clear()
        phone.doze = "INACTIVE"
        screen.use = PhoneUse(inCall = true)
        assertFalse(screenOff.woke())
        assertFalse(screenOff.again())
        assertEquals(emptyList<String>(), phone.events)
        screen.use = PhoneUse()
        assertFalse(screenOff.turnedOff())
        assertEquals(listOf("doze"), phone.events)
        assertEquals(setOf(HoldReason.CALL), runs().single().held)
        assertTrue(runs().single().dozeSince != null)
    }

    @Test
    fun `music, a shared connection and the charger hold only when chosen`() = runBlocking {
        choose(games)
        settings.update { it.copy(waitForMusic = true, waitForSharing = true, waitForCharger = true) }
        screen.use = PhoneUse(playing = true, sharing = true)
        screen.charging = true
        screenOff.turnedOff()
        screen.use = PhoneUse(sharing = true)
        screenOff.turnedOff()
        screen.use = PhoneUse()
        screenOff.turnedOff()
        assertEquals(emptyList<String>(), phone.events)
        screen.charging = false
        screenOff.turnedOff()
        assertEquals(listOf("freeze", "doze"), phone.events)
        assertEquals(setOf(HoldReason.PLAYING, HoldReason.SHARING, HoldReason.CHARGING), runs().single().held)
    }

    @Test
    fun `by default, music and a shared connection do not hold`() = runBlocking {
        choose(games)
        screen.use = PhoneUse(playing = true, sharing = true)
        screenOff.turnedOff()
        assertEquals(listOf("freeze", "doze"), phone.events)
        assertEquals(emptySet<HoldReason>(), runs().single().held)
    }

    @Test
    fun `the open app can be frozen too, but not the one that plays`() = runBlocking {
        phone.inUse = mapOf(GAME to "IN_USE", CHAT to "PLAYING")
        choose(games)
        settings.update { it.copy(keepOpenApp = false) }
        screenOff.turnedOff()
        assertEquals(setOf(GAME), phone.frozen())
        assertEquals(mapOf(CHAT to SkipReason.PLAYING), runs().single().skipped)
    }

    @Test
    fun `a call that ends without shizuku goes on when it is back`() = runBlocking {
        choose(games)
        screen.use = PhoneUse(inCall = true)
        screenOff.turnedOff()
        screen.use = PhoneUse()
        service.value = null
        screenOff.turnedOff()
        assertFalse(screenOff.isHeld)
        assertTrue(runs().single().noAccess)
        service.value = phone
        screenOff.turnedOff()
        assertEquals(listOf("freeze", "doze"), phone.events)
    }

    @Test
    fun `switches turn off between the apps and doze, and return first`() = runBlocking {
        settings.update { Settings(profiles = listOf(games), doze = true, turnOff = setOf("wifi", "battery_saver")) }
        screenOff.turnedOff()
        assertEquals(listOf("freeze", "wifi=0", "battery_saver=1", "doze"), phone.events)
        assertEquals(setOf("wifi", "battery_saver"), runs().single().turnedOff)
        phone.events.clear()
        turnOn()
        screenOff.turnedOn()
        assertEquals(listOf("battery_saver=0", "wifi=1", "awake"), phone.events)
    }

    @Test
    fun `switches work without doze, and the charger leaves only the battery saver out`() = runBlocking {
        settings.update { Settings(turnOff = setOf("wifi", "battery_saver")) }
        screen.charging = true
        screenOff.turnedOff()
        assertEquals(listOf("wifi=0"), phone.events)
    }

    @Test
    fun `music and a shared connection keep the radios that they need`() = runBlocking {
        settings.update { Settings(turnOff = setOf("wifi", "bluetooth", "location")) }
        screen.use = PhoneUse(playing = true)
        screenOff.turnedOff()
        assertEquals(listOf("location=0"), phone.events)
    }

    @Test
    fun `the screen turning on between two switches stops the rest`() = runBlocking {
        settings.update { Settings(doze = true, turnOff = setOf("wifi", "bluetooth")) }
        phone.onSwitch = ::turnOn
        screenOff.turnedOff()
        phone.onSwitch = {}
        screenOff.turnedOn()
        assertEquals(listOf("wifi=0", "wifi=1"), phone.events)
        assertFalse(switches.pending.first())
    }

    @Test
    fun `no switch changes while the apps are being updated`() = runBlocking {
        settings.update { Settings(turnOff = setOf("wifi")) }
        freezer.openWindow()
        screenOff.turnedOff()
        assertEquals(emptyList<String>(), phone.events)
    }

    @Test
    fun `what lasts as long as doze starts before it, and ends with it`() = runBlocking {
        inDoze = listOf(work)
        choose()
        screenOff.turnedOff()
        assertEquals(listOf("work", "doze"), phone.events)
        phone.doze = "IDLE_MAINTENANCE"
        screenOff.woke()
        assertEquals(listOf("work", "doze"), phone.events)
        phone.doze = "INACTIVE"
        screenOff.woke()
        assertEquals("workEnded", phone.events.last())
        phone.events.clear()
        screenOff.again()
        assertEquals(listOf("work", "doze"), phone.events)
        turnOn()
        screenOff.turnedOn()
        assertEquals(listOf("work", "doze", "awake", "workEnded"), phone.events)
    }

    @Test
    fun `what lasts as long as doze ends when android refuses doze`() = runBlocking {
        inDoze = listOf(work)
        phone.afterDoze = "ACTIVE"
        choose()
        screenOff.turnedOff()
        assertEquals(listOf("work", "doze", "workEnded"), phone.events)
    }
}
