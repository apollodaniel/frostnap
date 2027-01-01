package io.github.apollodaniel.frostnap.core.updates

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class TypedTimeTest {
    @Test
    fun `with 24 hours`() {
        assertEquals(0, typedTime("0", "00", afternoon = null))
        assertEquals(20 * 60 + 5, typedTime("20", "5", afternoon = null))
        assertNull(typedTime("24", "00", afternoon = null))
    }

    @Test
    fun `with 12 hours, 12 comes before 1`() {
        assertEquals(30, typedTime("12", "30", afternoon = false))
        assertEquals(12 * 60, typedTime("12", "00", afternoon = true))
        assertEquals(23 * 60 + 59, typedTime("11", "59", afternoon = true))
        assertNull(typedTime("0", "00", afternoon = false))
        assertNull(typedTime("13", "00", afternoon = true))
    }

    @Test
    fun `what is not a time yet`() {
        for (text in listOf("", "60", "-1", "005", "٣")) assertNull(typedTime("8", text, afternoon = null), text)
        assertNull(typedTime("", "30", afternoon = null))
    }

    @Test
    fun `the hour comes back as it is typed`() {
        assertEquals(20, hourToType(20 * 60, with24Hours = true))
        for (minutes in 0 until 24 * 60) {
            val hour = hourToType(minutes, with24Hours = false)
            assertEquals(minutes, typedTime("$hour", "${minutes % 60}", afternoon = minutes >= 12 * 60))
        }
    }
}
