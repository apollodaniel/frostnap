package io.github.apollodaniel.frostnap.core.triggers

import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.settings.Settings

/** What the quick settings tile shows. */
sealed interface TileState {
    /** None was chosen, or the chosen one is gone. */
    data object NoProfile : TileState

    /** The profile cannot be switched until [access] is ready. */
    data class NoAccess(val profile: Profile, val access: AccessState) : TileState

    data class Ready(val profile: Profile, val active: Boolean) : TileState
}

/** [active] has the identifiers of the active profiles. */
fun Settings.tileState(active: Set<String>, access: AccessState): TileState {
    val profile = profiles.firstOrNull { it.id == tileProfile } ?: return TileState.NoProfile
    return if (access is AccessState.Ready) TileState.Ready(profile, profile.id in active) else TileState.NoAccess(profile, access)
}
