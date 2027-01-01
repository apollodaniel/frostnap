package io.github.apollodaniel.frostnap.doze

import io.github.apollodaniel.frostnap.core.doze.Exemption
import io.github.apollodaniel.frostnap.freeze.CHAT
import io.github.apollodaniel.frostnap.freeze.FakePhone
import io.github.apollodaniel.frostnap.freeze.MAIL
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ExemptionsTest {
    private val phone = FakePhone()
    private val service = MutableStateFlow<IPrivilegedService?>(phone)
    private val exemptions = Exemptions(service, Dispatchers.Unconfined)

    @Test
    fun `the list is what android answers`() = runBlocking {
        assertNull(exemptions.apps.value)
        exemptions.refresh()
        assertEquals(mapOf(MAIL to Exemption.SYSTEM), exemptions.apps.value)
        exemptions.set(CHAT, true)
        assertEquals(mapOf(MAIL to Exemption.SYSTEM, CHAT to Exemption.USER), exemptions.apps.value)
        exemptions.set(CHAT, false)
        assertEquals(mapOf(MAIL to Exemption.SYSTEM), exemptions.apps.value)
    }

    @Test
    fun `a reason that is not known counts as one of the system`() = runBlocking {
        phone.exempt[CHAT] = "OTHER"
        exemptions.refresh()
        assertEquals(Exemption.SYSTEM, exemptions.apps.value?.get(CHAT))
    }

    @Test
    fun `without access there is no list`() = runBlocking {
        exemptions.refresh()
        service.value = null
        exemptions.refresh()
        assertNull(exemptions.apps.value)
    }
}
