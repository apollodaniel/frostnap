package io.github.apollodaniel.frostnap.triggers

import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.access.Privilege
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.freeze.CHAT
import io.github.apollodaniel.frostnap.freeze.FakePhone
import io.github.apollodaniel.frostnap.freeze.FreezeActions
import io.github.apollodaniel.frostnap.freeze.Freezer
import io.github.apollodaniel.frostnap.freeze.GAME
import io.github.apollodaniel.frostnap.freeze.MAIL
import io.github.apollodaniel.frostnap.freeze.Notice
import io.github.apollodaniel.frostnap.freeze.RecordStore
import io.github.apollodaniel.frostnap.settings.SettingsStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ProfileSwitchTest {
    @TempDir
    lateinit var folder: File

    private val phone = FakePhone()
    private var access: AccessState = AccessState.Ready(Privilege.ADB)
    private val settings by lazy { SettingsStore(File(folder, "settings.json")) }
    private val freezer by lazy {
        Freezer(RecordStore(File(folder, "frozen.json")), settings, MutableStateFlow(phone), phone::read, io = Dispatchers.Unconfined)
    }
    private val actions by lazy { FreezeActions(freezer, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)) { true } }
    private val switch by lazy { ProfileSwitch(settings, actions) { access } }
    private val games = Profile("1", "Games", apps = setOf(GAME, CHAT))

    private fun test(action: suspend () -> Unit) = runBlocking {
        settings.update { Settings(profiles = listOf(games)) }
        action()
    }

    private fun done(froze: Boolean, failed: Map<String, FreezeResult> = emptyMap()) =
        Switched.Done(Notice.OfProfile(games, froze, failed, activated = froze))

    @Test
    fun `each tap does the opposite of the one before`() = test {
        assertEquals(done(froze = true), switch.switch("1"))
        assertEquals(setOf(GAME, CHAT), phone.frozen())
        assertEquals(done(froze = false), switch.switch("1"))
        assertEquals(emptySet<String>(), phone.frozen())
        assertEquals(emptySet<String>(), actions.busy.value)
    }

    @Test
    fun `what failed is told`() = test {
        phone.refusals[CHAT] = FreezeResult.EXEMPT
        assertEquals(done(froze = true, failed = mapOf(CHAT to FreezeResult.EXEMPT)), switch.switch("1"))
    }

    @Test
    fun `what the person froze by hand stays frozen, and is told`() = test {
        freezer.refresh()
        freezer.freeze(CHAT)
        switch.switch("1")
        assertEquals(Switched.Done(Notice.OfProfile(games, froze = false, failed = emptyMap(), kept = 1)), switch.switch("1"))
        assertEquals(setOf(CHAT), phone.frozen())
    }

    @Test
    fun `another profile takes the place of the first one`() = test {
        val work = Profile("2", "Work", apps = setOf(CHAT, MAIL))
        settings.update { Settings(profiles = listOf(games, work)) }
        switch.switch("1")
        val notice = Notice.OfProfile(work, froze = true, failed = emptyMap(), activated = true, previous = games)
        assertEquals(Switched.Done(notice), switch.switch("2"))
        assertEquals(setOf(CHAT, MAIL), phone.frozen())
    }

    @Test
    fun `a second tap in the middle of the first does nothing`() = test {
        var second: Switched? = null
        phone.onFreeze = { runBlocking { second = switch.switch("1") } }
        switch.switch("1")
        assertEquals(Switched.Done(null), second)
        assertEquals(setOf(GAME, CHAT), phone.frozen())
    }

    @Test
    fun `without access nothing changes`() = test {
        access = AccessState.NotRunning
        assertEquals(Switched.NoAccess(games, AccessState.NotRunning), switch.switch("1"))
        assertEquals(emptySet<String>(), freezer.active())
    }

    @Test
    fun `a profile that is gone is not switched`() = test {
        assertEquals(Switched.NoProfile, switch.switch("2"))
        assertEquals(Switched.NoProfile, switch.switch(null))
    }
}
