package io.github.apollodaniel.frostnap.core.doze

import io.github.apollodaniel.frostnap.core.storage.JsonFile
import java.time.LocalDate
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DozeStatsTest {
    private val today = LocalDate.of(2026, 9, 21)

    @Test
    fun `doze is counted without its maintenance windows`() {
        val stats = DozeStats().turnedOff(1_000, 80, today)
            .change { it.at(2_000, 80).enterDoze(2_000) }
            .change { it.at(12_000, 79).leaveDoze(12_000, toWindow = true) }
            .change { it.at(15_000, 79).enterDoze(15_000).enterDoze(16_000) }
            .change { it.at(25_000, 78).leaveDoze(25_000, toWindow = false).leaveDoze(26_000, toWindow = true) }
            .change { it.at(31_000, 77) }
            .close(today)
        assertEquals(listOf(today to DozeTotals(30_000, 20_000, 1, 3, 30_000)), stats.newest)
        assertNull(stats.open)
    }

    @Test
    fun `with the charger at any moment, the battery does not count`() {
        val open = DozeStats().turnedOff(0, 50, today)
        assertEquals(DozeTotals(screenOff = 9), open.change { it.at(5, null).at(9, 48) }.close(today).total)
        assertEquals(DozeTotals(screenOff = 9), open.change { it.at(9, 60) }.close(today).total)
        assertEquals(DozeTotals(screenOff = 9), DozeStats().turnedOff(0, null, today).change { it.at(9, 40) }.close(today).total)
    }

    @Test
    fun `a period that nobody closed counts until the last thing seen`() {
        val stats = DozeStats().turnedOff(1_000, 80, today).change { it.at(5_000, 79).enterDoze(5_000) }
            .turnedOff(100, 70, today)
        assertEquals(DozeTotals(4_000, 0, 0, 1, 4_000), stats.total)
        assertEquals(OpenPeriod(100, level = 70), stats.open)
    }

    @Test
    fun `only the last 30 days stay`() {
        val one = DozeTotals(doze = 1)
        val days = listOf(-30L, -29L, 0L, 3L).associate { today.plusDays(it).toEpochDay() to one }
        val stats = DozeStats(days = days).close(today)
        assertEquals(listOf(today, today.minusDays(29)), stats.newest.map { it.first })
        assertEquals(2, stats.total.doze)
    }

    @Test
    fun `nothing open is nothing to change`() {
        assertEquals(DozeStats(), DozeStats().change { it.at(5, 5) }.close(today))
        assertEquals(LocalDate.of(1969, 12, 31), DozeStats.dayOf(0, ZoneId.of("America/Sao_Paulo")))
    }

    @Test
    fun `the file goes and comes back`() {
        val file = JsonFile(DozeStats.serializer())
        val stats = DozeStats(days = mapOf(5L to DozeTotals(1, 2, 3, 4, 5))).turnedOff(0, null, LocalDate.ofEpochDay(5))
        assertEquals(stats, file.decode(file.encode(stats)))
    }
}
