package io.github.apollodaniel.frostnap.access

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Holds the one step that is running or waiting. A new step takes the place of the one before. */
class PendingStep(private val scope: CoroutineScope) {
    private var job: Job? = null

    /**
     * The step is kept before it starts. On the main thread it runs before [launch] returns, and it may already
     * have put another step in its place, which would then be lost and never cancelled.
     */
    fun replace(step: suspend () -> Unit) {
        val previous = job
        val next = scope.launch(start = CoroutineStart.LAZY) { step() }
        job = next
        previous?.cancel()
        next.start()
    }

    fun cancel() {
        job?.cancel()
        job = null
    }
}
