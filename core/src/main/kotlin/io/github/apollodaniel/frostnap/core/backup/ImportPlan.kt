package io.github.apollodaniel.frostnap.core.backup

import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.core.settings.SettingsCodec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** An option of Frostnap that changes, by its name in the settings file. */
enum class ChangedOption(internal val field: String?) {
    DOZE("doze"),
    DELAY("screenOffDelay"),
    REMINDER("updateReminder"),
    REMINDER_TIME("updateTime"),
    THEME("theme"),
    COLORS("dynamicColor"),
    MUSIC("waitForMusic"),
    SHARING("waitForSharing"),
    CHARGER("waitForCharger"),
    OPEN_APP("keepOpenApp"),
    TILE("tileProfile"),
    TURN_OFF("turnOff"),
    SILENT("silentInDoze"),

    /** Any that has no line above, so that no change goes without notice. */
    OTHER(null)
}

enum class ProfileFate {
    NEW,

    /** In the place of the one with the same identifier. */
    REPLACES,

    /** The phone already has it. */
    SAME,

    /** Different from the one on the phone, which is active and stays: to change it would freeze or unfreeze apps. */
    KEPT
}

data class PlannedProfile(val profile: Profile, val fate: ProfileFate)

/** What the import would do, and what it cannot do. Nothing has changed yet. */
data class ImportPlan(
    val source: BackupSource,
    /** The settings as they become. */
    val settings: Settings,
    val profiles: List<PlannedProfile>,
    val options: Set<ChangedOption>,
    val missing: Set<Missing>,
    val unknown: Set<String>,
    /** They are in the profiles all the same, for when they are installed again. */
    val notInstalled: Set<String>
) {
    val changesNothing: Boolean get() = options.isEmpty() && profiles.none { it.fate == ProfileFate.NEW || it.fate == ProfileFate.REPLACES }
}

/** Takes nothing away from [now]. The profiles in [active] do not change, so the import never freezes or unfreezes an app. */
fun Backup.plan(now: Settings, active: Set<String>, installed: Set<String>): ImportPlan {
    val planned = if (source == BackupSource.FROSTNAP) planOwn(now.profiles, active) else planOthers(now.profiles)
    val byId = now.profiles.associateBy { it.id }
    val coming = planned.filter { it.fate == ProfileFate.NEW || it.fate == ProfileFate.REPLACES }.map { it.profile }
    val profiles = if (source == BackupSource.FROSTNAP) {
        // In the order of the file, so that the same settings come back as they were.
        val inFile = planned.map { if (it.fate == ProfileFate.KEPT) byId.getValue(it.profile.id) else it.profile }
        val ids = inFile.map { it.id }.toSet()
        inFile + now.profiles.filter { it.id !in ids }
    } else {
        now.profiles + coming
    }
    val settings = options(now).copy(profiles = profiles)
    return ImportPlan(
        source = source,
        settings = settings,
        profiles = planned,
        options = changes(now, settings),
        missing = missing,
        unknown = unknown,
        notInstalled = planned.flatMap { it.profile.apps }.toSet() - installed
    )
}

private fun Backup.planOwn(now: List<Profile>, active: Set<String>): List<PlannedProfile> {
    val byId = now.associateBy { it.id }
    return profiles.map { profile ->
        val fate = when {
            profile.id !in byId -> ProfileFate.NEW
            byId[profile.id] == profile -> ProfileFate.SAME
            profile.id in active -> ProfileFate.KEPT
            else -> ProfileFate.REPLACES
        }
        PlannedProfile(profile, fate)
    }
}

/** The same file can come twice, and two tags can have the same name. */
private fun Backup.planOthers(now: List<Profile>): List<PlannedProfile> {
    val names = now.map { it.name }.toMutableSet()
    return profiles.map { profile ->
        // The color and the mode may have been changed here since the first time.
        if (now.any { it.apps == profile.apps && it.name.isVariantOf(profile.name) }) {
            PlannedProfile(profile, ProfileFate.SAME)
        } else {
            val free = generateSequence(2) { it + 1 }.map { "${profile.name} $it" }
            val name = profile.name.takeIf { it !in names } ?: free.first { it !in names }
            names += name
            PlannedProfile(profile.copy(name = name), ProfileFate.NEW)
        }
    }
}

/** "Games 2" is what "Games" becomes when the name is taken. */
private fun String.isVariantOf(name: String) = this == name || (startsWith("$name ") && drop(name.length + 1).toIntOrNull() != null)

private fun changes(before: Settings, after: Settings): Set<ChangedOption> {
    val old = fieldsOf(before)
    val new = fieldsOf(after)
    val changed = (old.keys + new.keys).filter { it !in NOT_OPTIONS && old[it] != new[it] }
    return changed.map { field -> ChangedOption.entries.firstOrNull { it.field == field } ?: ChangedOption.OTHER }.toSortedSet()
}

private fun fieldsOf(settings: Settings) = Json.parseToJsonElement(SettingsCodec.encode(settings)).jsonObject

private val NOT_OPTIONS = setOf("version", "profiles", "firstUse")
