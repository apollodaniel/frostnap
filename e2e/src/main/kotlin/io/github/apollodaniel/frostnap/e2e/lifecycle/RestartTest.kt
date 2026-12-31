package io.github.apollodaniel.frostnap.e2e.lifecycle

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Status
import org.junit.Test

/** The two halves around a restart of the device, or around an update. The runner does what comes in between. */
class RestartTest : E2eTest() {
    @Test
    fun before_choosesAndConnects() {
        Shizuku.start()
        Frostnap.clearData()
        Frostnap.open()
        Frostnap.waitForStatus(Status.NEEDS_PERMISSION)
        Frostnap.tap("primaryAction")
        Shizuku.allow()
        Frostnap.waitForStatus(Status.READY)
        Frostnap.tap("openSettings")
        Frostnap.tap("theme_dark")
        Device.waitUntil("the dark theme") { Frostnap.find("theme_dark").let { it.isChecked || it.isSelected } }
        // Android and Shizuku write a new permission to the storage up to 10 s later, and a restart does not wait for it.
        SystemClock.sleep(15_000)
    }

    /** Android stops Shizuku on a restart. The app says so, and goes back to work when it returns. */
    @Test
    fun after_keepsChoicesAndConnectsAgain() {
        Frostnap.reopen()
        if (!Shizuku.isRunning()) {
            Frostnap.waitForStatus(Status.NOT_RUNNING)
            Device.ui.pressHome()
            Shizuku.start()
            Frostnap.open()
        }
        Frostnap.waitForStatus(Status.READY)
        Frostnap.tap("openSettings")
        Device.waitUntil("the dark theme to be kept") { Frostnap.find("theme_dark").let { it.isChecked || it.isSelected } }
    }
}
