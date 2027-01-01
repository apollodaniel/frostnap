package io.github.apollodaniel.frostnap.ui.start

import androidx.annotation.StringRes
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.core.access.AccessState

/** One way for Frostnap to get its access. [onChoose] also asks for the permission, when that is all that is missing. */
class AccessChoice(val tag: String, @param:StringRes val title: Int, @param:StringRes val text: Int, val onChoose: () -> Unit)

/**
 * What the first step offers: root only on a phone that has it. Dhizuku and the device owner need steps outside of Frostnap,
 * and are in the settings.
 */
fun accessChoices(
    chosen: AccessKind,
    state: AccessState,
    hasRoot: Boolean,
    onChange: (AccessKind) -> Unit,
    onRequestPermission: () -> Unit
): List<AccessChoice> {
    fun choose(kind: AccessKind): () -> Unit = {
        if (kind != chosen) {
            onChange(kind)
        } else if (state == AccessState.NeedsPermission) {
            onRequestPermission()
        }
    }
    val shizuku = AccessChoice("access_shizuku", R.string.shizuku, R.string.shizuku_text, choose(AccessKind.SHIZUKU))
    val root = AccessChoice("access_root", R.string.access_root, R.string.access_root_text, choose(AccessKind.ROOT))
    return if (hasRoot) listOf(root, shizuku) else listOf(shizuku)
}
