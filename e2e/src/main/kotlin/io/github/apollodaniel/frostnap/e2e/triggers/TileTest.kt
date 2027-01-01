package io.github.apollodaniel.frostnap.e2e.triggers

import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.QuickTile
import io.github.apollodaniel.frostnap.e2e.support.QuickTile.Look
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import io.github.apollodaniel.frostnap.e2e.support.Status
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test

/** The quick settings tile, checked against what Android says about the tile and about the apps. */
class TileTest : E2eTest() {
    private val apps = listOf(Sleeper(1), Sleeper(2))

    @Before
    fun prepare() {
        apps.forEach { it.reset() }
        Frostnap.clearData()
        Frostnap.openConnected()
    }

    @After
    fun reset() {
        QuickTile.close()
        Frostnap.clearData()
        apps.forEach { it.reset() }
    }

    @Test
    fun tile_switchesTheChosenProfileAndShowsItsState() {
        chooseProfile()
        QuickTile.open()
        QuickTile.waitFor(Look("Night", "Not frozen", on = false))
        QuickTile.click()
        Device.waitUntil("the apps to be frozen") { apps.all { it.isSuspended() } }
        QuickTile.waitFor(Look("Night", "Frozen", on = true))
        QuickTile.click()
        Device.waitUntil("the apps to be free") { apps.none { it.isSuspended() } }
        QuickTile.waitFor(Look("Night", "Not frozen", on = false))

        // What is done in the app shows in the tile too.
        QuickTile.close()
        Frostnap.open()
        Frostnap.tap("freezeProfile_Night")
        Device.waitUntil("the apps to be frozen") { apps.all { it.isSuspended() } }
        QuickTile.open()
        QuickTile.waitFor(Look("Night", "Frozen", on = true))
    }

    @Test
    fun tile_worksWithTheAppClosed() {
        chooseProfile()
        Device.ui.pressHome()
        Frostnap.forceStop()
        QuickTile.open()
        QuickTile.click()
        Device.waitUntil("the apps to be frozen") { apps.all { it.isSuspended() } }
        QuickTile.waitFor(Look("Night", "Frozen", on = true))
    }

    @Test
    fun withoutProfile_opensTheApp() {
        Device.ui.pressHome()
        QuickTile.open()
        Device.waitUntil("the tile to ask for a profile") { QuickTile.subtitle() == "Choose a profile" }
        QuickTile.click()
        Frostnap.waitForStatus(Status.READY)
    }

    @Test
    fun withoutShizuku_saysWhatIsMissingAndOpensTheApp() {
        chooseProfile()
        Device.ui.pressHome()
        Shizuku.stop()
        Frostnap.forceStop()
        QuickTile.open()
        QuickTile.waitFor(Look("Night", "Start Shizuku", on = false))
        QuickTile.click()
        Frostnap.waitForStatus(Status.NOT_RUNNING)
    }

    private fun chooseProfile() {
        Frostnap.createProfile("Night", apps)
        Frostnap.tap("openSettings")
        Frostnap.tap("tile_Night")
        Frostnap.waitUntilChosen("tile_Night")
        Frostnap.tap("back")
    }

    companion object {
        @BeforeClass
        @JvmStatic
        fun addTile() = QuickTile.add()
    }
}
