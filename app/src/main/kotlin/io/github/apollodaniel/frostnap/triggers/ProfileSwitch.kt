package io.github.apollodaniel.frostnap.triggers

import android.content.Context
import android.widget.Toast
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.freeze.FreezeActions
import io.github.apollodaniel.frostnap.freeze.Notice
import io.github.apollodaniel.frostnap.settings.SettingsStore
import kotlinx.coroutines.flow.first

/** What came of a tap outside of the app. */
sealed interface Switched {
    data object NoProfile : Switched

    data class NoAccess(val profile: Profile, val access: AccessState) : Switched

    /** [notice] is null when another change of the same profile was still on its way. */
    data class Done(val notice: Notice.OfProfile?) : Switched
}

/** Switches a profile from the tile or from a shortcut, which can be what starts the process. */
class ProfileSwitch(
    private val settings: SettingsStore,
    private val actions: FreezeActions,
    private val awaitAccess: suspend () -> AccessState
) {
    suspend fun switch(id: String?): Switched {
        val profile = settings.settings.first().profiles.firstOrNull { it.id == id } ?: return Switched.NoProfile
        val access = awaitAccess()
        return if (access is AccessState.Ready) Switched.Done(actions.switchProfile(profile)) else Switched.NoAccess(profile, access)
    }
}

/** Outside of the app there is no place for a button to undo, and a second tap does it. */
fun Context.say(notice: Notice.OfProfile) {
    val name = notice.profile.name
    val count = notice.failed.size
    say(
        when {
            count == 0 && notice.kept > 0 -> resources.getQuantityString(R.plurals.notice_not_chosen_kept, notice.kept, notice.kept, name)
            count == 0 -> getString(if (notice.froze) R.string.notice_chosen else R.string.notice_not_chosen, name)
            notice.froze -> resources.getQuantityString(R.plurals.notice_profile_not_frozen, count, count, name)
            else -> resources.getQuantityString(R.plurals.notice_profile_not_unfrozen, count, count, name)
        }
    )
}

fun Context.say(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
