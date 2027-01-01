package io.github.apollodaniel.frostnap.access

import io.github.apollodaniel.frostnap.core.access.Ability
import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.freeze.Freezer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The access that the person wants, how many apps only the one in use can unfreeze, and if only it can turn the radios on again. */
data class HeldChange(val to: AccessKind, val apps: Int, val radios: Boolean = false)

/** Changes the access by request. It runs in the [scope] of the app, so leaving the screen does not stop it in the middle. */
class AccessActions(
    private val freezer: Freezer,
    private val scope: CoroutineScope,
    /** Gives back the radios and the notifications. False when something is still off. */
    private val giveBack: suspend () -> Boolean
) {
    private val mutableHeld = MutableStateFlow<HeldChange?>(null)
    private var job: Job? = null

    /** What the last try could not do, until the person decides. */
    val held: StateFlow<HeldChange?> = mutableHeld.asStateFlow()

    fun change(to: AccessKind, anyway: Boolean = false) {
        if (job?.isActive == true) return
        job = scope.launch {
            // First, because the new access may not be able to do it.
            if (Ability.DOZE !in to.abilities && !giveBack() && !anyway) {
                mutableHeld.value = HeldChange(to, apps = 0, radios = true)
                return@launch
            }
            val stuck = freezer.changeAccess(to, anyway)
            mutableHeld.value = if (stuck.isEmpty() || anyway) null else HeldChange(to, stuck.size)
        }
    }

    fun giveUp() {
        mutableHeld.value = null
    }
}
