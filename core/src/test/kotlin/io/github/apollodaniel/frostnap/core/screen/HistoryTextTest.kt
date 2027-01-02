package io.github.apollodaniel.frostnap.core.screen

import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class HistoryTextTest {
    private val full = ScreenOffRun(
        at = 1_790_000_000_123,
        frozen = setOf("com.example.game", "com.example.chat"),
        skipped = mapOf("com.example.music" to SkipReason.PLAYING),
        failed = mapOf("com.example.phone" to "PROTECTED"),
        activated = setOf("my secret profile"),
        doze = DozeOutcome.ENTERED,
        dozeTime = 65_000,
        ended = 1_790_000_100_000,
        held = setOf(HoldReason.CALL, HoldReason.ACCESS)
    )

    @Test
    fun `it has package names, times and results, and nothing else`() {
        val expected = """
            off: 2026-09-21T14:13:20Z
            on: 2026-09-21T14:15:00Z
            Waited CALL
            Waited ACCESS
            com.example.chat DONE
            com.example.game DONE
            com.example.music PLAYING
            com.example.phone PROTECTED
            Doze ENTERED
            Doze time: 65 s
        """.trimIndent() + "\n"
        val text = History(runs = listOf(full)).toText(ZoneOffset.UTC)
        assertEquals(expected, text)
        assertFalse("secret" in text)
    }

    @Test
    fun `an open run has no end, and each run is a block`() {
        val open = ScreenOffRun(at = 0, doze = DozeOutcome.ENTERED, dozeSince = 1_000, noAccess = true, useUnknown = true)
        val text = History(runs = listOf(open, open.copy(dozeSince = null))).toText(ZoneId.of("America/Sao_Paulo"))
        val first = "off: 1969-12-31T21:00:00-03:00\nNO_ACCESS\nUSE_UNKNOWN\nDoze ENTERED\nDoze since: 1969-12-31T21:00:01-03:00\n"
        assertEquals("$first\n${first.lines().filter { "since" !in it }.joinToString("\n")}", text)
    }

    @Test
    fun `no history is no text`() = assertEquals("", History().toText(ZoneOffset.UTC))
}
