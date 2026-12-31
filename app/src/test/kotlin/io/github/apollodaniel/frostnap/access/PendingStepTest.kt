package io.github.apollodaniel.frostnap.access

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The dispatcher starts a step before the call returns, as the main thread of Android does. */
@OptIn(ExperimentalCoroutinesApi::class)
class PendingStepTest {
    private val done = mutableListOf<String>()

    @Test
    fun aStepStartedByAnotherStepCanBeCancelled() = runTest(UnconfinedTestDispatcher()) {
        val pending = PendingStep(backgroundScope)
        pending.replace {
            pending.replace {
                delay(15_000)
                done += "time is up"
            }
        }
        pending.cancel()
        testScheduler.advanceTimeBy(20_000)
        assertEquals(emptyList<String>(), done)
    }

    @Test
    fun aNewStepCancelsTheOneThatWaits() = runTest(UnconfinedTestDispatcher()) {
        val pending = PendingStep(backgroundScope)
        pending.replace {
            delay(1_000)
            done += "first"
        }
        pending.replace {
            delay(1_000)
            done += "second"
        }
        testScheduler.advanceTimeBy(5_000)
        assertEquals(listOf("second"), done)
    }

    @Test
    fun aStepCanPutAnotherInItsPlaceAfterWaiting() = runTest(UnconfinedTestDispatcher()) {
        val pending = PendingStep(backgroundScope)
        pending.replace {
            delay(1_000)
            pending.replace {
                delay(1_000)
                done += "next"
            }
        }
        testScheduler.advanceTimeBy(5_000)
        assertEquals(listOf("next"), done)
    }
}
