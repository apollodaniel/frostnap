package io.github.apollodaniel.frostnap.e2e.owner

import android.app.admin.DevicePolicyManager
import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Owner
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import io.github.apollodaniel.frostnap.e2e.support.Status
import io.github.apollodaniel.frostnap.e2e.support.TestOwner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Freezing as the device owner, or with what an owner shares, and going back to Shizuku. */
class OwnerTest : E2eTest() {
    @get:Rule(order = -1)
    val owner = Owner.Cleanup()

    private val app = Sleeper(1)
    private val other = Sleeper(2)

    @Before
    fun freshStart() {
        app.reset()
        other.reset()
        Frostnap.clearData()
    }

    @Test
    fun guide_hasTheCommand_andSeesTheOwner() {
        Shizuku.stop()
        Frostnap.open()
        Owner.openGuide()
        val command = Frostnap.textOf("ownerCommand").removePrefix("adb shell ")
        assertTrue(command, command.startsWith("dpm set-device-owner ${Device.target}/"))
        Frostnap.tap("copyCommand")
        assertFalse("It offers what it does not have", Frostnap.hasTag("useOwner"))
        val answer = Device.run(command)
        assertTrue(answer, "Success" in answer)
        // Coming back from the computer.
        Device.ui.pressHome()
        Frostnap.open()
        Frostnap.tap("useOwner")
        Frostnap.tap("back")
        Frostnap.tap("back")
        Frostnap.waitForStatus(Status.READY)
    }

    @Test
    fun suspendsAndHides_withoutShizuku_andGivesBack() {
        Shizuku.stop()
        Owner.openAsOwner()
        suspendAndBack()

        Frostnap.tap("app_${app.name}")
        Frostnap.find("hide")
        assertFalse("An owner cannot disable", Frostnap.hasTag("disable"))
        Frostnap.tap("hide")
        Frostnap.find("unfreeze")
        assertTrue("Not hidden", app.isHidden())
        assertFalse("Still running", app.isRunning())
        Frostnap.tap("back")
        // Nothing has to be started for it to work again.
        Owner.reopen()
        Frostnap.search(app.label)
        Frostnap.waitForFrozen(app)
        Frostnap.tap("unfreeze_${app.name}")
        Frostnap.waitForFree(app)
        assertFalse("Still hidden", app.isHidden())
        app.wake()
    }

    @Test
    fun doze_isExplained() {
        Owner.openAsOwner()
        Frostnap.tap("openSettings")
        Frostnap.find("dozeUnavailable")
        assertFalse("It offers Doze", Frostnap.hasTag("doze"))
    }

    @Test
    fun leaving_unfreezesEverythingFirst() {
        Owner.openAsOwner()
        Frostnap.createProfile("Games", listOf(app))
        Frostnap.tap("freezeProfile_Games")
        Device.waitUntil("${app.name} to be suspended") { app.isSuspended() }
        hide(other)

        Owner.openGuide()
        Frostnap.tap("stopOwner")
        Frostnap.tap("confirmStopOwner")
        Device.waitUntil("Frostnap to stop owning the device") { !Owner.exists() }
        assertFalse("Left suspended", app.isSuspended())
        assertFalse("Left hidden", other.isHidden())
        // The steps are there again.
        Frostnap.find("ownerCommand")
        app.wake()
        other.wake()
    }

    /** Neither access can undo what the other did, so each change unfreezes first. The profile stays. */
    @Test
    fun betweenShizukuAndTheOwner_nothingStaysFrozen() {
        Frostnap.openConnected()
        Frostnap.createProfile("Games", listOf(app))
        Frostnap.tap("freezeProfile_Games")
        Device.waitUntil("${app.name} to be suspended") { app.isSuspended() }
        Frostnap.search(other.label)
        Frostnap.tap("app_${other.name}")
        Frostnap.tap("disable")
        Frostnap.find("unfreeze")
        Frostnap.tap("back")

        Owner.become()
        Owner.openGuide()
        Frostnap.tap("useOwner")
        Device.waitUntil("the apps to be free") { !app.isSuspended() && other.enabledState() == 0 }
        Frostnap.tap("back")
        Frostnap.tap("back")
        Frostnap.waitForStatus(Status.READY)
        suspend(app)
        hide(other)

        Frostnap.chooseAccess("shizuku")
        Frostnap.waitForStatus(Status.READY)
        assertFalse("Left suspended", app.isSuspended())
        assertFalse("Left hidden", other.isHidden())
        suspendAndBack()
        Frostnap.tap("tab_profiles")
        Frostnap.find("profile_Games")
    }

    @Test
    fun screenOff_leavesTheOpenAppAlone_andAsksForUsageAccess() {
        Doze.reset()
        Frostnap.allowNotifications()
        Owner.openAsOwner()
        Frostnap.createProfile("Night", listOf(app, other), listOf("onScreenOff"))
        try {
            other.wake()
            Doze.screenOff()
            SystemClock.sleep(4_000)
            assertFalse("It froze without knowing what was open", app.isSuspended() || other.isSuspended())
            Doze.screenOn()

            Device.run("cmd appops set ${Device.target} GET_USAGE_STATS allow")
            other.wake()
            Doze.screenOff()
            Device.waitUntil("${app.name} to be frozen") { app.isSuspended() }
            SystemClock.sleep(1_000)
            assertFalse("It froze the app on the screen", other.isSuspended())
        } finally {
            Doze.reset()
        }
    }

    /** Another app is the owner and gives the scope to freeze, which is what Dhizuku does for Frostnap. */
    @Test
    fun withTheScopeOfAnotherOwner_itFreezes() {
        Shizuku.stop()
        TestOwner.during(listOf(app)) {
            TestOwner.policies.setDelegatedScopes(
                TestOwner.admin,
                Device.target,
                listOf(DevicePolicyManager.DELEGATION_PACKAGE_ACCESS)
            )
            Frostnap.open()
            Frostnap.chooseAccess("dhizuku")
            Frostnap.waitForStatus(Status.READY)
            suspendAndBack()
            hide(app)
            assertTrue("The owner does not see it", TestOwner.isHidden(app))
            Frostnap.tap("unfreeze_${app.name}")
            Frostnap.waitForFree(app)
            assertFalse("Still hidden", app.isHidden())
        }
    }

    @Test
    fun withoutDhizuku_saysWhatToDo() {
        Frostnap.open()
        Frostnap.chooseAccess("dhizuku")
        Frostnap.waitForStatus(Status.NOT_INSTALLED)
        Frostnap.find("primaryAction")
    }

    private fun suspend(app: Sleeper) {
        Frostnap.search(app.label)
        Frostnap.tap("freeze_${app.name}")
        Frostnap.waitForFrozen(app)
        assertTrue("Not suspended", app.isSuspended())
    }

    private fun suspendAndBack() {
        suspend(app)
        Frostnap.tap("unfreeze_${app.name}")
        Frostnap.waitForFree(app)
        assertFalse("Still suspended", app.isSuspended())
        assertEquals(0, app.enabledState())
    }

    private fun hide(app: Sleeper) {
        Frostnap.search(app.label)
        Frostnap.tap("app_${app.name}")
        Frostnap.tap("hide")
        Frostnap.find("unfreeze")
        Frostnap.tap("back")
        Frostnap.waitForFrozen(app)
        assertTrue("Not hidden", app.isHidden())
    }
}
