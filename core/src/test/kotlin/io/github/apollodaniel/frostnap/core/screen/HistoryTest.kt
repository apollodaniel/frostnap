package io.github.apollodaniel.frostnap.core.screen

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HistoryTest {
    private val run = ScreenOffRun(
        at = 10,
        frozen = setOf("com.game"),
        skipped = mapOf("com.music" to SkipReason.PLAYING),
        failed = mapOf("com.chat" to "REFUSED"),
        doze = DozeOutcome.ENTERED,
        dozeSince = 12
    )

    @Test
    fun `the newest comes first and the oldest leaves`() {
        val history = (1L..History.LIMIT + 5L).fold(History()) { history, at -> history.with(ScreenOffRun(at)) }
        assertEquals(History.LIMIT, history.runs.size)
        assertEquals(History.LIMIT + 5L, history.runs.first().at)
        assertEquals(6L, history.runs.last().at)
    }

    @Test
    fun `a run that goes on takes its own place`() {
        val history = History().with(run).with(ScreenOffRun(20)).with(run.copy(dozeUntil = 30))
        assertEquals(listOf(20L, 10L), history.runs.map { it.at })
        assertEquals(18L, history.runs.last().dozeTime)
    }

    @Test
    fun `the time in doze needs both ends`() {
        assertNull(run.dozeTime)
        assertNull(ScreenOffRun(1, dozeUntil = 5).dozeTime)
        assertEquals(0L, run.copy(dozeUntil = 5).dozeTime)
    }

    @Test
    fun `a run with nothing to tell is empty`() {
        assertTrue(ScreenOffRun(1).isEmpty)
        assertFalse(run.isEmpty)
        assertFalse(ScreenOffRun(1, noAccess = true).isEmpty)
        assertFalse(ScreenOffRun(1, doze = DozeOutcome.FAILED).isEmpty)
    }

    @Test
    fun `it comes back from the disk as it was`() {
        val history = History().with(run)
        assertEquals(history, HistoryCodec.decode(HistoryCodec.encode(history)))
        assertEquals(History(), HistoryCodec.decode("""{"later":1}"""))
        assertThrows(CorruptHistoryException::class.java) { HistoryCodec.decode("[") }
    }
}
