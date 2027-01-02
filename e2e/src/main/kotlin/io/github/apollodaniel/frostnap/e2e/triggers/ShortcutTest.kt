package io.github.apollodaniel.frostnap.e2e.triggers

import android.os.Build
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.HomeScreen
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import io.github.apollodaniel.frostnap.e2e.support.Status
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

/** The shortcut of a profile, from the button that makes it to the icon on the home screen. */
open class ShortcutTest : E2eTest() {
    private val apps = listOf(Sleeper(1), Sleeper(2))
    private val names = apps.map { it.name }

    @Before
    fun prepare() {
        HomeScreen.clear()
        apps.forEach { it.reset() }
        Frostnap.clearData()
        Frostnap.openConnected()
        Frostnap.createProfile("Night", apps)
        Frostnap.tap("profile_Night")
        HomeScreen.pin("pinProfile")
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
        closeApp()
        assertEquals("Night is the chosen profile", tap("Night"))
        Device.waitUntil("the apps to be frozen") { apps.all { it.isSuspended() } }

        closeApp()
        assertEquals("Night is not chosen anymore", tap("Night"))
        Device.waitUntil("the apps to be free") { apps.none { it.isSuspended() } }
        // Nothing of Frostnap covers the home screen.
        HomeScreen.find("Night")
        assertFalse(Frostnap.hasTag(Status.READY.tag))
    }

    /** The home screen takes away the icon of a disabled app and does not put it back. The list of all apps does. */
    @Test
    fun disabledApps_comeBackToTheLauncher() {
        Frostnap.open()
        Frostnap.tap("editProfile")
        Frostnap.tap("mode_disable")
        Frostnap.tap("saveProfile")
        Frostnap.find("editProfile")
        closeApp()
        assertEquals("Night is the chosen profile", tap("Night"))
        Device.waitUntil("the apps to be disabled") { apps.all { it.enabledState() == DISABLED } }
        Device.waitUntil("the apps to leave the launcher") { HomeScreen.apps().none { it in names } }

        assertEquals("Night is not chosen anymore", tap("Night"))
        Device.waitUntil("the apps to be enabled") { apps.none { it.enabledState() == DISABLED } }
        Device.waitUntil("the apps to be back in the launcher") { HomeScreen.apps().containsAll(names) }
    }

    @Test
    fun withoutAccess_saysWhatIsMissingAndOpensTheApp() {
        Device.ui.pressHome()
        loseAccess()
        Frostnap.forceStop()
        assertEquals("Night did not change. $missing.", tap("Night"))
        Frostnap.waitForStatus(withoutAccess)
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

    private companion object {
        /** What Android calls an app that the person turned off. */
        const val DISABLED = 3
    }

    private fun tap(label: String): String {
        val icon = HomeScreen.find(label)
        return Device.messageAfter { icon.click() }
    }
}
