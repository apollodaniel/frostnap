package io.github.apollodaniel.frostnap.freeze

import android.os.DeadObjectException
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.settings.SettingsStore
import java.io.File
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** An app that is open only for now freezes again, no matter what fails on the way. */
class FreezerOpenedTest {
    @TempDir
    lateinit var folder: File

    private val phone = FakePhone()
    private val service = MutableStateFlow<IPrivilegedService?>(phone)
    private val store by lazy { RecordStore(File(folder, "frozen.json")) }
    private val settings by lazy { SettingsStore(File(folder, "settings.json")) }
    private val freezer by lazy { Freezer(store, settings, service, phone::read, now = { 7 }, io = Dispatchers.Unconfined) }

    private suspend fun opened() = freezer.opened.first()

    private suspend fun openGame() {
        freezer.freeze(GAME, FreezeMode.DISABLE)
        assertEquals(FreezeResult.DONE, freezer.open(GAME))
        assertEquals(setOf(GAME), opened())
    }

    private suspend fun closesInTheEnd() {
        freezer.refresh()
        assertEquals(setOf(GAME), opened())
        freezer.closeOpened(setOf(GAME))
        assertEquals(setOf(GAME), phone.frozen())
        assertEquals(emptySet<String>(), opened())
    }

    @Test
    fun `a service that dies before freezing again does not lose the app`() = runBlocking {
        openGame()
        phone.onFreeze = {
            phone.answers = false
            throw DeadObjectException()
        }
        assertEquals(null, freezer.closeOpened(setOf(GAME)))
        phone.answers = true
        phone.onFreeze = {}
        closesInTheEnd()
    }

    @Test
    fun `a service that dies after freezing again leaves nothing to wait for`() = runBlocking {
        openGame()
        phone.afterFreeze = {
            phone.answers = false
            throw DeadObjectException()
        }
        assertEquals(null, freezer.closeOpened(setOf(GAME)))
        phone.answers = true
        freezer.refresh()
        assertEquals(setOf(GAME), phone.frozen())
        assertEquals(emptySet<String>(), opened())
    }

    @Test
    fun `a service that dies after unfreezing does not lose the app`() = runBlocking {
        freezer.freeze(GAME, FreezeMode.DISABLE)
        phone.afterUnfreeze = { throw DeadObjectException() }
        assertEquals(FreezeResult.REFUSED, freezer.open(GAME))
        phone.afterUnfreeze = {}
        closesInTheEnd()
    }

    @Test
    fun `an app that stayed frozen is not waited for`() = runBlocking {
        freezer.freeze(GAME, FreezeMode.DISABLE)
        phone.stuck += GAME
        freezer.open(GAME)
        assertEquals(emptySet<String>(), opened())
    }

    @Test
    fun `a refusal is tried again, but not for an app that cannot be frozen any more`() = runBlocking {
        openGame()
        phone.refusals[GAME] = FreezeResult.REFUSED
        assertEquals(mapOf(GAME to FreezeResult.REFUSED), freezer.closeOpened(setOf(GAME)))
        phone.refusals.clear()
        closesInTheEnd()

        freezer.open(GAME)
        phone.refusals[GAME] = FreezeResult.PROTECTED
        freezer.closeOpened(setOf(GAME))
        assertEquals(emptySet<String>(), opened())
    }

    @Test
    fun `an app frozen by hand does not become one of the profile`() = runBlocking {
        settings.update { it.copy(profiles = listOf(Profile("1", "Saver", apps = setOf(GAME, CHAT)))) }
        openGame()
        freezer.freezeProfile("1")
        assertEquals(setOf(GAME, CHAT), phone.frozen())
        assertEquals(emptySet<String>(), opened())
        freezer.unfreezeProfile("1")
        assertEquals(setOf(GAME), phone.frozen())
    }

    @Test
    fun `a profile that gives up in the middle does not lose the app`() = runBlocking {
        settings.update { it.copy(profiles = listOf(Profile("1", "Saver", apps = setOf(GAME)))) }
        openGame()
        var asked = 0
        freezer.freezeProfile("1", stop = { ++asked > 1 })
        closesInTheEnd()
    }

    /** The tap comes while it is being frozen again. */
    @Test
    fun `the choice to keep it free wins`() = runBlocking {
        openGame()
        var tap: Job? = null
        phone.onFreeze = { tap = launch(Dispatchers.Unconfined, CoroutineStart.UNDISPATCHED) { freezer.keepOpen(GAME) } }
        freezer.closeOpened(setOf(GAME))
        tap!!.join()
        assertEquals(emptySet<String>(), phone.frozen())
        assertEquals(emptySet<String>(), opened())
    }
}
