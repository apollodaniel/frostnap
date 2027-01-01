package io.github.apollodaniel.frostnap.core.screen

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DozeStateTest {
    @Test
    fun `a maintenance moment is not taken for idle`() {
        assertEquals(DozeState.IDLE_MAINTENANCE, DozeState.of("IDLE_MAINTENANCE\n"))
        assertEquals(DozeState.IDLE, DozeState.of("IDLE\n"))
        assertEquals(DozeState.IDLE_PENDING, DozeState.of("IDLE_PENDING"))
    }

    @Test
    fun `only idle and its maintenance are deep`() {
        assertEquals(setOf(DozeState.IDLE, DozeState.IDLE_MAINTENANCE), DozeState.entries.filter { it.isDeep }.toSet())
    }

    @Test
    fun `anything else is unknown`() {
        for (answer in listOf("", "idle", "NOT IDLE", "Unable to go deep idle; stopped at ACTIVE", "IDLE IDLE", "OVERRIDE")) {
            assertNull(DozeState.of(answer), answer)
        }
    }

    @Test
    fun `a run is open while doze may be forced`() {
        val run = ScreenOffRun(at = 1, doze = DozeOutcome.ASKED)
        assertTrue(run.isOpen)
        assertTrue(run.copy(doze = DozeOutcome.ENTERED, dozeSince = 2).isOpen)
        assertFalse(run.copy(doze = DozeOutcome.ENTERED, dozeSince = 2, dozeUntil = 9).isOpen)
        for (outcome in listOf(DozeOutcome.OFF, DozeOutcome.INTERRUPTED, DozeOutcome.FAILED)) assertFalse(run.copy(doze = outcome).isOpen)
    }
}
