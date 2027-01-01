package io.github.apollodaniel.frostnap.access

import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.freeze.Freezer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The access that the person wants, and how many apps are still frozen in a way that only the one in use can undo. */
data class HeldChange(val to: AccessKind, val apps: Int)

/** Changes the access by request. It runs in the [scope] of the app, so leaving the screen does not stop it in the middle. */
class AccessActions(private val freezer: Freezer, private val scope: CoroutineScope) {
    private val mutableHeld = MutableStateFlow<HeldChange?>(null)
    private var job: Job? = null

    /** What the last try could not do, until the person decides. */
    val held: StateFlow<HeldChange?> = mutableHeld.asStateFlow()

    fun change(to: AccessKind, anyway: Boolean = false) {
        if (job?.isActive == true) return
        job = scope.launch {
            val stuck = freezer.changeAccess(to, anyway)
            mutableHeld.value = if (stuck.isEmpty() || anyway) null else HeldChange(to, stuck.size)
        }
    }

    fun giveUp() {
        mutableHeld.value = null
    }
}
