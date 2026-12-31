package io.github.apollodaniel.frostnap.freeze

import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What to tell the person after a tap. */
data class Notice(val app: AppItem, val froze: Boolean, val result: FreezeResult)

/** The taps of the person. They run in the [scope] of the app, so leaving the screen does not stop one in the middle. */
class FreezeActions(private val freezer: Freezer, private val scope: CoroutineScope) {
    private val mutableBusy = MutableStateFlow(emptySet<String>())
    private val mutableNotices = Channel<Notice>(Channel.BUFFERED)

    /** The apps with a change on its way. */
    val busy: StateFlow<Set<String>> = mutableBusy
    val notices: Flow<Notice> = mutableNotices.receiveAsFlow()

    fun freeze(app: AppItem, mode: FreezeMode = FreezeMode.SUSPEND) = run(app, froze = true) { freezer.freeze(app.name, mode) }

    fun unfreeze(app: AppItem) = run(app, froze = false) { freezer.unfreeze(app.name) }

    fun clearExemption(app: AppItem) = run(app, froze = true) { freezer.clearExemption(app.name) }

    private fun run(app: AppItem, froze: Boolean, action: suspend () -> FreezeResult) {
        if (app.name in mutableBusy.value) return
        mutableBusy.update { it + app.name }
        scope.launch {
            try {
                val result = action()
                // The list already shows that the app is free again.
                if (froze || result != FreezeResult.DONE) mutableNotices.send(Notice(app, froze, result))
            } finally {
                mutableBusy.update { it - app.name }
            }
        }
    }
}
