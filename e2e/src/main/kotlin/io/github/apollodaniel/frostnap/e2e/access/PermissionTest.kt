package io.github.apollodaniel.frostnap.e2e.access

import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Status
import org.junit.Before
import org.junit.Test

class PermissionTest : E2eTest() {
    @Before
    fun withoutPermission() {
        Shizuku.start()
        Shizuku.revoke()
        Frostnap.reopen()
        Frostnap.waitForStatus(Status.NEEDS_PERMISSION)
    }

    @Test
    fun allowing_connects() {
        Frostnap.tap("primaryAction")
        Shizuku.allow()
        Frostnap.waitForStatus(Status.READY)
    }

    @Test
    fun denying_changesNothingAndCanAskAgain() {
        Frostnap.tap("primaryAction")
        Shizuku.deny()
        Frostnap.waitForStatus(Status.NEEDS_PERMISSION)

        Frostnap.tap("primaryAction")
        Shizuku.allow()
        Frostnap.waitForStatus(Status.READY)
    }

    @Test
    fun takingItAway_asksAgain() {
        Frostnap.tap("primaryAction")
        Shizuku.allow()
        Frostnap.waitForStatus(Status.READY)

        Shizuku.revoke()
        Frostnap.reopen()
        Frostnap.waitForStatus(Status.NEEDS_PERMISSION)
    }
}
