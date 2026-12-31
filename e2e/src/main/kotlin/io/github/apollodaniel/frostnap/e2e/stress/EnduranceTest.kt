package io.github.apollodaniel.frostnap.e2e.stress

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Status
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The same things many times over. Too long for a pull request, so it runs every night. */
class EnduranceTest : E2eTest() {
    override val limitMinutes get() = 15L

    private val service = "${Device.target}:privileged"

    @Before
    fun connected() = Frostnap.openConnected()

    @Test
    fun serviceKilled_100Times() = repeat(100) {
        val before = Device.waitFor("the privileged process, round $it") { Device.processNamed(service) }
        Device.run("kill -9 ${before.pid}")
        val after = Device.waitFor("a new privileged process, round $it") {
            Device.processNamed(service)?.takeIf { now -> now.pid != before.pid }
        }
        // The next round must not end a process that is still starting: Shizuku takes 30 s to forget one of those.
        // The screen is not enough to know, because it shows the state from before for a moment.
        Device.waitUntil("the new process to reach Shizuku, round $it") {
            "send binder" in Device.run("logcat -d --pid=${after.pid} -s ShizukuServiceStarter")
        }
        SystemClock.sleep(300)
        Frostnap.waitForRecovery()
    }

    @Test
    fun shizukuRestarted_30Times() = repeat(30) {
        Shizuku.stop()
        Frostnap.waitForStatus(Status.NOT_RUNNING)
        Device.ui.pressHome()
        Shizuku.start()
        Frostnap.open()
        Frostnap.waitForStatus(Status.READY)
    }

    @Test
    fun screenOffWithDoze_60Times() {
        try {
            repeat(60) {
                Device.run("input keyevent KEYCODE_SLEEP")
                Device.waitUntil("the screen to go off, round $it") { !Device.ui.isScreenOn }
                val answer = Device.run("dumpsys deviceidle force-idle")
                assertTrue("Round $it: $answer", "idle mode" in answer)
                Device.run("dumpsys deviceidle unforce")
                Device.ui.wakeUp()
                Device.run("wm dismiss-keyguard")
                Frostnap.waitForStatus(Status.READY)
            }
        } finally {
            Device.run("dumpsys deviceidle unforce")
        }
    }
}
