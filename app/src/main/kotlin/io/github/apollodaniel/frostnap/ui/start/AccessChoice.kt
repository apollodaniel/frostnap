package io.github.apollodaniel.frostnap.ui.start

import androidx.annotation.StringRes
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.access.ShizukuAccess
import io.github.apollodaniel.frostnap.core.access.AccessState

/** One way for Frostnap to get its access. [onChoose] also asks for the permission, when that is all that is missing. */
class AccessChoice(val tag: String, @param:StringRes val title: Int, @param:StringRes val text: Int, val onChoose: () -> Unit)

/** What the first step offers. Another way of access is another entry of this list. */
fun accessChoices(state: AccessState, shizuku: ShizukuAccess): List<AccessChoice> = listOf(
    AccessChoice("access_shizuku", R.string.shizuku, R.string.shizuku_text) {
        if (state == AccessState.NeedsPermission) shizuku.requestPermission()
    }
)
