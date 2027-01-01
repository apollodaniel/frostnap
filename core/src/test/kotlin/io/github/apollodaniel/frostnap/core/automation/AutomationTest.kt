package io.github.apollodaniel.frostnap.core.automation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AutomationTest {
    private val tasker = Caller(setOf("com.example.tasker"), setOf("aa"))
    private val settings = AutomationSettings(on = true).allow(tasker.toAllowed())

    @Test
    fun `only an allowed app passes, and only while it is on`() {
        assertTrue(settings.allows(tasker))
        assertFalse(settings.allows(tasker.copy(packages = setOf("com.example.other"))))
        assertFalse(settings.copy(on = false).allows(tasker))
        assertFalse(settings.remove(tasker.toAllowed()).allows(tasker))
        assertFalse(AutomationSettings().allows(tasker))
    }

    @Test
    fun `the same name with another signature is another app`() {
        assertFalse(settings.allows(tasker.copy(signers = setOf("bb"))))
        assertFalse(settings.allows(tasker.copy(signers = setOf("aa", "bb"))))
        assertFalse(settings.allows(tasker.copy(signers = emptySet())))
    }

    @Test
    fun `a key that was handed over is still the same app`() {
        assertTrue(settings.allows(tasker.copy(signers = setOf("bb"), pastSigners = setOf("aa"))))
        val two = AutomationSettings(on = true).allow(AllowedApp(tasker.packages, setOf("aa", "cc")))
        assertFalse(two.allows(tasker.copy(signers = setOf("bb"), pastSigners = setOf("aa", "cc"))))
    }

    @Test
    fun `apps behind one identifier are allowed together or not at all`() {
        val both = tasker.copy(packages = tasker.packages + "com.example.plugin")
        assertFalse(settings.allows(both))
        assertTrue(settings.allow(both.toAllowed()).allows(both))
        assertEquals(listOf(both.toAllowed()), settings.allow(both.toAllowed()).allowed)
    }

    @Test
    fun `an empty entry allows nobody`() {
        val empty = AutomationSettings(on = true, allowed = listOf(AllowedApp()))
        assertFalse(empty.allows(Caller(emptySet(), emptySet())))
        assertFalse(empty.allows(tasker))
    }

    @Test
    fun `a request has an action and a profile`() {
        assertEquals(AutomationRequest(AutomationAction.FREEZE, "1"), AutomationRequest.of(listOf("freeze", "1")))
        assertEquals(AutomationRequest(AutomationAction.UNFREEZE, "1"), AutomationRequest.of("unfreeze", "1"))
        assertEquals(AutomationRequest(AutomationAction.STATE, "1"), AutomationRequest.of("state", "1"))
        listOf(emptyList(), listOf("freeze"), listOf("freeze", ""), listOf("delete", "1"), listOf("freeze", "1", "2")).forEach {
            assertNull(AutomationRequest.of(it), "$it")
        }
        assertNull(AutomationRequest.of(null, null))
    }

    @Test
    fun `the update window is about no profile`() {
        assertEquals(AutomationRequest(AutomationAction.UPDATE, ""), AutomationRequest.of(listOf("update")))
        assertEquals(AutomationRequest(AutomationAction.UPDATE, ""), AutomationRequest.of("update", null))
        assertNull(AutomationRequest.of("update", "1"))
    }

    @Test
    fun `an answer is a few words`() {
        val answer = AutomationAnswer(AutomationResult.PARTIAL, frozen = true, failed = 2)
        assertEquals(mapOf("result" to "partial", "state" to "frozen", "failed" to "2"), answer.toFields())
        assertEquals("free", AutomationAnswer(AutomationResult.OK, frozen = false).toFields()["state"])
        assertEquals(mapOf("result" to "refused", "state" to "", "failed" to "0"), AutomationAnswer(AutomationResult.REFUSED).toFields())
    }
}
