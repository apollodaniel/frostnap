package io.github.apollodaniel.frostnap.access

import androidx.annotation.StringRes
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.access.AccessState

/** The step that is missing, in a few words. */
@StringRes
fun titleOf(state: AccessState): Int = when (state) {
    AccessState.NotInstalled -> R.string.not_installed_title
    AccessState.NotRunning -> R.string.not_running_title
    AccessState.Outdated -> R.string.outdated_title
    AccessState.NeedsPermission -> R.string.needs_permission_title
    AccessState.Blocked -> R.string.blocked_title
    AccessState.Connecting -> R.string.connecting_title
    AccessState.Failed -> R.string.failed_title
    is AccessState.Ready -> R.string.ready_title
}
