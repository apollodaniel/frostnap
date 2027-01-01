package io.github.apollodaniel.frostnap.access

import androidx.annotation.StringRes
import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.ui.home.HomeActions
import io.github.apollodaniel.frostnap.ui.home.lookOf

/** The step that is missing, in a few words. Each way of access has its own. */
@StringRes
fun titleOf(access: AccessKind, state: AccessState): Int = lookOf(access, state, HomeActions()).title
