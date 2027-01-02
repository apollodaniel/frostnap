package io.github.apollodaniel.frostnap.triggers

import android.util.Log
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.triggers.PowerReading
import io.github.apollodaniel.frostnap.freeze.Freezer
import io.github.apollodaniel.frostnap.settings.SettingsStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Chooses the profile that waits for the charger or the battery. The reading goes to the disk before anything is frozen,
 * so a change that could not be answered is lost and never repeated.
 */
class PowerTriggers(
    private val settings: SettingsStore,
    private val freezer: Freezer,
    private val store: PowerStore,
    private val awaitAccess: suspend () -> AccessState
) {
    suspend fun read(now: PowerReading) {
        val fired = store.next(now, settings.settings.first().profiles)
        // Only one can be chosen, so the order of the list decides.
        val next = fired.firstOrNull() ?: return
        if (freezer.holdForWindow(next.id)) return
        val access = awaitAccess()
        if (access !is AccessState.Ready) {
            Log.w(TAG, "Nothing was frozen, because the access is $access")
            return
        }
        // The same care as with the screen: the person did not ask for it at this moment, and may be using one of the apps.
        val inUse = freezer.inUse()
        if (inUse == null) {
            Log.w(TAG, "Nothing was frozen, because Android did not say which apps are in use")
            return
        }
        // To the end, also when the trigger is turned off in the middle.
        withContext(NonCancellable) { freezer.choose(next.id, skip = inUse, keepScreen = true) }
    }

    suspend fun forget() = store.forget()

    private companion object {
        const val TAG = "FrostnapPower"
    }
}
