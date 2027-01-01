package io.github.apollodaniel.frostnap.core.profiles

import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.AppState
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.freeze.FreezeRecord
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Tells one profile from another at a glance. It says nothing about the state. */
@Serializable
enum class ProfileColor {
    @SerialName("blue")
    BLUE,

    @SerialName("green")
    GREEN,

    @SerialName("orange")
    ORANGE,

    @SerialName("pink")
    PINK,

    @SerialName("purple")
    PURPLE,

    @SerialName("gray")
    GRAY
}

/** A group of apps that are frozen together. Whether it is active is in the [FreezeRecord], with what it froze. */
@Serializable
data class Profile(
    /** Never changes, so shortcuts and other apps can point to it. */
    val id: String,
    val name: String,
    val color: ProfileColor = ProfileColor.BLUE,
    val mode: FreezeMode = FreezeMode.SUSPEND,
    val apps: Set<String> = emptySet(),
    /** Freezes when the screen turns off. */
    val onScreenOff: Boolean = false,
    /** With [onScreenOff], unfreezes when the screen turns on. Without it, the apps stay frozen. */
    val untilScreenOn: Boolean = false,
    /** Freezes when the charger is connected. */
    val onChargerConnected: Boolean = false,
    /** Freezes when the charger is disconnected. */
    val onChargerDisconnected: Boolean = false,
    /** Freezes when the battery falls below this percentage, or never. */
    val belowBattery: Int? = null
) {
    /** It waits for something that only the charger or the battery can tell. */
    val watchesPower: Boolean get() = onChargerConnected || onChargerDisconnected || belowBattery != null
}

/** In the place of the one with the same identifier, or at the end. */
fun List<Profile>.with(profile: Profile): List<Profile> =
    if (none { it.id == profile.id }) this + profile else map { if (it.id == profile.id) profile else it }

/**
 * The apps out of [names] that only [profile] keeps frozen. The others were frozen by hand, or another active profile
 * also asks for them.
 */
fun FreezeRecord.heldOnlyBy(profile: Profile, all: List<Profile>, names: Set<String> = profile.apps): Set<String> {
    val others = all.filter { it.id != profile.id && it.id in active }.flatMap { it.apps }.toSet()
    return names.filter { name -> name !in others && apps[name]?.byHand == false }.toSet()
}

/** A profile as the screens show it, with the apps that are installed. */
data class ProfileItem(val profile: Profile, val active: Boolean, val apps: List<AppItem>) {
    val frozen: Int get() = apps.count { it.state is AppState.Frozen || it.state == AppState.FrozenElsewhere }

    /** Active, but with something free: an app was opened, installed later, or refused. */
    val incomplete: Boolean get() = active && apps.any { it.state == AppState.Free }
}

fun List<Profile>.items(record: FreezeRecord, apps: List<AppItem>): List<ProfileItem> {
    val byName = apps.associateBy { it.name }
    return map { profile ->
        val installed = profile.apps.mapNotNull(byName::get)
        ProfileItem(profile, profile.id in record.active, installed.sortedWith(compareBy({ it.label.lowercase() }, { it.name })))
    }
}
