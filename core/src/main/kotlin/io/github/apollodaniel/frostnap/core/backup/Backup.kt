package io.github.apollodaniel.frostnap.core.backup

import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.settings.Settings

enum class BackupSource { FROSTNAP, HAIL, ENFORCEDOZE }

/** What another app has and Frostnap does not, or that its file leaves out. */
enum class Missing {
    HAIL_TAGS,
    HAIL_TAG_NAMES,
    HAIL_OPTIONS,
    HAIL_PINNED,
    HAIL_WHITELIST,
    WIFI,
    MOBILE_DATA,
    AIRPLANE,
    BLUETOOTH,
    LOCATION,
    SENSORS,
    MOTION_SENSORS,
    BIOMETRICS,
    BATTERY_SAVER,
    NOTIFICATIONS,
    HOTSPOT,
    MUSIC_NETWORK,
    PERIODS,
    WHILE_CHARGING,
    LOCK_TIMEOUT,
    WAIT_FOR_UNLOCK,
    QUICK_DOZE,
    DOZE_TIMES
}

enum class BackupProblem {
    /** The file could not be opened or read. */
    UNREADABLE,
    TOO_BIG,

    /** Not a file of any of the three apps. */
    UNKNOWN,

    /** From one of them, but with something that it would never write. */
    DAMAGED,

    /** From a version that writes in another format. */
    NEWER,

    /** The tags of Hail, without the apps. */
    ONLY_TAGS,

    /** Files that do not belong together. */
    MIXED
}

class BackupException(val problem: BackupProblem, cause: Throwable? = null) : Exception("The backup cannot be used: $problem", cause)

/** What the files have, with every value checked. Nothing is decided yet about what the phone already has. */
class Backup(
    val source: BackupSource,
    val profiles: List<Profile>,
    val missing: Set<Missing> = emptySet(),
    /** Options that the version of the other app that is known here does not have, under the names they have in the file. */
    val unknown: Set<String> = emptySet(),
    /** Changes the options, and never the profiles. */
    val options: (Settings) -> Settings = { it }
)

internal fun damaged(cause: Throwable? = null): Nothing = throw BackupException(BackupProblem.DAMAGED, cause)
