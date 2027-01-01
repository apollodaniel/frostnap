package io.github.apollodaniel.frostnap.core.doze

import kotlinx.serialization.Serializable

/**
 * The restrictions that Android has for apps that distract. They are bits of a number, and other apps use them too, such as the
 * focus mode of some phones.
 */
object Distractions {
    /** Notifications are kept out of sight, without a sound, and come back when it is taken away. */
    const val HIDE_NOTIFICATIONS = 2

    /** There is no such app, or Android did not say. */
    const val UNKNOWN = -1

    private val flags = Regex("""^\s*User 0:.*\bdistractionFlags=(\d+)""", RegexOption.MULTILINE)

    /** Reads `dumpsys package` of one app. */
    fun of(report: String): Int = flags.find(report)?.groupValues?.get(1)?.toIntOrNull() ?: UNKNOWN

    fun hides(flags: Int): Boolean = flags != UNKNOWN && flags and HIDE_NOTIFICATIONS != 0
}

/** The restrictions of each app as they were before Frostnap hid its notifications. It is on the disk while they are hidden. */
@Serializable
data class SilenceRecord(val version: Int = CURRENT_VERSION, val before: Map<String, Int> = emptyMap()) {
    /**
     * With the apps of [now] that are still to be hidden. What is hidden already stays out: it is either in the record, or was
     * hidden by something else, and is not ours to show.
     */
    fun with(now: Map<String, Int>): SilenceRecord =
        copy(before = now.filterValues { it != Distractions.UNKNOWN && !Distractions.hides(it) } - before.keys + before)

    companion object {
        const val CURRENT_VERSION = 1
    }
}
