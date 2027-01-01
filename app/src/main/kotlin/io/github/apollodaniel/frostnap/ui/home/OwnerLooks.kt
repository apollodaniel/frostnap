package io.github.apollodaniel.frostnap.ui.home

import android.content.Context
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.owner.DhizukuAccess
import io.github.apollodaniel.frostnap.ui.common.openLink

private const val DHIZUKU_DOWNLOAD = "https://github.com/iamr0s/Dhizuku/releases"

/** The tags are the same as for Shizuku, because each one means the same. */
internal fun lookOfDhizuku(state: AccessState, on: HomeActions): Look = when (state) {
    AccessState.NotInstalled -> Look(
        tag = "status_notInstalled",
        icon = R.drawable.ic_error_outline,
        title = R.string.dhizuku_missing_title,
        text = R.string.dhizuku_missing_text,
        action = R.string.dhizuku_get,
        onAction = { it.openLink(DHIZUKU_DOWNLOAD) }
    )

    AccessState.NotRunning -> Look(
        tag = "status_notRunning",
        icon = R.drawable.ic_error_outline,
        title = R.string.dhizuku_inactive_title,
        text = R.string.dhizuku_inactive_text,
        action = R.string.dhizuku_open,
        onAction = { it.openDhizuku() }
    )

    AccessState.NeedsPermission, AccessState.Blocked -> Look(
        tag = "status_needsPermission",
        icon = R.drawable.ic_lock_open,
        title = R.string.needs_permission_title,
        text = R.string.dhizuku_permission_text,
        action = R.string.allow_access,
        onAction = { on.onRequestPermission() }
    )

    AccessState.Connecting -> Look(
        tag = "status_connecting",
        icon = R.drawable.ic_ac_unit,
        title = R.string.connecting_title,
        text = R.string.connecting_text
    )

    AccessState.Outdated, AccessState.Failed -> Look(
        tag = "status_failed",
        icon = R.drawable.ic_error_outline,
        title = R.string.failed_title,
        text = R.string.dhizuku_failed_text,
        action = R.string.try_again,
        onAction = { on.onRetry() }
    )

    is AccessState.Ready -> Look(
        tag = "status_ready",
        icon = R.drawable.ic_check_circle,
        title = R.string.ready_title,
        text = R.string.dhizuku_ready_text
    )
}

/** Frostnap is the device owner or is not. There is nothing in between. */
internal fun lookOfOwner(state: AccessState, on: HomeActions): Look = if (state is AccessState.Ready) {
    Look(tag = "status_ready", icon = R.drawable.ic_check_circle, title = R.string.ready_title, text = R.string.owner_ready_text)
} else {
    Look(
        tag = "status_notRunning",
        icon = R.drawable.ic_error_outline,
        title = R.string.owner_missing_title,
        text = R.string.owner_missing_text,
        action = R.string.owner_see_steps,
        onAction = { on.onOpenOwner() }
    )
}

private fun Context.openDhizuku() {
    val intent = packageManager.getLaunchIntentForPackage(DhizukuAccess.PACKAGE)
    if (intent != null) startActivity(intent) else openLink(DHIZUKU_DOWNLOAD)
}
