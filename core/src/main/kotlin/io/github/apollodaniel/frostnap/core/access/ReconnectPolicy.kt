package io.github.apollodaniel.frostnap.core.access

/** How long to wait before connecting again after the service is lost, and when to stop trying. */
class ReconnectPolicy(private val delaysMs: List<Long> = listOf(0, 1_000, 3_000)) {
    private var failures = 0

    /** The wait before the next try in milliseconds, or null when it is time to give up. */
    fun nextDelay(): Long? = delaysMs.getOrNull(failures++)

    /** Call it when a connection works, or when the user asks to try again. */
    fun reset() {
        failures = 0
    }
}
