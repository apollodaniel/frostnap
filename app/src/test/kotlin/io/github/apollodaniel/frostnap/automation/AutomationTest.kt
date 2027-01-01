package io.github.apollodaniel.frostnap.automation

import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.access.Privilege
import io.github.apollodaniel.frostnap.core.automation.AutomationAnswer
import io.github.apollodaniel.frostnap.core.automation.AutomationRequest
import io.github.apollodaniel.frostnap.core.automation.AutomationResult
import io.github.apollodaniel.frostnap.core.automation.AutomationSettings
import io.github.apollodaniel.frostnap.core.automation.Caller
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.freeze.CHAT
import io.github.apollodaniel.frostnap.freeze.FakePhone
import io.github.apollodaniel.frostnap.freeze.FreezeActions
import io.github.apollodaniel.frostnap.freeze.Freezer
import io.github.apollodaniel.frostnap.freeze.GAME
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

class AutomationTest {
    @TempDir
    lateinit var folder: File

    private val phone = FakePhone()
    private var onWait: suspend () -> AccessState = { AccessState.Ready(Privilege.ADB) }
    private val settings by lazy { SettingsStore(File(folder, "settings.json")) }
    private val freezer by lazy {
        Freezer(RecordStore(File(folder, "frozen.json")), settings, MutableStateFlow(phone), phone::read, io = Dispatchers.Unconfined)
    }
    private val actions by lazy { FreezeActions(freezer, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)) { true } }
    private val automation by lazy { Automation(settings, freezer, actions, { onWait() }) { shown.also { reminders++ } } }
    private var shown = true
    private var reminders = 0
    private val tasker = Caller(setOf("com.example.tasker"), setOf("aa"))
    private val refused = AutomationAnswer(AutomationResult.REFUSED)

    private fun test(action: suspend () -> Unit) = runBlocking {
        settings.update {
            Settings(
                profiles = listOf(Profile("1", "Games", apps = setOf(GAME, CHAT))),
                automation = AutomationSettings(on = true).allow(tasker.toAllowed())
            )
        }
        action()
    }

    private suspend fun ask(action: String, id: String = "1", who: Caller? = tasker) =
        automation.answer(AutomationRequest.of(action, id)) { who }

    private fun answer(result: AutomationResult, frozen: Boolean? = null, failed: Int = 0) = AutomationAnswer(result, frozen, failed)

    @Test
    fun `an allowed app freezes, reads and unfreezes`() = test {
        assertEquals(answer(AutomationResult.OK, frozen = true), ask("freeze"))
        assertEquals(setOf(GAME, CHAT), phone.frozen())
        assertEquals(answer(AutomationResult.OK, frozen = true), ask("state"))
        assertEquals(answer(AutomationResult.OK, frozen = false), ask("unfreeze"))
        assertEquals(emptySet<String>(), phone.frozen())
    }

    @Test
    fun `the update window is asked for with a notification`() = test {
        assertEquals(refused, automation.answer(AutomationRequest.of("update", null)) { null })
        assertEquals(0, reminders)
        assertEquals(answer(AutomationResult.OK), ask("update", ""))
        assertEquals(1, reminders)
        shown = false
        assertEquals(answer(AutomationResult.NOT_READY), ask("update", ""))
        assertEquals(emptySet<String>(), phone.frozen())
    }

    @Test
    fun `nothing freezes while the apps are being updated`() = test {
        freezer.openWindow()
        assertEquals(answer(AutomationResult.OK, frozen = true), ask("freeze"))
        assertEquals(emptySet<String>(), phone.frozen())
        freezer.closeWindow()
        assertEquals(setOf(GAME, CHAT), phone.frozen())
    }

    @Test
    fun `whoever is not allowed hears the same to everything`() = test {
        for (who in listOf(null, tasker.copy(signers = setOf("bb")), tasker.copy(packages = setOf("com.example.other")))) {
            for (action in listOf("freeze", "unfreeze", "state", "other")) {
                for (id in listOf("1", "2")) assertEquals(refused, ask(action, id, who))
            }
        }
        assertEquals(0, phone.freezes)
    }

    @Test
    fun `while it is off, Android is not even asked who calls`() = test {
        settings.update { it.copy(automation = it.automation.copy(on = false)) }
        assertEquals(refused, automation.answer(AutomationRequest.of("freeze", "1")) { error("asked") })
    }

    @Test
    fun `a wrong request changes nothing`() = test {
        assertEquals(answer(AutomationResult.UNKNOWN_PROFILE), ask("freeze", "2"))
        assertEquals(answer(AutomationResult.BAD_REQUEST), ask("delete"))
        assertEquals(0, phone.freezes)
    }

    @Test
    fun `taking the permission back also stops a request that waits`() = test {
        onWait = {
            settings.update { it.copy(automation = it.automation.remove(tasker.toAllowed())) }
            AccessState.Ready(Privilege.ADB)
        }
        assertEquals(refused, ask("freeze"))
        assertEquals(0, phone.freezes)
    }

    @Test
    fun `only one change at a time`() = test {
        var second: AutomationAnswer? = null
        phone.onFreeze = { runBlocking { second = ask("unfreeze") } }
        assertEquals(answer(AutomationResult.OK, frozen = true), ask("freeze"))
        assertEquals(AutomationResult.BUSY, second?.result)
        phone.onFreeze = {}
        assertEquals(answer(AutomationResult.OK, frozen = false), ask("unfreeze"))
    }

    @Test
    fun `apps in use are left alone, and nothing is frozen without knowing them`() = test {
        phone.inUse = null
        assertEquals(answer(AutomationResult.NOT_READY, frozen = false), ask("freeze"))
        phone.inUse = mapOf(GAME to "SCREEN")
        assertEquals(answer(AutomationResult.OK, frozen = true), ask("freeze"))
        assertEquals(setOf(CHAT), phone.frozen())
    }

    @Test
    fun `what is missing and what failed is told, without names`() = test {
        onWait = { AccessState.NotRunning }
        assertEquals(answer(AutomationResult.NOT_READY, frozen = false), ask("freeze"))
        onWait = { AccessState.Ready(Privilege.ADB) }
        phone.refusals[CHAT] = FreezeResult.EXEMPT
        assertEquals(answer(AutomationResult.PARTIAL, frozen = true, failed = 1), ask("freeze"))
    }
}
