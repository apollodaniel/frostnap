package io.github.apollodaniel.frostnap.core.freeze

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AppItemTest {
    private val cafe = AppItem("com.example.drinks", "Café", system = false, state = AppState.Free)
    private val bank = AppItem("com.example.bank", "bank", system = false, state = AppState.FrozenElsewhere)
    private val radio = AppItem("com.vendor.radio", "Radio", system = true, state = AppState.Free)
    private val frozenRadio = radio.copy(name = "com.vendor.fm", state = AppState.Frozen(FreezeMode.DISABLE, 1))
    private val apps = listOf(radio, cafe, frozenRadio, bank)

    @Test
    fun `apps of the system wait to be asked for, unless Frostnap froze them`() {
        assertEquals(listOf(bank, cafe, frozenRadio), apps.matching("", withSystem = false))
        assertEquals(listOf(bank, cafe, frozenRadio, radio), apps.matching("", withSystem = true))
        assertEquals(listOf(bank, cafe, frozenRadio, radio), apps.matching("", withSystem = false, always = setOf(radio.name)))
    }

    @Test
    fun `the search ignores accents, capitals and spaces around, and reads the package name too`() {
        assertEquals(listOf(cafe), apps.matching(" CAFE ", withSystem = true))
        assertEquals(listOf(bank, cafe), apps.matching("com.example", withSystem = true))
        assertEquals(emptyList<AppItem>(), apps.matching("nothing", withSystem = true))
    }
}
