package io.github.apollodaniel.frostnap.e2e.lifecycle

import androidx.test.uiautomator.By
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchTest : E2eTest() {
    @Test
    fun firstLaunch_showsTheHomeScreen() {
        Frostnap.clearData()
        Frostnap.open()
        Frostnap.find("openSettings")
        assertTrue(Frostnap.currentStatus().startsWith("status_"))
    }

    @Test
    fun opensFromTheLauncherIntent() {
        Frostnap.forceStop()
        Device.run("monkey -p ${Device.target} -c android.intent.category.LAUNCHER 1")
        Frostnap.passFirstUse()
        Frostnap.find("openSettings")
    }

    @Test
    fun hasNoInternetPermission() {
        val requested = Device.run("dumpsys package ${Device.target}")
        assertFalse("INTERNET is in the package", "android.permission.INTERNET" in requested)
    }

    @Test
    fun opensAndCloses_manyTimes() {
        repeat(10) {
            Frostnap.reopen()
            Frostnap.find("openSettings")
        }
    }

    @Test
    fun about_saysTheVersionAndTheAuthor() {
        Frostnap.reopen()
        Frostnap.tap("openAbout")
        val installed = Device.run("dumpsys package ${Device.target}").lines().first {
            "versionName=" in it
        }.substringAfter("versionName=").trim()
        assertEquals(installed, Frostnap.textOf("version"))
        Frostnap.find("author")
        assertTrue(Frostnap.has(By.textContains("Apollo Daniel")))
    }
}
