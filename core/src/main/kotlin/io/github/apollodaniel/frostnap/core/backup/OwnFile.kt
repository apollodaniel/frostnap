package io.github.apollodaniel.frostnap.core.backup

import io.github.apollodaniel.frostnap.core.automation.AutomationSettings
import io.github.apollodaniel.frostnap.core.freeze.PackageNames
import io.github.apollodaniel.frostnap.core.settings.Settings
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull

/**
 * The backup of Frostnap itself: the settings as they are, so a new option is in it without any change here. [format] goes up only
 * when an older version could no longer make sense of the file. What is frozen at the moment is about the phone, and stays out.
 */
internal object OwnFile {
    const val APP = "io.github.apollodaniel.frostnap"
    private const val FORMAT = 1

    /** In seconds. The longest is the one of EnforceDoze. */
    val DELAYS = 0..300
    private val TIMES = 0 until 24 * 60

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        encodeDefaults = true
        prettyPrint = true
        prettyPrintIndent = "  "
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    @Serializable
    private class Content(val app: String, val format: Int, val settings: Settings)

    /** Without the automation apps, which are allowed on each phone. */
    fun write(settings: Settings): String = json.encodeToString(Content(APP, FORMAT, settings.copy(automation = AutomationSettings())))

    fun read(root: JsonObject): Backup {
        val format = (root["format"] as? JsonPrimitive)?.intOrNull ?: damaged()
        if (format > FORMAT) throw BackupException(BackupProblem.NEWER)
        val settings = try {
            json.decodeFromJsonElement<Content>(root).settings
        } catch (e: SerializationException) {
            damaged(e)
        }
        if (!isValid(settings)) damaged()
        return Backup(BackupSource.FROSTNAP, settings.profiles) {
            // A file never lets an app in, nor changes the access: what is frozen may need the one in use. The person does both here.
            settings.copy(version = it.version, profiles = it.profiles, automation = it.automation, access = it.access, firstUse = false)
        }
    }

    /** The values that the types let through. An option with a range of its own has its line here. */
    private fun isValid(settings: Settings): Boolean = settings.screenOffDelay in DELAYS &&
        settings.updateTime in TIMES &&
        settings.profiles.map { it.id }.let { it.size == it.toSet().size } &&
        settings.profiles.all { it.id.isShort() && it.name.isShort() && it.apps.all(PackageNames::isValid) } &&
        settings.profiles.all { it.belowBattery == null || it.belowBattery in 1..99 } &&
        settings.silentInDoze.all(PackageNames::isValid)
}

/** The longest name of a profile. Android cannot hand a very long text from one app to another. */
const val MAX_TEXT = 200

internal fun String.isShort(): Boolean = isNotBlank() && length <= MAX_TEXT

/** The text of a file with all the [settings]. */
fun backupOf(settings: Settings): String = OwnFile.write(settings)
