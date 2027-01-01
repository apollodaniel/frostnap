package io.github.apollodaniel.frostnap.core.usage

import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.AppState
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** When an app was last used, as far as Android remembers. */
sealed interface LastUse {
    val days: Int

    data class Ago(override val days: Int) : LastUse

    /** Not once since it was installed, [days] ago. */
    data class Never(override val days: Int) : LastUse

    /** Android began to remember [days] ago, after the app was installed, and has not seen it in use. */
    data class Before(override val days: Int) : LastUse
}

/** The times are in milliseconds, and the days are those of the calendar. [used] is 0 for an app that was not seen in use. */
fun lastUseOf(installed: Long, used: Long, remembersSince: Long, now: Long, zone: ZoneId): LastUse {
    fun day(time: Long) = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()

    // The clock of the phone may have been changed.
    fun daysSince(time: Long) = ChronoUnit.DAYS.between(day(time), day(now)).coerceAtLeast(0).toInt()
    return when {
        used > 0 -> LastUse.Ago(daysSince(used))
        installed >= remembersSince -> LastUse.Never(daysSince(installed))
        else -> LastUse.Before(daysSince(remembersSince))
    }
}

/**
 * The apps that can be frozen and that the person would hardly miss, the ones not used for longest first.
 *
 * An app that is new, or about which Android remembers too little, is not one of them. Neither are those of the system,
 * because others may need them in ways that do not count as use.
 */
fun List<AppItem>.rarelyUsed(uses: Map<String, LastUse>): List<AppItem> = filter { it.state == AppState.Free && !it.system }
    .mapNotNull { app -> uses[app.name]?.let { app to it.days } }
    .filter { (_, days) -> days >= RARE_AFTER_DAYS }
    .sortedWith(compareBy({ (_, days) -> -days }, { (app, _) -> app.label.lowercase() }))
    .take(MOST_SUGGESTED)
    .map { (app, _) -> app }

private const val RARE_AFTER_DAYS = 30

/** More than this is a list to read, and no help to choose. */
private const val MOST_SUGGESTED = 10
