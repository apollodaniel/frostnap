package io.github.apollodaniel.frostnap.core.freeze

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FreezeResultTest {
    @Test
    fun `every code comes back as the same result`() {
        FreezeResult.entries.forEach { assertEquals(it, FreezeResult.of(it.code)) }
    }

    @Test
    fun `an unknown code is not a success`() {
        assertEquals(FreezeResult.REFUSED, FreezeResult.of(99))
    }
}
