package io.github.apollodaniel.frostnap.core.screen

/** Reads `dumpsys audio`. Android 12 hides who is playing in the answer of the call, but not in this report. */
object AudioReport {
    private const val HEADER = "PlaybackActivityMonitor dump time:"
    private val player = Regex("""^\s*AudioPlaybackConfiguration\b.*\bu/pid:(\d+)/\d+\b.*\bstate:started\b""")

    /** The Linux users of the apps that are playing, or null when the report ended before that part. */
    fun playing(report: String): Set<Int>? = if (HEADER !in
        report
    ) {
        null
    } else {
        report.lineSequence().mapNotNull { player.find(it)?.groupValues?.get(1)?.toIntOrNull() }.toSet()
    }
}
