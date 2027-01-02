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
    /** The profiles that were not active before it, and that are unfrozen when the screen turns on. */
    val activated: Set<String> = emptySet(),
    val doze: DozeOutcome = DozeOutcome.OFF,
    /** Since when the phone is in Doze. Null while it is awake. */
    val dozeSince: Long? = null,
    /** How long the phone was in Doze before that, in milliseconds. */
    val dozeTime: Long = 0,
    /** When the screen turned on, or null until then. */
    val ended: Long? = null,
    /** Shizuku was not there, or stopped in the middle, and what was missing could not be done. */
    val noAccess: Boolean = false,
    /** Android did not say which apps are in use, so none was frozen. */
    val useUnknown: Boolean = false,
    /** What it waited for, in that order. */
    val held: Set<HoldReason> = emptySet(),
    /** The [Switch.id] of each thing that was turned off. */
    val turnedOff: Set<String> = emptySet(),
    /** The ones that Android did not change. */
    val notTurnedOff: Set<String> = emptySet()
) {
    val isOpen: Boolean get() = ended == null

    /** Something has to be undone when the screen turns on. */
    val hasToUndo: Boolean
        get() = isOpen && (activated.isNotEmpty() || askedForDoze)

    val askedForDoze: Boolean get() = doze == DozeOutcome.ASKED || doze == DozeOutcome.ENTERED

    /** Before it ended, or before the access was lost. */
    val didSomething: Boolean get() = frozen.isNotEmpty() || turnedOff.isNotEmpty()

    /** Nothing to tell, and nothing to undo. */
    val isEmpty: Boolean
        get() = frozen.isEmpty() && skipped.isEmpty() && failed.isEmpty() && activated.isEmpty() && doze == DozeOutcome.OFF &&
            !noAccess && !useUnknown && held.isEmpty() && turnedOff.isEmpty() && notTurnedOff.isEmpty()

    /** The phone left Doze. A clock that was set back counts as no time. */
    fun awake(now: Long): ScreenOffRun = copy(dozeTime = dozeTime + (dozeSince?.let { now - it } ?: 0).coerceAtLeast(0), dozeSince = null)

    /** The screen turned on, and until then Frostnap was there to see it. */
    fun end(now: Long): ScreenOffRun = awake(now).copy(doze = interrupted(), ended = now)

    /** Frostnap was closed in the middle, so nobody knows how long the last Doze was. */
    fun endUnseen(now: Long): ScreenOffRun = copy(doze = interrupted(), dozeSince = null, ended = now)

    /** Asked for and never confirmed. */
    private fun interrupted() = if (doze == DozeOutcome.ASKED) DozeOutcome.INTERRUPTED else doze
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
