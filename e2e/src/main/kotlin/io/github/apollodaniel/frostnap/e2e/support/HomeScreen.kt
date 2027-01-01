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

    /** Says yes to the window that asks where a new shortcut goes. */
    fun accept() {
        Device.waitFor("the window of the shortcut") { Device.ui.findObject(By.pkg(launcher).text(ADD)) }.click()
        Device.waitUntil("the window to close") { !Device.ui.hasObject(By.pkg(launcher).text(ADD)) }
    }

    /** It can be on another page. The pages are named by their id, because on the first one there is another element that scrolls. */
    fun find(label: String): UiObject2 {
        Device.ui.pressHome()
        return Device.waitFor("$label on the home screen") {
            Device.ui.findObject(By.pkg(launcher).text(label)) ?: run {
                Device.ui.findObject(By.res(launcher, "workspace"))?.scroll(Direction.RIGHT, 1f)
                null
            }
        }
    }

    private val ADD = Regex("(?i)add to home screen|add automatically").toPattern()
}
