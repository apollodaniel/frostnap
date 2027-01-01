package io.github.apollodaniel.frostnap.ui.apps

import androidx.annotation.StringRes
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.freeze.AppState
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.freeze.Protection
import io.github.apollodaniel.frostnap.freeze.Notice

/** Why an app of a profile is still free. */
@StringRes
fun problemOf(result: FreezeResult): Int = when (result) {
    FreezeResult.PROTECTED -> R.string.problem_protected
    FreezeResult.EXEMPT -> R.string.problem_exempt
    else -> R.string.problem_refused
}

/** Null for an app that can be frozen: there is nothing to say about it. */
@StringRes
fun textOf(state: AppState): Int? = when (state) {
    AppState.Free -> null

    is AppState.Frozen -> when (state.mode) {
        FreezeMode.SUSPEND -> R.string.state_suspended
        FreezeMode.DISABLE -> R.string.state_disabled
        FreezeMode.HIDE -> R.string.state_hidden
    }

    AppState.FrozenElsewhere -> R.string.state_elsewhere

    is AppState.Protected -> textOf(state.reason)
}

@StringRes
private fun textOf(reason: Protection): Int = when (reason) {
    Protection.FROSTNAP -> R.string.protected_frostnap
    Protection.SHIZUKU -> R.string.protected_shizuku
    Protection.LAUNCHER -> R.string.protected_launcher
    Protection.KEYBOARD -> R.string.protected_keyboard
    Protection.PHONE -> R.string.protected_phone
    Protection.ACCESSIBILITY -> R.string.protected_accessibility
    Protection.DEVICE_ADMIN -> R.string.protected_admin
    Protection.ESSENTIAL -> R.string.protected_essential
}

@StringRes
fun textOf(notice: Notice.OfApp): Int = when (notice.result) {
    FreezeResult.DONE -> R.string.notice_frozen
    FreezeResult.PROTECTED -> R.string.notice_protected
    FreezeResult.EXEMPT -> R.string.notice_exempt
    FreezeResult.NOT_INSTALLED -> R.string.notice_not_installed
    FreezeResult.REFUSED -> if (notice.froze) R.string.notice_not_frozen else R.string.notice_not_unfrozen
}
