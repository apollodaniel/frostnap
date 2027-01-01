package io.github.apollodaniel.frostnap.core.triggers

import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.access.Privilege
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.settings.Settings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TileStateTest {
    private val games = Profile("1", "Games")
    private val settings = Settings(profiles = listOf(games), tileProfile = "1")
    private val ready = AccessState.Ready(Privilege.ADB)

    @Test
    fun `without a profile there is nothing to switch`() {
        assertEquals(TileState.NoProfile, settings.copy(tileProfile = null).tileState(emptySet(), ready))
        assertEquals(TileState.NoProfile, settings.copy(tileProfile = "gone").tileState(setOf("gone"), ready))
    }

    @Test
    fun `it says if the chosen profile is active`() {
        assertEquals(TileState.Ready(games, active = false), settings.tileState(setOf("2"), ready))
        assertEquals(TileState.Ready(games, active = true), settings.tileState(setOf("1", "2"), ready))
    }

    @Test
    fun `without access it says what is missing`() {
        assertEquals(TileState.NoAccess(games, AccessState.NotRunning), settings.tileState(setOf("1"), AccessState.NotRunning))
    }
}
