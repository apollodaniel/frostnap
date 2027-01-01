package io.github.apollodaniel.frostnap.e2e.start

import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import io.github.apollodaniel.frostnap.e2e.support.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** From the installation to the first profile. */
class FirstUseTest : E2eTest() {
    private val used = Sleeper(1)
    private val unused = Sleeper(2)

    @Before
    fun justInstalled() {
        // A new installation, so that Android forgets what earlier tests did with them.
        listOf(used, unused).forEach {
            it.uninstall()
            it.reset()
        }
        Frostnap.clearData()
        // Shizuku remembers the permission while it runs.
        Shizuku.revoke()
    }

    @Test
    fun fromTheFirstTapToTheFirstProfile_inSixTaps() {
        var taps = 0

        fun tap(tag: String) = Frostnap.tap(tag).also { taps++ }
        Frostnap.open(skipFirstUse = false)
        tap("access_shizuku")
        // The window of Shizuku opens by itself.
        Shizuku.allow().also { taps++ }
        tap("continue")
        assertFalse("Nothing is chosen for the person", Frostnap.find("saveProfile").isEnabled)
        listOf(used, unused).forEach {
            tap("choose_${it.name}")
            Frostnap.waitUntilChosen("choose_${it.name}")
        }
        tap("saveProfile")
        Frostnap.waitForStatus(Status.READY)
        assertTrue("It took $taps taps", taps <= 6)

        // The profile works, and the first use does not come back without it.
        Frostnap.tap("freezeProfile_$PROFILE")
        Device.waitUntil("the apps to be frozen") { used.isSuspended() && unused.isSuspended() }
        Frostnap.tap("unfreezeProfile_$PROFILE")
        Device.waitUntil("the apps to be free") { !used.isSuspended() && !unused.isSuspended() }
        Frostnap.tap("profile_$PROFILE")
        Frostnap.tap("deleteProfile")
        Frostnap.tap("confirm")
        Frostnap.find("noProfile")
        expectHomeAfterReopening()
    }

    @Test
    fun skipping_leadsToTheHomeScreenForGood() {
        Frostnap.open(skipFirstUse = false)
        Frostnap.tap("skipFirstUse")
        Frostnap.waitForStatus(Status.NEEDS_PERMISSION)
        expectHomeAfterReopening()
    }

    /** The whole way of the numbers: Android, the privileged service, the rule, the screen. */
    @Test
    fun theLastUseOfEachApp_isOnTheScreen() {
        used.wake()
        Device.ui.pressHome()
        Frostnap.open(skipFirstUse = false)
        Frostnap.tap("access_shizuku")
        Shizuku.allow()
        Frostnap.tap("continue")
        assertEquals("Used today", Frostnap.textOf("use_${used.name}"))
        assertEquals("Never used", Frostnap.textOf("use_${unused.name}"))
    }

    @Test
    fun withoutShizuku_saysWhatIsMissingAndGoesOn() {
        Shizuku.stop()
        Frostnap.open(skipFirstUse = false)
        Frostnap.tap("access_shizuku")
        Frostnap.waitForStatus(Status.NOT_RUNNING)
        assertFalse("It went on without access", Frostnap.hasTag("continue"))

        Device.ui.pressHome()
        Shizuku.start()
        Frostnap.open(skipFirstUse = false)
        Frostnap.waitForStatus(Status.NEEDS_PERMISSION)
        Frostnap.tap("primaryAction")
        Shizuku.allow()
        Frostnap.tap("continue")
        // Without access, the step before comes back and says why.
        Frostnap.find("profileName")
        Shizuku.stop()
        Frostnap.waitForStatus(Status.NOT_RUNNING)
    }

    private fun expectHomeAfterReopening() {
        Frostnap.forceStop()
        Frostnap.open(skipFirstUse = false)
        Frostnap.find("openSettings")
        assertFalse("The first use came back", Frostnap.hasTag("skipFirstUse"))
    }

    private companion object {
        const val PROFILE = "Rarely used"
    }
}
