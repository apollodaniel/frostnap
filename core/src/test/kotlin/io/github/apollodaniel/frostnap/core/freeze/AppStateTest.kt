package io.github.apollodaniel.frostnap.core.freeze

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AppStateTest {
    private val free = SystemState(suspended = false, disabled = false)
    private val suspended = free.copy(suspended = true)
    private val disabled = free.copy(disabled = true)
    private val bySuspend = FrozenApp(FreezeMode.SUSPEND, since = 5, before = Before(3, 0))
    private val byDisable = bySuspend.copy(mode = FreezeMode.DISABLE)

    @Test
    fun `an app in the record and frozen is ours`() {
        assertEquals(AppState.Frozen(FreezeMode.SUSPEND, 5), stateOf(suspended, bySuspend, null))
        assertEquals(AppState.Frozen(FreezeMode.DISABLE, 5), stateOf(disabled, byDisable, null))
    }

    @Test
    fun `an app frozen without a record, or in another way, is not ours`() {
        assertEquals(AppState.FrozenElsewhere, stateOf(suspended, null, null))
        assertEquals(AppState.FrozenElsewhere, stateOf(disabled, null, null))
        assertEquals(AppState.FrozenElsewhere, stateOf(disabled, bySuspend, null))
    }

    @Test
    fun `the record alone does not make an app frozen`() {
        assertEquals(AppState.Free, stateOf(free, bySuspend, null))
        assertEquals(AppState.Free, stateOf(free, null, null))
    }

    @Test
    fun `an app that became protected can still be unfrozen`() {
        assertEquals(AppState.Protected(Protection.KEYBOARD), stateOf(free, null, Protection.KEYBOARD))
        assertEquals(AppState.Frozen(FreezeMode.SUSPEND, 5), stateOf(suspended, bySuspend, Protection.KEYBOARD))
    }

    @Test
    fun `the record follows what happened outside`() {
        val record = FreezeRecord() + mapOf(
            "still.frozen" to bySuspend,
            "unfrozen.elsewhere" to bySuspend,
            "other.mode" to byDisable,
            "removed" to bySuspend
        )
        val system =
            mapOf("still.frozen" to suspended, "unfrozen.elsewhere" to free, "other.mode" to suspended, "never.touched" to disabled)
        assertEquals(
            Reconciliation(gone = setOf("removed"), released = setOf("unfrozen.elsewhere", "other.mode")),
            record.reconcile(system)
        )
    }

    @Test
    fun `a hidden app is frozen, by frostnap only when the record says so`() {
        val hidden = free.copy(hidden = true)
        val entry = FrozenApp(FreezeMode.HIDE, since = 5, before = Before(0, 0))
        assertEquals(AppState.Frozen(FreezeMode.HIDE, 5), stateOf(hidden, entry, null))
        assertEquals(AppState.FrozenElsewhere, stateOf(hidden, null, null))
        assertEquals(AppState.Free, stateOf(free, entry, null))
    }
}
