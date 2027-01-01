package io.github.apollodaniel.frostnap.core.updates

import java.time.LocalTime
import java.time.ZonedDateTime

/** The next time the clock shows [minutes] after midnight, tomorrow if today it already did. */
fun nextReminder(now: ZonedDateTime, minutes: Int): ZonedDateTime {
    val time = LocalTime.MIDNIGHT.plusMinutes(minutes.toLong())
    val today = now.toLocalDate()
    // From the date, and not 24 hours later, because of the days when the clock changes.
    return today.atTime(time).atZone(now.zone).takeIf { it > now } ?: today.plusDays(1).atTime(time).atZone(now.zone)
}
