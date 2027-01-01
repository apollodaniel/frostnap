package io.github.apollodaniel.frostnap.access

import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.access.Privilege
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettledTest {
    private val state = MutableStateFlow<AccessState>(AccessState.NotRunning)
    private val ready = AccessState.Ready(Privilege.ADB)

    @Test
    fun `it waits for the connection of a process that has just started`() = runTest {
        launch {
            delay(1_000)
            state.value = AccessState.Connecting
            delay(4_000)
            state.value = ready
        }
        assertEquals(ready, state.settled())
        assertEquals(5_000, currentTime)
    }

    @Test
    fun `it does not wait when there is an answer`() = runTest {
        for (answer in listOf(ready, AccessState.NotInstalled, AccessState.NeedsPermission)) {
            state.value = answer
            assertEquals(answer, state.settled())
        }
        assertEquals(0, currentTime)
    }

    @Test
    fun `it gives up after a few seconds`() = runTest {
        assertEquals(AccessState.NotRunning, state.settled())
        state.value = AccessState.Connecting
        assertEquals(AccessState.Connecting, state.settled())
        assertEquals(11_000, currentTime)
    }
}
