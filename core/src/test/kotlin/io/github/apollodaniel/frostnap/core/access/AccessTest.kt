package io.github.apollodaniel.frostnap.core.access

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AccessTest {
    private val ready = AccessSnapshot(
        managerInstalled = true,
        serverRunning = true,
        serverSupported = true,
        permission = Permission.GRANTED,
        service = ServiceLink.Connected(uid = 2000)
    )

    @Test
    fun `connected through ADB or root is ready`() {
        assertEquals(AccessState.Ready(Privilege.ADB), ready.toState())
        assertEquals(AccessState.Ready(Privilege.ROOT), ready.copy(service = ServiceLink.Connected(uid = 0)).toState())
    }

    @Test
    fun `without the server, says whether to install or to start Shizuku`() {
        assertEquals(AccessState.NotInstalled, ready.copy(serverRunning = false, managerInstalled = false).toState())
        assertEquals(AccessState.NotRunning, ready.copy(serverRunning = false).toState())
    }

    @Test
    fun `a running server is enough even without the manager app`() {
        assertEquals(AccessState.Ready(Privilege.ADB), ready.copy(managerInstalled = false).toState())
    }

    @Test
    fun `an old server is reported before the permission`() {
        assertEquals(AccessState.Outdated, ready.copy(serverSupported = false, permission = Permission.CAN_ASK).toState())
    }

    @Test
    fun `the permission is reported before the connection`() {
        val idle = ready.copy(service = ServiceLink.Idle)
        assertEquals(AccessState.NeedsPermission, idle.copy(permission = Permission.CAN_ASK).toState())
        assertEquals(AccessState.Blocked, idle.copy(permission = Permission.BLOCKED).toState())
    }

    @Test
    fun `with permission, follows the connection`() {
        assertEquals(AccessState.Connecting, ready.copy(service = ServiceLink.Idle).toState())
        assertEquals(AccessState.Connecting, ready.copy(service = ServiceLink.Connecting).toState())
        assertEquals(AccessState.Failed, ready.copy(service = ServiceLink.Failed).toState())
    }

    @Test
    fun `a service with any other user is not taken as access`() {
        assertEquals(AccessState.Failed, ready.copy(service = ServiceLink.Connected(uid = 10_123)).toState())
    }
}
