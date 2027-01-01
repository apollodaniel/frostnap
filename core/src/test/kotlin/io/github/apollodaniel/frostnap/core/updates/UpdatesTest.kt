package io.github.apollodaniel.frostnap.core.updates

import java.time.ZonedDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class UpdatesTest {
    private val evening = 20 * 60

    private fun next(now: String, minutes: Int = evening) = nextReminder(ZonedDateTime.parse(now), minutes).toString()

    @Test
    fun `the reminder comes today, or tomorrow when the time has passed`() {
        assertEquals("2030-05-10T20:00Z", next("2030-05-10T19:59:59Z"))
        assertEquals("2030-05-11T20:00Z", next("2030-05-10T20:00:00Z"))
        assertEquals("2031-01-01T00:00Z", next("2030-12-31T23:59:00Z", minutes = 0))
    }

    @Test
    fun `the reminder keeps its time when the clock changes`() {
        assertEquals("2030-03-31T20:00+02:00[Europe/Paris]", next("2030-03-30T20:00+01:00[Europe/Paris]"))
        // There is no 2:30 on that day.
        assertEquals("2030-03-31T03:30+02:00[Europe/Paris]", next("2030-03-30T12:00+01:00[Europe/Paris]", minutes = 150))
    }

    @Test
    fun `the window closes 5 minutes after the last thing that happened`() {
        assertEquals(300_000, Quiet.left(now = 1_000, last = 1_000, installing = false))
        assertEquals(1, Quiet.left(now = 300_999, last = 1_000, installing = false))
        assertEquals(0, Quiet.left(now = 400_000, last = 1_000, installing = false))
    }

    @Test
    fun `an installation that goes on keeps the window open, but not forever`() {
        assertEquals(1_500_000, Quiet.left(now = 300_000, last = 0, installing = true))
        assertEquals(0, Quiet.left(now = 1_800_000, last = 0, installing = true))
    }
}
