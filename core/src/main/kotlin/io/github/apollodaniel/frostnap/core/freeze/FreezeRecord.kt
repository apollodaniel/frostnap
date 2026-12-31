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
    DISABLE
}

/**
 * What an app was like before Frostnap changed it, with the numbers of Android.
 *
 * [background] is the `AppOpsManager.MODE_*` of running in the background, and [enabled] the
 * `PackageManager.COMPONENT_ENABLED_STATE_*` of the app.
 */
@Serializable
data class Before(val background: Int, val enabled: Int)

@Serializable
data class FrozenApp(val mode: FreezeMode, val since: Long, val before: Before)

/** Every app Frostnap froze, by package name. It is written before the app is frozen. */
@Serializable
data class FreezeRecord(val version: Int = CURRENT_VERSION, val apps: Map<String, FrozenApp> = emptyMap()) {
    operator fun plus(entry: Pair<String, FrozenApp>) = copy(apps = apps + entry)

    operator fun minus(packageName: String) = copy(apps = apps - packageName)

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
