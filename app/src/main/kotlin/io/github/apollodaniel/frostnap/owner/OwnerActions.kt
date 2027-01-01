package io.github.apollodaniel.frostnap.owner

import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.freeze.Freezer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Stops being the device owner. It runs in the [scope] of the app, so leaving the screen does not stop it in the middle. */
class OwnerActions(
    private val freezer: Freezer,
    private val settings: Flow<Settings>,
    private val leave: () -> Boolean,
    private val scope: CoroutineScope
) {
    private val mutableFailed = MutableStateFlow(false)
    private val mutableStopping = MutableStateFlow(false)

    /** The last try left something frozen, so Frostnap is still the owner. */
    val failed: StateFlow<Boolean> = mutableFailed.asStateFlow()

    val stopping: StateFlow<Boolean> = mutableStopping.asStateFlow()

    /** Everything is unfrozen first, because without the owner nothing else could do it. Nobody can skip that. */
    fun stopOwning() {
        if (!mutableStopping.compareAndSet(expect = false, update = true)) return
        scope.launch {
            try {
                val chosen = settings.first().access == AccessKind.OWNER
                val stuck = if (chosen) freezer.changeAccess(AccessKind.SHIZUKU) else emptyMap()
                mutableFailed.value = stuck.isNotEmpty() || !withContext(Dispatchers.IO) { leave() }
            } finally {
                mutableStopping.value = false
            }
        }
    }
}
