package io.github.apollodaniel.frostnap.core.settings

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
    /** With the screen off, nothing happens until the music ends. Without it, only the app that plays is left alone. */
    val waitForMusic: Boolean = false,
    /** The same, while other devices use the connection of the phone. */
    val waitForSharing: Boolean = false,
    /** The same, until the charger is disconnected. Without it, the apps freeze, and there is no Doze. */
    val waitForCharger: Boolean = false,
    /** The app on the screen is not frozen when it turns off. */
    val keepOpenApp: Boolean = true
) {
    /** Something has to happen when the screen turns off, so Frostnap has to be there to see it. */
    val watchesScreen: Boolean get() = doze || profiles.any { it.onScreenOff }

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
