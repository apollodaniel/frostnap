package io.github.apollodaniel.frostnap.core.settings

import io.github.apollodaniel.frostnap.core.access.Ability
import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.core.automation.AutomationSettings
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.screen.Switch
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
    /** The identifier of the profile that the quick settings tile switches. It may be of a profile that is gone. */
    val tileProfile: String? = null,
    /** The first use has not ended. Only a phone without settings starts with it, so a file of before never brings it up. */
    val firstUse: Boolean = false,
    /** The other apps that may start profiles. */
    val automation: AutomationSettings = AutomationSettings(),
    /** With the screen off, nothing happens until the music ends. Without it, only the app that plays is left alone. */
    val waitForMusic: Boolean = false,
    /** The same, while other devices use the connection of the phone. */
    val waitForSharing: Boolean = false,
    /** The same, until the charger is disconnected. Without it, the apps freeze, and there is no Doze. */
    val waitForCharger: Boolean = false,
    /** The app on the screen is not frozen when it turns off. */
    val keepOpenApp: Boolean = true,
    /** How Frostnap gets what an app may not do. */
    val access: AccessKind = AccessKind.SHIZUKU,
    /** The [Switch.id] of what turns off with the screen. Names, so that an older version can read a newer file. */
    val turnOff: Set<String> = emptySet(),
    /** The apps whose notifications wait for the end of Doze. */
    val silentInDoze: Set<String> = emptySet()
) {
    /** The profiles that freeze with the screen. Each one can add to what happens to the phone. */
    private val withScreen: List<Profile> get() = profiles.filter { it.onScreenOff }

    /**
     * Chosen for all, or by a profile. The choice stays when the access changes to one that cannot force Doze, and counts again
     * after it.
     */
    val forcesDoze: Boolean get() = changesSystem && (doze || withScreen.any { it.doze })

    /** The same, for what turns off with the access in use. */
    val turnsOff: Set<String> get() = if (changesSystem) turnOff + withScreen.flatMap { it.turnOff } else emptySet()

    /** The access in use can change more than the apps: Doze, the radios and the notifications. */
    val changesSystem: Boolean get() = Ability.DOZE in access.abilities

    /** Something has to happen when the screen turns off, so Frostnap has to be there to see it. */
    val watchesScreen: Boolean get() = forcesDoze || turnsOff.isNotEmpty() || withScreen.isNotEmpty()

    /** A profile waits for the charger or the battery. */
    val watchesPower: Boolean get() = profiles.any { it.watchesPower }

    /** Android only tells about the screen and the battery to an app that is running, so Frostnap has to be there. */
    val needsService: Boolean get() = watchesScreen || watchesPower

    /** Whoever has a profile does not need help to make the first one. */
    val showsFirstUse: Boolean get() = firstUse && profiles.isEmpty()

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
