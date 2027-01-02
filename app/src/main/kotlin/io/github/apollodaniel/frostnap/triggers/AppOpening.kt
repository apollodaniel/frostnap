package io.github.apollodaniel.frostnap.triggers

import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.freeze.FreezeActions
import io.github.apollodaniel.frostnap.freeze.Freezer
import io.github.apollodaniel.frostnap.freeze.Notice

/** How the tap on the icon of an app ended. */
sealed interface Opening {
    data class NoAccess(val state: AccessState) : Opening

    /** Null when the app is on the screen. */
    data class Done(val notice: Notice?) : Opening
}

/** Opens an app from the icon that Frostnap has for it. When it is frozen, it is free only for now. */
class AppOpening(
    private val freezer: Freezer,
    private val actions: FreezeActions,
    private val awaitAccess: suspend () -> AccessState,
    private val launch: (String) -> Boolean
) {
    suspend fun open(name: String): Opening {
        if (!freezer.froze(name)) return Opening.Done(if (launch(name)) null else Notice.NoScreen(name))
        val access = awaitAccess()
        return if (access is AccessState.Ready) Opening.Done(actions.openFromOutside(name)) else Opening.NoAccess(access)
    }
}
