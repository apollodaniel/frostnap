package io.github.apollodaniel.frostnap.core.screen

import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Why an app of the profile was left alone. */
@Serializable
enum class SkipReason {
    @SerialName("in_use")
    IN_USE,

    @SerialName("playing")
    PLAYING
}

@Serializable
enum class DozeOutcome {
    /** The person did not choose it. */
    @SerialName("off")
    OFF,

    /** Asked for, without an answer yet. It is on the disk before Android is asked. */
    @SerialName("asked")
    ASKED,

    @SerialName("entered")
    ENTERED,

    /** The screen turned on before it. */
    @SerialName("interrupted")
    INTERRUPTED,

    /** With the charger connected, Android wakes up by itself. */
    @SerialName("charging")
    CHARGING,

    @SerialName("failed")
    FAILED
}

/** What happened from one time the screen turned off until it turned on. Apps are package names. */
@Serializable
data class ScreenOffRun(
    val at: Long,
    val frozen: Set<String> = emptySet(),
    val skipped: Map<String, SkipReason> = emptyMap(),
    /** The name of the [FreezeResult] of each one. */
    val failed: Map<String, String> = emptyMap(),
    val doze: DozeOutcome = DozeOutcome.OFF,
    val dozeSince: Long? = null,
    val dozeUntil: Long? = null,
    /** Shizuku was not there, so nothing could be done. */
    val noAccess: Boolean = false
) {
    /** Doze may still be forced because of this one. */
    val isOpen: Boolean get() = dozeUntil == null && (doze == DozeOutcome.ASKED || doze == DozeOutcome.ENTERED)

    /** In milliseconds, or null when Doze did not start or did not end yet. A clock that was set back gives zero. */
    val dozeTime: Long? get() = dozeSince?.let { since -> dozeUntil?.let { (it - since).coerceAtLeast(0) } }

    /** Nothing to tell: no app was touched and Doze was not asked for. */
    val isEmpty: Boolean
        get() = frozen.isEmpty() && skipped.isEmpty() && failed.isEmpty() && doze == DozeOutcome.OFF && !noAccess
}

/** The last runs, the newest first. */
@Serializable
data class History(val version: Int = CURRENT_VERSION, val runs: List<ScreenOffRun> = emptyList()) {
    /** In the place of the run that began at the same time, or as the newest. */
    fun with(run: ScreenOffRun): History {
        if (runs.any { it.at == run.at }) return copy(runs = runs.map { if (it.at == run.at) run else it })
        return copy(runs = (listOf(run) + runs).take(LIMIT))
    }

    companion object {
        const val CURRENT_VERSION = 1
        const val LIMIT = 100
    }
}

/** The file could not be read as a history. */
class CorruptHistoryException(cause: Throwable) : Exception("The history is not valid", cause)

object HistoryCodec {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun encode(history: History): String = json.encodeToString(history)

    fun decode(text: String): History = try {
        json.decodeFromString<History>(text)
    } catch (e: SerializationException) {
        throw CorruptHistoryException(e)
    }
}
