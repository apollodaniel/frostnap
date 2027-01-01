package io.github.apollodaniel.frostnap.core.access

import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.screen.DozeState
import io.github.apollodaniel.frostnap.core.settings.Settings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OwnerTest {
    private val owners = listOf(AccessKind.OWNER, AccessKind.DHIZUKU)

    @Test
    fun `an owner hides what should be disabled, and the others do as asked`() {
        for (kind in AccessKind.entries) {
            val disabled = if (kind in owners) FreezeMode.HIDE else FreezeMode.DISABLE
            assertEquals(disabled, FreezeMode.DISABLE.with(kind.abilities))
            assertEquals(FreezeMode.SUSPEND, FreezeMode.SUSPEND.with(kind.abilities))
            assertEquals(FreezeMode.HIDE, FreezeMode.HIDE.with(kind.abilities))
        }
    }

    @Test
    fun `nothing that an owner froze is left for another access, nor the other way around`() {
        for (owner in owners) {
            for (shell in listOf(AccessKind.SHIZUKU, AccessKind.ROOT)) {
                assertEquals(FreezeMode.entries.toSet(), cannotUndo(owner, shell))
                assertEquals(FreezeMode.entries.toSet(), cannotUndo(shell, owner))
            }
        }
    }

    @Test
    fun `with an owner, the screen is only watched for the profiles`() {
        val settings = Settings(doze = true)
        assertTrue(settings.forcesDoze)
        for (owner in owners) {
            assertFalse(settings.copy(access = owner).watchesScreen)
            assertTrue(settings.copy(access = owner, profiles = listOf(Profile("1", "Night", onScreenOff = true))).watchesScreen)
        }
        assertNull(DozeState.of(DozeState.UNAVAILABLE))
    }
}
