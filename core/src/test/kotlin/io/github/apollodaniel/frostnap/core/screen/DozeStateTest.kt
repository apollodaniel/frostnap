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
    fun `a run has something to undo until the screen turns on`() {
        val run = ScreenOffRun(at = 1)
        assertFalse(run.hasToUndo)
        assertTrue(run.copy(doze = DozeOutcome.ASKED).hasToUndo)
        assertTrue(run.copy(activated = setOf("1")).hasToUndo)
        assertFalse(run.copy(activated = setOf("1")).end(5).hasToUndo)
        for (outcome in listOf(
            DozeOutcome.INTERRUPTED,
            DozeOutcome.FAILED,
            DozeOutcome.CHARGING
        )) {
            assertFalse(run.copy(doze = outcome).hasToUndo)
        }
    }

    @Test
    fun `only the time in doze counts`() {
        val run = ScreenOffRun(at = 1, doze = DozeOutcome.ENTERED, dozeSince = 10)
        assertEquals(20, run.awake(30).dozeTime)
        assertEquals(25, run.awake(30).copy(dozeSince = 100).end(105).dozeTime)
        assertEquals(20, run.awake(30).end(900).dozeTime)
        assertEquals(20, run.awake(30).copy(dozeSince = 100).endUnseen(900).dozeTime)
        assertEquals(0, run.awake(5).dozeTime)
    }

    @Test
    fun `what was never confirmed did not happen`() {
        val run = ScreenOffRun(at = 1, doze = DozeOutcome.ASKED)
        assertEquals(DozeOutcome.INTERRUPTED, run.end(5).doze)
        assertEquals(DozeOutcome.INTERRUPTED, run.endUnseen(5).doze)
    }
}
