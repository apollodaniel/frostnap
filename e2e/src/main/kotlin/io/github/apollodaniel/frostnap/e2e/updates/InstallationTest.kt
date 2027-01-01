package io.github.apollodaniel.frostnap.e2e.updates

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** With real installations and the real 5 minutes, so it takes long. */
class InstallationTest : E2eTest() {
    override val limitMinutes get() = 20L

    private val app = Sleeper(1)

    @Before
    fun openTheWindow() {
        Doze.reset()
        app.reset()
        Sleeper.store.install()
        Frostnap.clearData()
        Frostnap.allowNotifications()
        Frostnap.openConnected()
        Frostnap.search(app.label)
        Frostnap.tap("freeze_${app.name}")
        Frostnap.waitForFrozen(app)
        Frostnap.tap("openSettings")
        Frostnap.tap("update_droidify")
        Device.waitUntil("the app to be free") { !app.isSuspended() }
    }

    @After
    fun reset() {
        Doze.reset()
        Frostnap.clearData()
        Sleeper.store.uninstall()
        app.reset()
    }

    @Test
    fun runningInstallation_keepsTheWindowOpen_andTheAppsFreeze5MinutesAfterIt() {
        val apk = "/data/local/tmp/update.apk"
        Device.run("cp ${Device.run("pm path ${app.name}").trim().removePrefix("package:")} $apk")
        val size = Device.run("stat -c %s $apk").trim()
        Doze.screenOff()
        SystemClock.sleep(4 * 60_000)

        // An update of the app that was frozen, as a store does it.
        val answer = Device.run("pm install-create -i ${Sleeper.store.name} -r -S $size")
        val id = Regex("\\[(\\d+)]").find(answer)!!.groupValues[1]
        Device.run("pm install-write -S $size $id base.apk $apk")
        SystemClock.sleep(3 * 60_000)
        assertFalse("It closed 7 minutes after the screen turned off, in the middle of an installation", app.isSuspended())
        assertTrue("Success" in Device.run("pm install-commit $id"))
        val end = SystemClock.elapsedRealtime()

        Device.waitUntil("the app to be frozen again", 6 * 60_000) { app.isSuspended() }
        val minutes = (SystemClock.elapsedRealtime() - end) / 60_000.0
        assertTrue("It closed $minutes minutes after the installation", minutes in 4.9..5.5)
        Device.run("rm $apk")
    }
}
