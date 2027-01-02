package io.github.apollodaniel.frostnap.e2e.support

import android.os.SystemClock
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2

/** The home screen of the device, which holds the shortcuts. */
object HomeScreen {
    private val launcher by lazy { Device.ui.launcherPackageName }

    /** Takes away what earlier tests left there. */
    fun clear() {
        Device.run("pm clear $launcher")
        SystemClock.sleep(2_000)
        Device.ui.pressHome()
    }

    /** Asks for a shortcut with the button [tag], and says yes to the window that asks where it goes. */
    fun pin(tag: String) {
        Frostnap.tap(tag)
        // A launcher that has just started again can lose the request.
        var askAgainAt = SystemClock.uptimeMillis() + 8_000
        Device.waitFor("the window of the shortcut", 40_000) {
            Device.ui.findObject(By.pkg(launcher).text(ADD)) ?: run {
                if (SystemClock.uptimeMillis() > askAgainAt && Frostnap.hasTag(tag)) {
                    askAgainAt = Long.MAX_VALUE
                    Frostnap.tap(tag)
                }
                null
            }
        }.click()
        Device.waitUntil("the window to close") { !Device.ui.hasObject(By.pkg(launcher).text(ADD)) }
    }

    /** It can be on another page. The pages are named by their id, because on the first one there is another element that scrolls. */
    fun find(label: String): UiObject2 {
        Device.ui.pressHome()
        // The home screen of Android 16.1 can keep a new shortcut in its queue until it starts again.
        var restartAt = SystemClock.uptimeMillis() + 8_000
        return Device.waitFor("$label on the home screen", 40_000) {
            Device.ui.findObject(By.pkg(launcher).text(label)) ?: run {
                if (SystemClock.uptimeMillis() > restartAt) {
                    restartAt = Long.MAX_VALUE
                    Device.run("am force-stop $launcher")
                    Device.ui.pressHome()
                }
                Device.ui.findObject(By.res(launcher, "workspace"))?.scroll(Direction.RIGHT, 1f)
                null
            }
        }
    }

    /** The packages that Android offers to the list of all apps. Opening the list needs another gesture on each version. */
    fun apps(): Set<String> =
        Device.run("cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER")
            .lines().filter { '/' in it }.map { it.trim().substringBefore('/') }.toSet()

    private val ADD = Regex("(?i)add to home screen|add automatically").toPattern()
}
