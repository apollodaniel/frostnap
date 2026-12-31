package io.github.apollodaniel.frostnap.e2e.access

import androidx.test.uiautomator.By
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Status
import org.junit.Test

/** The app has to say what is missing, one step at a time. */
class WithoutShizukuTest : E2eTest() {
    @Test
    fun notInstalled_offersTheDownload() {
        Shizuku.uninstall()
        Frostnap.reopen()
        Frostnap.waitForStatus(Status.NOT_INSTALLED)
        Frostnap.find("primaryAction")
    }

    @Test
    fun installedButStopped_opensShizuku() {
        Shizuku.install()
        Shizuku.stop()
        Frostnap.reopen()
        Frostnap.waitForStatus(Status.NOT_RUNNING)
        Frostnap.tap("primaryAction")
        Device.waitUntil("the Shizuku app on the screen") { Device.ui.hasObject(By.pkg(Shizuku.PACKAGE).depth(0)) }
    }

    @Test
    fun installedWhileOpen_isNoticedOnReturn() {
        Shizuku.uninstall()
        Frostnap.reopen()
        Frostnap.waitForStatus(Status.NOT_INSTALLED)
        Device.ui.pressHome()
        Shizuku.install()
        Frostnap.open()
        Frostnap.waitForStatus(Status.NOT_RUNNING)
    }
}
