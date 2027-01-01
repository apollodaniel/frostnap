package io.github.apollodaniel.frostnap.e2e.triggers

import android.os.Build
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.HomeScreen
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import io.github.apollodaniel.frostnap.e2e.support.Status
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

/** The shortcut of a profile, from the button that makes it to the icon on the home screen. */
class ShortcutTest : E2eTest() {
    private val apps = listOf(Sleeper(1), Sleeper(2))

    @Before
    fun prepare() {
        HomeScreen.clear()
        apps.forEach { it.reset() }
        Frostnap.clearData()
        Frostnap.openConnected()
        Frostnap.createProfile("Night", apps)
        Frostnap.tap("profile_Night")
        Frostnap.tap("pinProfile")
        HomeScreen.accept()
    }

    @After
    fun reset() {
        HomeScreen.clear()
        Frostnap.clearData()
        apps.forEach { it.reset() }
    }

    @Test
    fun shortcut_switchesTheProfileWithTheAppClosed() {
        Device.ui.pressHome()
        Frostnap.forceStop()
        assertEquals("Night is frozen", tap("Night"))
        Device.waitUntil("the apps to be frozen") { apps.all { it.isSuspended() } }

        Frostnap.forceStop()
        assertEquals("Night is unfrozen", tap("Night"))
        Device.waitUntil("the apps to be free") { apps.none { it.isSuspended() } }
        // Nothing of Frostnap covers the home screen.
        HomeScreen.find("Night")
        assertFalse(Frostnap.hasTag(Status.READY.tag))
    }

    @Test
    fun withoutShizuku_saysWhatIsMissingAndOpensTheApp() {
        Device.ui.pressHome()
        Shizuku.stop()
        Frostnap.forceStop()
        assertEquals("Night did not change. Start Shizuku.", tap("Night"))
        Frostnap.waitForStatus(Status.NOT_RUNNING)
    }

    @Test
    fun shortcut_followsTheProfile() {
        // The home screen holds a new shortcut, with the name it had then, until the person goes there.
        // A name that changes before that only shows after the home screen starts again, which is not up to Frostnap.
        HomeScreen.find("Night")

        Frostnap.open()
        Frostnap.tap("editProfile")
        Frostnap.type("profileName", "Evening")
        Frostnap.tap("saveProfile")
        // Back in the profile, which means that it was saved.
        Frostnap.find("editProfile")
        HomeScreen.find("Evening")

        Frostnap.open()
        Frostnap.tap("deleteProfile")
        Frostnap.tap("confirm")
        Frostnap.find("noProfile")
        // Frostnap gives the reason to Android. The home screen shows it up to Android 14, and newer ones can have a message of their own.
        val reason = "This profile was deleted"
        Device.waitUntil("Android to have the reason") { "disabledMessage=$reason," in Device.run("dumpsys shortcut") }
        val message = tap("Evening")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM || message != "Shortcut isn't available") {
            assertEquals(reason, message)
        }
    }

    private fun tap(label: String): String {
        val icon = HomeScreen.find(label)
        return Device.messageAfter { icon.click() }
    }
}
