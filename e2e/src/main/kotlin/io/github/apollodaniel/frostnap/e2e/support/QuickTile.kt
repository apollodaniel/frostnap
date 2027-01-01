package io.github.apollodaniel.frostnap.e2e.support

import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction

/** The tile of Frostnap in the quick settings. */
object QuickTile {
    private val component = "${Device.target}/io.github.apollodaniel.frostnap.triggers.SwitchTile"

    /** What the tile shows, as the system keeps it. */
    data class Look(val label: String, val subtitle: String, val on: Boolean)

    /**
     * Once is enough, and no test takes it away: when a tile is removed and added again, Android can go on talking to the
     * service with the key of the old one, and then refuses what the tile says.
     */
    fun add() {
        Device.run("cmd statusbar add-tile $component")
    }

    /** Opens the panel where the tile is. Android asks a tile what to show only while its page is on the screen. */
    fun open() {
        Device.run("cmd statusbar expand-settings")
        val name = By.pkg(SYSTEM).text(Regex(".*(Night|Frostnap).*").toPattern())
        Device.waitUntil("the page of the tile") {
            Device.ui.hasObject(name) || run {
                // A new tile is the first one, and the panel can open on the page it had before.
                Device.ui.findObject(By.pkg(SYSTEM).scrollable(true))?.scroll(Direction.LEFT, 1f)
                false
            }
        }
    }

    fun close() {
        Device.run("cmd statusbar collapse")
    }

    fun click() {
        Device.run("cmd statusbar click-tile $component")
    }

    fun waitFor(look: Look) {
        try {
            Device.waitUntil("the tile") { read() == look }
        } catch (e: AssertionError) {
            throw AssertionError("The tile shows ${read()}, and not $look", e)
        }
    }

    fun subtitle(): String? = read()?.subtitle

    private fun read(): Look? {
        val report = Device.run("dumpsys activity service com.android.systemui/.SystemUIService")
        val line = report.lines().firstOrNull { "State[spec=custom($component)" in it } ?: return null

        fun field(name: String) = Regex("\\b$name=([^,\\]]*)").find(line)?.groupValues?.get(1).orEmpty()
        return Look(field("label"), field("secondaryLabel"), on = field("state") == ACTIVE)
    }

    private const val SYSTEM = "com.android.systemui"

    /** `Tile.STATE_ACTIVE` */
    private const val ACTIVE = "2"
}
