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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class FreezerWindowTest {
    @TempDir
    lateinit var folder: File

    private val phone = FakePhone()
    private val service = MutableStateFlow<IPrivilegedService?>(phone)
    private val store by lazy { RecordStore(File(folder, "frozen.json")) }
    private val settings by lazy { SettingsStore(File(folder, "settings.json")) }
    private val freezer by lazy { Freezer(store, settings, service, phone::read, now = { 7 }, io = Dispatchers.Unconfined) }

    /** Two apps of a profile and one frozen by hand, in different modes. */
    private suspend fun freezeAll() {
        freezer.refresh()
        freezer.saveProfile(Profile("1", "Games", apps = setOf(GAME, CHAT)))
        freezer.freezeProfile("1")
        freezer.freeze(MAIL, FreezeMode.DISABLE)
        assertEquals(setOf(GAME, CHAT, MAIL), phone.frozen())
    }

    private suspend fun isOpen() = freezer.windowOpen.first()

    @Test
    fun `everything is free while it is open, and frozen the same way after it`() = runBlocking {
        freezeAll()
        val before = store.record.first()
        assertEquals(emptyMap<String, FreezeResult>(), freezer.openWindow())
        assertEquals(emptySet<String>(), phone.frozen())
        assertTrue(isOpen())
        assertEquals(setOf("1"), freezer.active())

        assertEquals(setOf(GAME, CHAT, MAIL), freezer.closeWindow()?.keys)
        assertEquals(before, store.record.first())
        assertEquals(setOf(GAME, CHAT, MAIL), phone.frozen())
    }

    @Test
    fun `without access nothing changes, and it can be closed later`() = runBlocking {
        freezeAll()
        service.value = null
        assertNull(freezer.openWindow())
        assertFalse(isOpen())
        service.value = phone
        freezer.openWindow()
        service.value = null
        assertNull(freezer.closeWindow())
        assertTrue(isOpen())
        service.value = phone
        freezer.closeWindow()
        assertFalse(isOpen())
        assertEquals(setOf(GAME, CHAT, MAIL), phone.frozen())
    }

    @Test
    fun `it stays open for the apps that are left out`() = runBlocking {
        freezeAll()
        freezer.openWindow()
        freezer.closeWindow(skip = setOf(GAME))
        assertTrue(isOpen())
        assertEquals(setOf(CHAT, MAIL), phone.frozen())
        freezer.closeWindow()
        assertFalse(isOpen())
        assertEquals(setOf(GAME, CHAT, MAIL), phone.frozen())
    }

    @Test
    fun `an app that is refused or gone does not keep it open`() = runBlocking {
        freezeAll()
        freezer.openWindow()
        phone.refusals[GAME] = FreezeResult.REFUSED
        phone.chat.installed = false
        assertEquals(mapOf(GAME to FreezeResult.REFUSED, MAIL to FreezeResult.DONE), freezer.closeWindow())
        assertFalse(isOpen())
        assertEquals(FreezeResult.REFUSED, freezer.problems.value[GAME])
    }

    @Test
    fun `a profile unfrozen in the meantime stays so`() = runBlocking {
        freezeAll()
        freezer.openWindow()
        freezer.unfreezeProfile("1")
        freezer.closeWindow()
        assertEquals(setOf(MAIL), phone.frozen())
    }

    @Test
    fun `access lost in the middle of opening is not taken for success`() = runBlocking {
        freezeAll()
        phone.answers = false
        assertNull(freezer.openWindow())
        assertTrue(isOpen())
        phone.answers = true
        freezer.closeWindow()
        assertEquals(setOf(GAME, CHAT, MAIL), phone.frozen())
    }

    @Test
    fun `changing a profile waits for the window to close`() = runBlocking {
        freezer.refresh()
        freezer.saveProfile(Profile("1", "Games", apps = setOf(GAME)))
        freezer.freezeProfile("1")
        freezer.openWindow()
        freezer.saveProfile(Profile("1", "Play", apps = setOf(GAME, CHAT)))
        assertEquals(emptySet<String>(), phone.frozen())
        assertEquals(setOf(GAME, CHAT), freezer.own.first())
        freezer.closeWindow()
        assertEquals(setOf(GAME, CHAT), phone.frozen())
    }

    @Test
    fun `a profile that starts by itself waits for the window to close`() = runBlocking {
        freezer.refresh()
        freezer.saveProfile(Profile("1", "Games", apps = setOf(GAME)))
        assertFalse(freezer.holdForWindow(setOf("1")))
        freezer.openWindow()
        assertTrue(freezer.holdForWindow(setOf("1")))
        assertEquals(emptySet<String>(), phone.frozen())
        freezer.closeWindow()
        assertEquals(setOf(GAME), phone.frozen())
    }
}
