package io.github.apollodaniel.frostnap.core.updates

private const val MINUTE = 60_000L

/** When the update window closes by itself. Only with the screen off, and all in milliseconds. */
object Quiet {
    const val LIMIT = 5 * MINUTE

    /** A store that stopped in the middle, as without network, may never end its installation. */
    const val LIMIT_INSTALLING = 30 * MINUTE

    /** How long is left at [now]. [last] is when something last happened: the screen turned off, or an installation moved on. */
    fun left(now: Long, last: Long, installing: Boolean): Long =
        (last + (if (installing) LIMIT_INSTALLING else LIMIT) - now).coerceAtLeast(0)
}
