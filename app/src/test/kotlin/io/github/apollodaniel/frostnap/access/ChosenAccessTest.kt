package io.github.apollodaniel.frostnap.access

import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.access.Privilege
import io.github.apollodaniel.frostnap.freeze.FakePhone
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.settings.SettingsStore
import java.nio.file.Path
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ChosenAccessTest {
    @TempDir
    lateinit var folder: Path

    private val made = mutableMapOf<AccessKind, FakeAccess>()

    @Test
    fun `it follows the chosen one, and stops the one before`() = test { access ->
        val shizuku = access.ready(AccessKind.SHIZUKU, Privilege.ADB)
        settings.update { it.copy(access = AccessKind.ROOT) }
        access.state.first { it == AccessState.NeedsPermission }
        assertNull(access.service.value)
        assertTrue(shizuku.stopped)

        val root = access.ready(AccessKind.ROOT, Privilege.ROOT)
        shizuku.state.value = AccessState.Failed
        assertEquals(AccessState.Ready(Privilege.ROOT), access.state.value)
        assertFalse(root.stopped)
    }

    @Test
    fun `a failure stays, and no other takes its place`() = test { access ->
        access.ready(AccessKind.SHIZUKU, Privilege.ADB)
        made.getValue(AccessKind.SHIZUKU).state.value = AccessState.Failed
        access.state.first { it == AccessState.Failed }
        access.retry()
        access.refresh()
        assertEquals(setOf(AccessKind.SHIZUKU), made.keys)
    }

    private suspend fun ChosenAccess.ready(kind: AccessKind, privilege: Privilege): FakeAccess {
        state.first { kind in made }
        return made.getValue(kind).also { fake ->
            fake.service.value = FakePhone()
            fake.state.value = AccessState.Ready(privilege)
            service.first { it != null }
            state.first { it is AccessState.Ready }
        }
    }

    private val settings by lazy { SettingsStore(folder.resolve("settings.json").toFile()) }

    private fun test(action: suspend CoroutineScope.(ChosenAccess) -> Unit) = runBlocking {
        val access = ChosenAccess(settings, this) { kind -> FakeAccess().also { made[kind] = it } }
        access.state.first { it == AccessState.NeedsPermission }
        action(access)
        access.stop()
    }
}

class FakeAccess : Access {
    override val state = MutableStateFlow<AccessState>(AccessState.NeedsPermission)
    override val service = MutableStateFlow<IPrivilegedService?>(null)
    var stopped = false

    override fun refresh() = Unit

    override fun retry() = Unit

    override fun requestPermission() = Unit

    override fun stop() {
        stopped = true
    }
}
