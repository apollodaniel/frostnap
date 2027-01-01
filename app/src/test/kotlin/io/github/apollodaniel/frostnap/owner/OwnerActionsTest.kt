package io.github.apollodaniel.frostnap.owner

import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.freeze.CHAT
import io.github.apollodaniel.frostnap.freeze.FakePhone
import io.github.apollodaniel.frostnap.freeze.Freezer
import io.github.apollodaniel.frostnap.freeze.GAME
import io.github.apollodaniel.frostnap.freeze.RecordStore
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.settings.SettingsStore
import java.io.File
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class OwnerActionsTest {
    @TempDir
    lateinit var folder: File

    private val phone = FakePhone()
    private val settings by lazy { SettingsStore(File(folder, "settings.json")) }
    private val freezer by lazy {
        Freezer(RecordStore(File(folder, "frozen.json")), settings, MutableStateFlow<IPrivilegedService?>(phone), phone::read)
    }

    /** What was still frozen when Frostnap left, or null if it did not leave. */
    private var left: Set<String>? = null

    private suspend fun stop(stuck: Set<String> = emptySet()): Boolean {
        freezer.changeAccess(AccessKind.OWNER)
        freezer.freeze(GAME, FreezeMode.SUSPEND)
        freezer.freeze(CHAT, FreezeMode.HIDE)
        phone.stuck += stuck
        return coroutineScope {
            val actions = OwnerActions(freezer, settings.settings, { true.also { left = phone.frozen() } }, this)
            actions.stopOwning()
            actions.stopping.first { !it }
            actions.failed.value
        }
    }

    @Test
    fun `everything is free before it leaves`() = runBlocking {
        assertFalse(stop())
        assertEquals(emptySet<String>(), left)
        assertEquals(AccessKind.SHIZUKU, settings.settings.first().access)
    }

    @Test
    fun `it does not leave while an app is stuck`() = runBlocking {
        assertTrue(stop(stuck = setOf(CHAT)))
        assertEquals(null, left)
        assertEquals(AccessKind.OWNER, settings.settings.first().access)
    }
}
