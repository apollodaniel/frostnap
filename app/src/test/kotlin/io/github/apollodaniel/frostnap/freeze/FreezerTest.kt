package io.github.apollodaniel.frostnap.freeze

import android.os.DeadObjectException
import android.os.IBinder
import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.core.freeze.AppState
import io.github.apollodaniel.frostnap.core.freeze.Before
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.freeze.FrozenApp
import io.github.apollodaniel.frostnap.core.freeze.Protection
import io.github.apollodaniel.frostnap.core.freeze.SystemState
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.settings.SettingsStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class FreezerTest {
    @TempDir
    lateinit var folder: File

    private val phone = FakePhone()
    private val service = MutableStateFlow<IPrivilegedService?>(phone)
    private val store by lazy { RecordStore(File(folder, "frozen.json")) }
    private val settings by lazy { SettingsStore(File(folder, "settings.json")) }
    private val freezer by lazy { Freezer(store, settings, service, phone::read, now = { 7 }, io = Dispatchers.Unconfined) }

    private suspend fun recorded() = store.record.first().apps

    private suspend fun stateOfGame() = freezer.apps.first()!!.single { it.name == GAME }.state

    @Test
    fun `freezing writes the record first, with what the app was like`() = runBlocking {
        phone.game.background = 3
        val entry = FrozenApp(FreezeMode.SUSPEND, since = 7, before = Before(background = 3, enabled = 0))
        phone.onFreeze = { runBlocking { assertEquals(mapOf(GAME to entry), recorded()) } }
        freezer.refresh()
        assertEquals(FreezeResult.DONE, freezer.freeze(GAME, FreezeMode.SUSPEND))
        assertEquals(1, phone.freezes)
        assertEquals(AppState.Frozen(FreezeMode.SUSPEND, 7), stateOfGame())
    }

    @Test
    fun `unfreezing gives back what the app had, in both modes`() = runBlocking {
        phone.game.background = 3
        phone.game.enabled = 1
        freezer.refresh()
        for (mode in FreezeMode.entries) {
            freezer.freeze(GAME, mode)
            assertEquals(FreezeResult.DONE, freezer.unfreeze(GAME))
            assertEquals(3 to 1, phone.game.background to phone.game.enabled)
            assertEquals(emptyMap<String, FrozenApp>(), recorded())
            assertEquals(AppState.Free, stateOfGame())
        }
    }

    @Test
    fun `an app frozen by something else is left alone`() = runBlocking {
        phone.game.suspended = true
        freezer.refresh()
        assertEquals(AppState.FrozenElsewhere, stateOfGame())
        assertEquals(FreezeResult.REFUSED, freezer.unfreeze(GAME))
        assertEquals(FreezeResult.REFUSED, freezer.freeze(GAME, FreezeMode.DISABLE))
        assertTrue(phone.game.suspended)
        assertEquals(0, phone.freezes)
        assertEquals(emptyMap<String, FrozenApp>(), recorded())
    }

    @Test
    fun `a refusal leaves nothing in the record`() = runBlocking {
        for (answer in listOf(FreezeResult.PROTECTED, FreezeResult.REFUSED, FreezeResult.EXEMPT)) {
            phone.refusals[GAME] = answer
            assertEquals(answer, freezer.freeze(GAME, FreezeMode.SUSPEND))
            assertEquals(emptyMap<String, FrozenApp>(), recorded())
        }
    }

    @Test
    fun `the mark that refuses suspension is reported, and goes away when it is cleared`() = runBlocking {
        phone.refusals[GAME] = FreezeResult.EXEMPT
        freezer.freeze(GAME, FreezeMode.SUSPEND)
        assertEquals(mapOf(GAME to FreezeResult.EXEMPT), freezer.problems.value)
        assertEquals(FreezeResult.DONE, freezer.clearExemption(GAME))
        assertEquals(emptyMap<String, FreezeResult>(), freezer.problems.value)
        assertTrue(phone.game.suspended)
    }

    @Test
    fun `a service that dies in the middle leaves the entry, and the next reading settles it`() = runBlocking {
        phone.game.background = 3
        // It died after freezing.
        phone.afterFreeze = { throw DeadObjectException() }
        assertEquals(FreezeResult.REFUSED, freezer.freeze(GAME, FreezeMode.SUSPEND))
        freezer.refresh()
        assertEquals(AppState.Frozen(FreezeMode.SUSPEND, 7), stateOfGame())
        freezer.unfreeze(GAME)

        // It died before, with the background already restricted.
        phone.onFreeze = {
            phone.game.background = RESTRICTED
            throw DeadObjectException()
        }
        freezer.freeze(GAME, FreezeMode.SUSPEND)
        assertEquals(setOf(GAME), recorded().keys)
        freezer.refresh()
        assertEquals(emptyMap<String, FrozenApp>(), recorded())
        assertEquals(3, phone.game.background)
    }

    @Test
    fun `an app unfrozen or removed outside leaves the record`() = runBlocking {
        phone.game.background = 3
        freezer.freeze(GAME, FreezeMode.SUSPEND)
        phone.game.suspended = false
        freezer.refresh()
        assertEquals(emptyMap<String, FrozenApp>(), recorded())
        assertEquals(3, phone.game.background)

        freezer.freeze(GAME, FreezeMode.SUSPEND)
        phone.game.installed = false
        freezer.refresh()
        assertEquals(emptyMap<String, FrozenApp>(), recorded())
    }

    @Test
    fun `without the service nothing changes, and the record waits for it`() = runBlocking {
        freezer.freeze(GAME, FreezeMode.SUSPEND)
        phone.game.suspended = false
        service.value = null
        freezer.refresh()
        assertEquals(setOf(GAME), recorded().keys)
        assertEquals(FreezeResult.REFUSED, freezer.freeze(GAME, FreezeMode.SUSPEND))
        assertEquals(1, phone.freezes)
    }

    @Test
    fun `protected apps say why, also with a reason this version does not know`() = runBlocking {
        phone.protection = "KEYBOARD"
        freezer.refresh()
        assertEquals(AppState.Protected(Protection.KEYBOARD), stateOfGame())
        phone.protection = "SOMETHING_NEW"
        freezer.refresh()
        assertEquals(AppState.Protected(Protection.ESSENTIAL), stateOfGame())
    }

    @Test
    fun `a damaged record is kept aside`() = runBlocking {
        File(folder, "frozen.json").writeText("{broken")
        assertEquals(emptyMap<String, FrozenApp>(), recorded())
        assertEquals("{broken", File(folder, "frozen.json.damaged").readText())
    }

    private val games = Profile("1", "Games", apps = setOf(GAME, CHAT))
    private val work = Profile("2", "Work", apps = setOf(CHAT, MAIL))

    private suspend fun active() = store.record.first().active

    private suspend fun saved() = settings.settings.first().profiles

    @Test
    fun `a profile freezes all its apps in one call, and gives everything back`() = runBlocking {
        phone.chat.background = 3
        freezer.saveProfile(games)
        assertEquals(mapOf(GAME to FreezeResult.DONE, CHAT to FreezeResult.DONE), freezer.freezeProfile("1"))
        assertEquals(1, phone.freezes)
        assertEquals(setOf(GAME, CHAT), phone.frozen())
        assertEquals(setOf("1"), active())

        freezer.unfreezeProfile("1")
        assertEquals(emptySet<String>(), phone.frozen())
        assertEquals(3, phone.chat.background)
        assertEquals(emptySet<String>(), active())
        assertEquals(emptyMap<String, FrozenApp>(), recorded())
    }

    @Test
    fun `an app open for now freezes again as it was`() = runBlocking {
        freezer.freeze(GAME, FreezeMode.DISABLE)
        assertEquals(FreezeResult.DONE, freezer.open(GAME))
        assertEquals(emptySet<String>(), phone.frozen())
        assertEquals(setOf(GAME), freezer.opened.first())

        // Without access it waits, and no app is forgotten.
        service.value = null
        assertEquals(null, freezer.closeOpened(setOf(GAME)))
        assertEquals(setOf(GAME), freezer.opened.first())
        service.value = phone
        assertEquals(mapOf(GAME to FreezeResult.DONE), freezer.closeOpened(setOf(GAME)))
        assertEquals(DISABLED, phone.game.enabled)
        assertEquals(emptySet<String>(), freezer.opened.first())

        freezer.open(GAME)
        freezer.keepOpen(GAME)
        assertEquals(emptyMap<String, FreezeResult>(), freezer.closeOpened(setOf(GAME)))
        assertEquals(emptySet<String>(), phone.frozen())
    }

    @Test
    fun `the apps are only read again after a change`() = runBlocking {
        settings.update { it.copy(profiles = listOf(Profile("1", "Games", apps = setOf(GAME, CHAT)))) }
        freezer.refresh()
        assertEquals(1, phone.readings)
        freezer.freezeProfile("1")
        assertEquals(3, phone.readings)
        freezer.unfreezeProfile("1")
        assertEquals(5, phone.readings)
    }

    @Test
    fun `an app of two active profiles stays frozen until the last one lets it go`() = runBlocking {
        listOf(games, work).forEach { freezer.saveProfile(it) }
        freezer.freezeProfile("1")
        assertEquals(mapOf(MAIL to FreezeResult.DONE), freezer.freezeProfile("2"))
        freezer.unfreezeProfile("1")
        assertEquals(setOf(CHAT, MAIL), phone.frozen())
        freezer.unfreezeProfile("2")
        assertEquals(emptySet<String>(), phone.frozen())
    }

    @Test
    fun `a profile leaves alone what was frozen by hand or by something else`() = runBlocking {
        freezer.saveProfile(games)
        freezer.freeze(GAME, FreezeMode.SUSPEND)
        phone.chat.suspended = true
        assertEquals(emptyMap<String, FreezeResult>(), freezer.freezeProfile("1"))
        freezer.unfreezeProfile("1")
        assertEquals(setOf(GAME, CHAT), phone.frozen())
    }

    @Test
    fun `an app that fails does not stop the others, and says why until it works`() = runBlocking {
        freezer.saveProfile(games)
        phone.refusals[CHAT] = FreezeResult.PROTECTED
        assertEquals(mapOf(GAME to FreezeResult.DONE, CHAT to FreezeResult.PROTECTED), freezer.freezeProfile("1"))
        assertEquals(setOf(GAME), phone.frozen())
        assertEquals(setOf(GAME), recorded().keys)
        assertEquals(mapOf(CHAT to FreezeResult.PROTECTED), freezer.problems.value)

        phone.refusals.clear()
        assertEquals(mapOf(CHAT to FreezeResult.DONE), freezer.freezeProfile("1"))
        assertEquals(emptyMap<String, FreezeResult>(), freezer.problems.value)
    }

    @Test
    fun `changing an active profile frees what leaves it and freezes what comes in`() = runBlocking {
        freezer.saveProfile(games)
        freezer.freezeProfile("1")
        freezer.saveProfile(games.copy(apps = setOf(CHAT, MAIL)))
        assertEquals(setOf(CHAT, MAIL), phone.frozen())

        freezer.saveProfile(games.copy(apps = setOf(CHAT, MAIL), mode = FreezeMode.DISABLE))
        assertEquals(setOf(CHAT, MAIL), phone.frozen())
        assertEquals(listOf(FreezeMode.DISABLE, FreezeMode.DISABLE), recorded().values.map { it.mode })
        assertEquals(false to DISABLED, phone.chat.suspended to phone.chat.enabled)
    }

    @Test
    fun `an app that cannot be unfrozen stays in the profile, and the profile stays too`() = runBlocking {
        freezer.saveProfile(games)
        freezer.freezeProfile("1")
        phone.stuck += CHAT
        val changed = games.copy(apps = setOf(GAME), mode = FreezeMode.DISABLE)
        assertEquals(mapOf(CHAT to FreezeResult.REFUSED), freezer.saveProfile(changed).stuck)
        // With the mode of before too, or saving again would not be able to change it.
        assertEquals(listOf(games), saved())
        freezer.deleteProfile("1")
        assertEquals(listOf(games), saved())
        assertEquals(setOf("1"), active())

        phone.stuck.clear()
        freezer.deleteProfile("1")
        assertEquals(emptyList<Profile>(), saved())
        assertEquals(emptySet<String>(), phone.frozen())
        assertEquals(emptySet<String>(), active())
    }

    @Test
    fun `an app opened from an active profile goes back to it, in the same mode`() = runBlocking {
        freezer.saveProfile(games.copy(mode = FreezeMode.DISABLE))
        freezer.freezeProfile("1")
        freezer.unfreeze(GAME)
        freezer.refresh()
        assertTrue(freezer.profiles.first()!!.single().incomplete)
        freezer.freeze(GAME)
        assertEquals(DISABLED, phone.game.enabled)
        freezer.unfreezeProfile("1")
        assertEquals(emptySet<String>(), phone.frozen())
    }

    @Test
    fun `without the service a profile can be changed, but not frozen`() = runBlocking {
        service.value = null
        freezer.saveProfile(games)
        assertEquals(listOf(games), saved())
        assertEquals(setOf(FreezeResult.REFUSED), freezer.freezeProfile("1").values.toSet())
        assertEquals(emptySet<String>(), active())
    }

    @Test
    fun `a profile interrupted in the middle can still be unfrozen`() = runBlocking {
        freezer.saveProfile(games)
        phone.afterFreeze = { throw DeadObjectException() }
        freezer.freezeProfile("1")
        freezer.refresh()
        assertEquals(setOf(GAME, CHAT), recorded().keys)
        freezer.unfreezeProfile("1")
        assertEquals(emptySet<String>(), phone.frozen())
    }

    @Test
    fun `a removed app does not get in the way`() = runBlocking {
        freezer.saveProfile(games)
        phone.chat.installed = false
        assertEquals(mapOf(GAME to FreezeResult.DONE), freezer.freezeProfile("1"))
        phone.game.installed = false
        assertEquals(mapOf(GAME to FreezeResult.NOT_INSTALLED), freezer.unfreezeProfile("1"))
        assertEquals(emptySet<String>(), active())
    }

    @Test
    fun `damaged settings are kept aside, with the profiles that were in them`() = runBlocking {
        File(folder, "settings.json").writeText("{broken")
        assertEquals(emptyList<Profile>(), saved())
        assertEquals("{broken", File(folder, "settings.json.damaged").readText())
    }

    private suspend fun access() = settings.settings.first().access

    @Test
    fun `a hidden app is hidden, and comes back`() = runBlocking {
        freezer.refresh()
        assertEquals(FreezeResult.DONE, freezer.freeze(GAME, FreezeMode.HIDE))
        assertTrue(phone.game.hidden)
        assertEquals(AppState.Frozen(FreezeMode.HIDE, 7), stateOfGame())
        assertEquals(FreezeResult.DONE, freezer.unfreeze(GAME))
        assertEquals(AppState.Free, stateOfGame())
    }

    @Test
    fun `from shizuku to root, profiles and frozen apps stay`() = runBlocking {
        freezer.refresh()
        freezer.saveProfile(Profile("1", "Games", apps = setOf(GAME, CHAT)))
        freezer.freezeProfile("1")
        freezer.freeze(MAIL, FreezeMode.DISABLE)
        val before = store.record.first()
        assertEquals(emptyMap<String, FreezeResult>(), freezer.changeAccess(AccessKind.ROOT))
        assertEquals(AccessKind.ROOT, access())
        assertEquals(before, store.record.first())
        assertEquals(setOf(GAME, CHAT, MAIL), phone.frozen())
    }

    @Test
    fun `from root to shizuku, only the hidden apps are unfrozen`() = runBlocking {
        freezer.refresh()
        freezer.changeAccess(AccessKind.ROOT)
        freezer.freeze(GAME, FreezeMode.HIDE)
        freezer.freeze(CHAT, FreezeMode.SUSPEND)
        freezer.changeAccess(AccessKind.SHIZUKU)
        assertEquals(setOf(CHAT), phone.frozen())
        assertEquals(setOf(CHAT), recorded().keys)
        assertEquals(AccessKind.SHIZUKU, access())
    }

    @Test
    fun `an app that stays hidden stops the change, unless it is wanted anyway`() = runBlocking {
        freezer.refresh()
        freezer.changeAccess(AccessKind.ROOT)
        freezer.freeze(GAME, FreezeMode.HIDE)
        service.value = null
        assertEquals(mapOf(GAME to FreezeResult.REFUSED), freezer.changeAccess(AccessKind.SHIZUKU))
        assertEquals(AccessKind.ROOT, access())

        freezer.changeAccess(AccessKind.SHIZUKU, anyway = true)
        assertEquals(AccessKind.SHIZUKU, access())
        assertEquals(setOf(GAME), recorded().keys)
    }

    @Test
    fun `a profile that disables hides its apps while there is a device owner`() = runBlocking {
        freezer.refresh()
        freezer.saveProfile(Profile("1", "Games", apps = setOf(GAME), mode = FreezeMode.DISABLE))
        freezer.changeAccess(AccessKind.OWNER)
        assertEquals(emptyMap<String, FreezeResult>(), freezer.freezeProfile("1").filterValues { it != FreezeResult.DONE })
        assertTrue(phone.game.hidden)
        assertEquals(FreezeMode.HIDE, recorded().getValue(GAME).mode)

        freezer.changeAccess(AccessKind.SHIZUKU)
        assertEquals(emptySet<String>(), phone.frozen())
        assertEquals(FreezeMode.DISABLE, settings.settings.first().profiles.single().mode)
    }
}
