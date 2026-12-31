package io.github.apollodaniel.frostnap.e2e.lifecycle

import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import org.junit.After
import org.junit.Before
import org.junit.Test

class SettingsTest : E2eTest() {
    @Before
    fun openSettings() {
        Frostnap.clearData()
        Frostnap.open()
        Frostnap.tap("openSettings")
        expectTheme("theme_system")
    }

    @After
    fun upright() {
        Device.ui.setOrientationNatural()
        Device.ui.unfreezeRotation()
    }

    @Test
    fun choices_surviveAForcedStop() {
        choose()
        Frostnap.reopen()
        Frostnap.tap("openSettings")
        expectChoices()
    }

    @Test
    fun screen_survivesRotation() {
        choose()
        Device.ui.setOrientationLeft()
        expectChoices()
        Device.ui.setOrientationNatural()
        expectChoices()
    }

    @Test
    fun screen_survivesTheSystemClosingTheApp() {
        choose()
        Device.ui.pressHome()
        val before = Device.waitFor("the app process") { Frostnap.pid() }
        // Only closes an app that is in the background, as Android does when it needs memory.
        Device.waitUntil("the system to close the app") {
            Device.run("am kill ${Device.target}")
            Frostnap.pid() != before
        }
        // The same intent as the launcher brings the old screen back, with its saved state.
        Device.run("monkey -p ${Device.target} -c android.intent.category.LAUNCHER 1")
        expectChoices()
    }

    @Test
    fun back_returnsToTheHomeScreen() {
        Device.ui.pressBack()
        Frostnap.find("openAbout")
        Frostnap.tap("openAbout")
        Frostnap.tap("back")
        Frostnap.find("openAbout")
    }

    private fun choose() {
        Frostnap.tap("theme_dark")
        expectTheme("theme_dark")
        Frostnap.tap("dynamicColor")
        Device.waitUntil("wallpaper colors off") { !Frostnap.find("dynamicColor").isChecked }
    }

    private fun expectChoices() {
        expectTheme("theme_dark")
        Device.waitUntil("wallpaper colors still off") { !Frostnap.find("dynamicColor").isChecked }
    }

    private fun expectTheme(tag: String) {
        Device.waitUntil("$tag to be selected") { Frostnap.find(tag).let { it.isChecked || it.isSelected } }
    }
}
