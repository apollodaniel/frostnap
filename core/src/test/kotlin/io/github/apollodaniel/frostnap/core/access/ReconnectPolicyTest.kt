package io.github.apollodaniel.frostnap.core.access

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ReconnectPolicyTest {
    @Test
    fun `waits longer each time and then gives up`() {
        val policy = ReconnectPolicy(listOf(0, 10, 20))
        assertEquals(listOf(0L, 10L, 21L), List(3) { policy.nextDelay() })
        assertNull(policy.nextDelay())
        assertNull(policy.nextDelay())
    }

    @Test
    fun `starts over after a connection that worked`() {
        val policy = ReconnectPolicy(listOf(5))
        policy.nextDelay()
        assertNull(policy.nextDelay())
        policy.reset()
        assertEquals(5L, policy.nextDelay())
    }
}
