package io.github.apollodaniel.frostnap.core.settings

import io.github.apollodaniel.frostnap.core.access.Ability
import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.core.profiles.Profile
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Serializable
enum class ThemeMode {
    @SerialName("system")
    SYSTEM,

    @SerialName("light")
    LIGHT,

    @SerialName("dark")
    DARK
}

/** What the user chose. Every field has a default, so older files stay readable. */
@Serializable
data class Settings(
    val version: Int = CURRENT_VERSION,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val profiles: List<Profile> = emptyList(),
    /** Puts the phone into deep Doze when the screen turns off. */
    val doze: Boolean = false,
    /** How long the screen has to be off before anything happens, in seconds. */
    val screenOffDelay: Int = 0,
    /** A notification each day, to update the apps. */
    val updateReminder: Boolean = false,
    /** When it comes, in minutes after midnight. */
    val updateTime: Int = 20 * 60,
    /** How Frostnap gets what an app may not do. */
    val access: AccessKind = AccessKind.SHIZUKU
) {
    /** The choice stays when the access changes to one that cannot force Doze, and counts again after it. */
    val forcesDoze: Boolean get() = doze && Ability.DOZE in access.abilities

    /** Something has to happen when the screen turns off, so Frostnap has to be there to see it. */
    val watchesScreen: Boolean get() = forcesDoze || profiles.any { it.onScreenOff }

    companion object {
        const val CURRENT_VERSION = 1
    }
}

/** The file could not be read as settings. */
class CorruptSettingsException(cause: Throwable) : Exception("The settings file is not valid", cause)

object SettingsCodec {
    private val json = Json {
        encodeDefaults = true
        // A newer version of the app may have written fields or values this one does not know.
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun encode(settings: Settings): String = json.encodeToString(settings)

    fun decode(text: String): Settings = try {
        json.decodeFromString<Settings>(text)
    } catch (e: SerializationException) {
        throw CorruptSettingsException(e)
    }
}
