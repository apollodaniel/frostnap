package io.github.apollodaniel.frostnap.core.access

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AccessKindTest {
    @Test
    fun `before it is ready, an access can do what it always could`() {
        assertEquals(setOf(Ability.FREEZE, Ability.DOZE), AccessKind.SHIZUKU.abilitiesIn(AccessState.Connecting))
        assertEquals(setOf(Ability.FREEZE, Ability.DOZE, Ability.HIDE), AccessKind.ROOT.abilitiesIn(AccessState.Failed))
        for (owner in listOf(AccessKind.DHIZUKU, AccessKind.OWNER)) {
            assertEquals(setOf(Ability.FREEZE, Ability.HIDE), owner.abilitiesIn(AccessState.Connecting))
        }
    }

    @Test
    fun `shizuku started by root can do the same as root`() {
        assertEquals(AccessKind.ROOT.abilities, AccessKind.SHIZUKU.abilitiesIn(AccessState.Ready(Privilege.ROOT)))
    }
}
