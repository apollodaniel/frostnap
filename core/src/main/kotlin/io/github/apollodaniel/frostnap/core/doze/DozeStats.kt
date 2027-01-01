package io.github.apollodaniel.frostnap.core.doze

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.Serializable

/** One or more times with the screen off, added up. Times are in milliseconds. */
@Serializable
data class DozeTotals(
    val screenOff: Long = 0,
    /** Deep Doze, without the maintenance windows. */
    val doze: Long = 0,
    /** How many times Android let the apps work for a moment in the middle of Doze. */
    val windows: Int = 0,
    /** In percent, and only from the times without the charger. */
    val battery: Int = 0,
    /** How long the screen was off in those times. */
    val onBattery: Long = 0
) {
    operator fun plus(other: DozeTotals) = DozeTotals(
        screenOff + other.screenOff,
        doze + other.doze,
        windows + other.windows,
        battery + other.battery,
        onBattery + other.onBattery
    )
}

/**
 * The time with the screen off that is not over. The times come from a clock that only goes forward, and that starts again
 * with the phone.
 */
@Serializable
data class OpenPeriod(
    val since: Long,
    /** The last time something was written here. */
    val seen: Long = since,
    /** The level when the screen turned off, or null if the charger was connected at any moment. */
    val level: Int?,
    /** The last level that was read. */
    val lastLevel: Int? = level,
    val dozeSince: Long? = null,
    val doze: Long = 0,
    val windows: Int = 0
) {
    fun at(now: Long, level: Int?): OpenPeriod =
        copy(seen = maxOf(seen, now), level = if (level == null) null else this.level, lastLevel = level ?: lastLevel)

    fun enterDoze(now: Long): OpenPeriod = copy(dozeSince = dozeSince ?: now)

    fun leaveDoze(now: Long, toWindow: Boolean): OpenPeriod = if (dozeSince == null) {
        this
    } else {
        copy(dozeSince = null, doze = doze + (now - dozeSince).coerceAtLeast(0), windows = windows + if (toWindow) 1 else 0)
    }

    /** Up to the last time something was seen. */
    fun totals(): DozeTotals {
        val off = (seen - since).coerceAtLeast(0)
        // A level that went up means that the charger was there, even if nobody saw it.
        val used = if (level == null || lastLevel == null) null else (level - lastLevel).takeIf { it >= 0 }
        return DozeTotals(off, doze, windows, used ?: 0, if (used == null) 0 else off)
    }
}

/** What Doze did in the last days. Each time with the screen off counts for the day in which it ended, as a night does. */
@Serializable
data class DozeStats(
    val version: Int = CURRENT_VERSION,
    /** By the number of the day since 1970. */
    val days: Map<Long, DozeTotals> = emptyMap(),
    val open: OpenPeriod? = null
) {
    val total: DozeTotals get() = days.values.fold(DozeTotals(), DozeTotals::plus)

    /** The newest first. */
    val newest: List<Pair<LocalDate, DozeTotals>>
        get() = days.toSortedMap(reverseOrder()).map { (day, totals) -> LocalDate.ofEpochDay(day) to totals }

    /** The screen turned off. A period that was open belongs to a process that ended, and what it saw until then counts. */
    fun turnedOff(now: Long, level: Int?, today: LocalDate): DozeStats = close(today).copy(open = OpenPeriod(now, level = level))

    fun change(change: (OpenPeriod) -> OpenPeriod): DozeStats = copy(open = open?.let(change))

    /** Adds the open period to [today], and forgets what is too old. */
    fun close(today: LocalDate): DozeStats {
        val day = today.toEpochDay()
        val added = open?.let { days + (day to (days[day] ?: DozeTotals()) + it.totals()) } ?: days
        // A clock that was ahead left days that did not come yet. They would never become old.
        return copy(days = added.filterKeys { it in day - KEPT_DAYS + 1..day }, open = null)
    }

    companion object {
        const val CURRENT_VERSION = 1
        const val KEPT_DAYS = 30

        fun dayOf(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    }
}
