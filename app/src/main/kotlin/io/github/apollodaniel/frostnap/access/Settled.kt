package io.github.apollodaniel.frostnap.access

import io.github.apollodaniel.frostnap.core.access.AccessState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private const val HELLO_MS = 3_000L
private const val CONNECTION_MS = 8_000L

/**
 * The state after the first seconds of the process. Until Shizuku says that it is there, it looks like it is not running,
 * and the connection takes a moment more.
 */
suspend fun StateFlow<AccessState>.settled(): AccessState {
    withTimeoutOrNull(HELLO_MS) { first { it != AccessState.NotRunning } }
    withTimeoutOrNull(CONNECTION_MS) { first { it != AccessState.Connecting } }
    return value
}
