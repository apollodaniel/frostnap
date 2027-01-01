package io.github.apollodaniel.frostnap.core.access

import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AccessChangeTest {
    @Test
    fun `root can undo all that shizuku did`() {
        assertEquals(emptySet<FreezeMode>(), cannotUndo(AccessKind.SHIZUKU, AccessKind.ROOT))
        assertEquals(emptySet<FreezeMode>(), cannotUndo(AccessKind.ROOT, AccessKind.ROOT))
    }

    @Test
    fun `shizuku cannot bring back a hidden app`() {
        assertEquals(setOf(FreezeMode.HIDE), cannotUndo(AccessKind.ROOT, AccessKind.SHIZUKU))
    }

    @Test
    fun `the device owner and the shell cannot undo each other`() {
        val all = FreezeMode.entries.toSet()
        assertEquals(all, cannotUndo(AccessKind.SHIZUKU, AccessKind.DHIZUKU))
        assertEquals(all, cannotUndo(AccessKind.OWNER, AccessKind.ROOT))
        assertEquals(all, cannotUndo(AccessKind.DHIZUKU, AccessKind.OWNER))
    }

    @Test
    fun `root is suggested where there is one`() {
        assertEquals(AccessKind.ROOT, suggestedAccess(hasRoot = true))
        assertEquals(AccessKind.SHIZUKU, suggestedAccess(hasRoot = false))
    }
}
