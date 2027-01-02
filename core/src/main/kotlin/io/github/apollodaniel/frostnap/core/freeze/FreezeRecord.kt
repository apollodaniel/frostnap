package io.github.apollodaniel.frostnap.core.freeze

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Serializable
enum class FreezeMode {
    /** Installed, gray, and cannot open. */
    @SerialName("suspend")
    SUSPEND,

    /** Out of sight until it is unfrozen. */
    @SerialName("disable")
    DISABLE,

    /** As if it was not installed, also for the other apps. Its data stays. */
    @SerialName("hide")
    HIDE
}

/**
 * What an app was like before Frostnap changed it, with the numbers of Android.
 *
 * [background] is the `AppOpsManager.MODE_*` of running in the background, and [enabled] the
 * `PackageManager.COMPONENT_ENABLED_STATE_*` of the app.
 */
@Serializable
data class Before(val background: Int, val enabled: Int)

/** [byHand] tells an app frozen on its own from one that a profile froze: only the second goes back with the profile. */
@Serializable
data class FrozenApp(val mode: FreezeMode, val since: Long, val before: Before, val byHand: Boolean = true)

/**
 * Every app Frostnap froze, by package name, and the identifiers of the profiles that are active.
 * It is written before the apps are frozen, and the [window] before they are unfrozen for it.
 */
@Serializable
data class FreezeRecord(
    val version: Int = CURRENT_VERSION,
    val apps: Map<String, FrozenApp> = emptyMap(),
    val active: Set<String> = emptySet(),
    /** Out of [active], the ones that are only there until the screen turns on, next to the one that the person chose. */
    val byScreen: Set<String> = emptySet(),
    /** Null while it is closed. */
    val window: UpdateWindow? = null,
    /** Free only until the person leaves them, and how each one freezes again. They are here from before they are unfrozen until they are frozen. */
    val opened: Map<String, PausedApp> = emptyMap()
) {
    operator fun plus(entries: Map<String, FrozenApp>) = copy(apps = apps + entries)

    operator fun minus(packageNames: Set<String>) = copy(apps = apps - packageNames)

    fun without(profiles: Set<String>) = copy(active = active - profiles, byScreen = byScreen - profiles)

    companion object {
        const val CURRENT_VERSION = 1
    }
}

/** The file could not be read as a record. */
class CorruptRecordException(cause: Throwable) : Exception("The record of frozen apps is not valid", cause)

object FreezeRecordCodec {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(record: FreezeRecord): String = json.encodeToString(record)

    fun decode(text: String): FreezeRecord = try {
        json.decodeFromString<FreezeRecord>(text)
    } catch (e: SerializationException) {
        throw CorruptRecordException(e)
    }
}
