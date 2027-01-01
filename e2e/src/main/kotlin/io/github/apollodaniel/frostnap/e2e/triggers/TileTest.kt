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
import org.junit.AfterClass
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test

/**
 * The quick settings tile, checked against what Android says about the tile and about the apps.
 *
 * Android binds the tile again each time the app is killed, and after a few times it gives up until the panel rests. So the
 * data is cleared once, before the tile is there, and only the tests that need it close the app.
 */
class TileTest : E2eTest() {
    @Before
    fun connect() {
        QuickTile.close()
        apps.forEach { it.reset() }
        Shizuku.start()
        Frostnap.open()
        Frostnap.waitForStatus(Status.READY)
    }

    @After
    fun close() = QuickTile.close()

    @Test
    fun tile_switchesTheChosenProfileAndShowsItsState() {
        choose("tile_Night")
        QuickTile.open()
        QuickTile.waitFor(Look("Night", "Not frozen", on = false))
        click(frozen = true)
        click(frozen = false)

        // What is done in the app shows in the tile too.
        QuickTile.close()
        Frostnap.open()
        Frostnap.tap("freezeProfile_Night")
        Device.waitUntil("the apps to be frozen") { apps.all { it.isSuspended() } }
        QuickTile.open()
        QuickTile.waitFor(Look("Night", "Frozen", on = true))
        click(frozen = false)
    }

    @Test
    fun tile_worksWithTheAppClosed() {
        choose("tile_Night")
        Device.ui.pressHome()
        Frostnap.forceStop()
        QuickTile.open()
        click(frozen = true)
        click(frozen = false)
    }

    @Test
    fun withoutProfile_opensTheApp() {
        choose("tileNone")
        Device.ui.pressHome()
        QuickTile.open()
        Device.waitUntil("the tile to ask for a profile") { QuickTile.subtitle() == "Choose a profile" }
        QuickTile.click()
        Frostnap.waitForStatus(Status.READY)
    }

    @Test
    fun withoutShizuku_saysWhatIsMissingAndOpensTheApp() {
        choose("tile_Night")
        Device.ui.pressHome()
        Shizuku.stop()
        Frostnap.forceStop()
        QuickTile.open()
        QuickTile.waitFor(Look("Night", "Start Shizuku", on = false))
        QuickTile.click()
        Frostnap.waitForStatus(Status.NOT_RUNNING)
    }

    private fun click(frozen: Boolean) {
        QuickTile.click()
        Device.waitUntil("the apps to be ${if (frozen) "frozen" else "free"}") { apps.all { it.isSuspended() == frozen } }
        QuickTile.waitFor(Look("Night", if (frozen) "Frozen" else "Not frozen", on = frozen))
    }

    private fun choose(tag: String) {
        Frostnap.tap("openSettings")
        Frostnap.tap(tag)
        Frostnap.waitUntilChosen(tag)
        Frostnap.tap("back")
    }

    companion object {
        private val apps = listOf(Sleeper(1), Sleeper(2))

        @BeforeClass
        @JvmStatic
        fun prepare() {
            apps.forEach { it.reset() }
            Frostnap.clearData()
            Frostnap.openConnected()
            Frostnap.createProfile("Night", apps)
            QuickTile.add()
        }

        @AfterClass
        @JvmStatic
        fun reset() {
            Frostnap.clearData()
            apps.forEach { it.reset() }
        }
    }
}
