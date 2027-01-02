package io.github.apollodaniel.frostnap.e2e.support

import android.content.ComponentName
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction

/** The tile of Frostnap in the quick settings. */
object QuickTile {
    /** Short, as Android writes it in its report: the release has the package of its classes, and the preview has not. */
    private val component = ComponentName(Device.target, "io.github.apollodaniel.frostnap.triggers.SwitchTile").flattenToShortString()

    /** What the tile shows, as the system keeps it. */
    data class Look(val label: String, val subtitle: String, val on: Boolean)

    /** It stays there for the next tests. Adding it again changes nothing. */
    fun add() {
        Device.run("cmd statusbar add-tile $component")
    }

    /** Opens the panel where the tile is. Android asks a tile what to show only while its page is on the screen. */
    fun open() {
        Device.run("cmd statusbar expand-settings")
        val name = Regex(".*(Night|Frostnap).*").toPattern()
        Device.waitUntil("the page of the tile", 40_000) {
            // A small tile, as in Android 17, has no text that can be seen.
            Device.ui.hasObject(By.pkg(SYSTEM).text(name)) || Device.ui.hasObject(By.pkg(SYSTEM).desc(name)) || run {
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
