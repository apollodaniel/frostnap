package io.github.apollodaniel.frostnap.freeze

import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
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

/** One profile at a time, and only what is different changes. */
class FreezerChooseTest {
    @TempDir
    lateinit var folder: File

    private val phone = FakePhone()
    private val service = MutableStateFlow<IPrivilegedService?>(phone)
    private var time = 1L
    private val store by lazy { RecordStore(File(folder, "frozen.json")) }
    private val settings by lazy { SettingsStore(File(folder, "settings.json")) }
    private val freezer by lazy { Freezer(store, settings, service, phone::read, now = { time }, io = Dispatchers.Unconfined) }

    private val work = Profile("1", "Work", apps = setOf(GAME, CHAT))
    private val games = Profile("2", "Games", apps = setOf(CHAT, MAIL))

    private fun test(other: Profile = games, action: suspend () -> Unit) = runBlocking {
        freezer.refresh()
        freezer.saveProfile(work)
        freezer.saveProfile(other)
        action()
    }

    private suspend fun record() = store.record.first()

    @Test
    fun `only the difference between the two changes`() = test {
        assertEquals(Chosen(frozen = mapOf(GAME to FreezeResult.DONE, CHAT to FreezeResult.DONE)), freezer.choose("1"))
        time = 2
        assertEquals(Chosen(left = listOf(work), frozen = mapOf(MAIL to FreezeResult.DONE)), freezer.choose("2"))
        assertEquals(setOf(CHAT, MAIL), phone.frozen())
        assertEquals(setOf("2"), freezer.active())
        // What both have was not touched.
        assertEquals(mapOf(CHAT to 1L, MAIL to 2L), record().apps.mapValues { it.value.since })
    }

    @Test
    fun `choosing none frees what the profile froze, and not what was frozen by hand`() = test {
        freezer.freeze(MAIL)
        freezer.choose("2")
        freezer.choose(null)
        assertEquals(setOf(MAIL), phone.frozen())
        assertEquals(emptySet<String>(), freezer.active())
    }

    @Test
    fun `an app that the other one freezes in another way is frozen again`() = test(games.copy(mode = FreezeMode.DISABLE)) {
        freezer.choose("1")
        freezer.choose("2")
        assertEquals(mapOf(CHAT to FreezeMode.DISABLE, MAIL to FreezeMode.DISABLE), record().apps.mapValues { it.value.mode })
        assertEquals(setOf(CHAT, MAIL), phone.frozen())
    }

    @Test
    fun `choosing the same one again only freezes what is missing`() = test {
        freezer.choose("1")
        freezer.unfreeze(GAME)
        time = 2
        assertEquals(Chosen(frozen = mapOf(GAME to FreezeResult.DONE)), freezer.choose("1"))
        assertEquals(mapOf(CHAT to 1L, GAME to 2L), record().apps.mapValues { it.value.since })
    }

    @Test
    fun `without access nothing changes`() = test {
        freezer.choose("1")
        service.value = null
        assertEquals(setOf(FreezeResult.REFUSED), freezer.choose("2").frozen.values.toSet())
        freezer.choose(null)
        assertEquals(setOf("1"), freezer.active())
        assertEquals(setOf(GAME, CHAT), record().apps.keys)
    }

    @Test
    fun `while the window is open it only takes the place of the other`() = test {
        freezer.choose("1")
        freezer.openWindow()
        assertTrue(freezer.holdForWindow("2"))
        assertEquals(emptySet<String>(), phone.frozen())
        freezer.closeWindow()
        assertEquals(setOf(CHAT, MAIL), phone.frozen())
        assertEquals(setOf("2"), freezer.active())
    }

    @Test
    fun `what the screen added stays only when it is asked to`() = test {
        freezer.freezeProfile("2", untilScreenOn = true)
        freezer.choose("1", keepScreen = true)
        assertEquals(setOf(GAME, CHAT, MAIL), phone.frozen())
        freezer.choose(null)
        assertEquals(emptySet<String>(), phone.frozen())
        assertEquals(emptySet<String>(), freezer.byScreen())
    }

    @Test
    fun `a profile of the screen that is chosen stays after it`() = test {
        freezer.freezeProfile("2", untilScreenOn = true)
        freezer.choose("2", keepScreen = true)
        assertEquals(emptySet<String>(), freezer.byScreen())
        assertEquals(setOf("2"), freezer.active())
    }

    @Test
    fun `the way to freeze of the chosen one counts more than the one of the screen`() = test(games.copy(mode = FreezeMode.DISABLE)) {
        freezer.freezeProfile("2", untilScreenOn = true)
        freezer.choose("1", keepScreen = true)
        assertEquals(FreezeMode.SUSPEND, record().apps.getValue(CHAT).mode)
        freezer.unfreezeProfile("2")
        assertEquals(setOf(GAME, CHAT), phone.frozen())
    }

    @Test
    fun `what could not change to the new way is tried again`() = test(games.copy(mode = FreezeMode.DISABLE)) {
        freezer.choose("1")
        phone.stuck += CHAT
        assertEquals(setOf(CHAT), freezer.choose("2").stuck.keys)
        phone.stuck -= CHAT
        freezer.choose("2")
        assertEquals(FreezeMode.DISABLE, record().apps.getValue(CHAT).mode)
    }

    @Test
    fun `what the window could not free does not stay without a profile`() = test {
        freezer.choose("1")
        phone.stuck += GAME
        freezer.openWindow()
        freezer.holdForWindow("2")
        phone.stuck -= GAME
        freezer.closeWindow()
        assertEquals(setOf(CHAT, MAIL), phone.frozen())
    }
}
