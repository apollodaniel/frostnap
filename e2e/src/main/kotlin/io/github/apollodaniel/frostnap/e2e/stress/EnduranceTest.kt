package io.github.apollodaniel.frostnap.e2e.stress

import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Status
import org.junit.Assert.assertFalse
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
        Device.waitUntil("a new privileged process, round $it") {
            Device.processNamed(service).let { now ->
                now != null &&
                    now.pid != before.pid
            }
        }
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

    @Test
    fun randomTouches_doNotStopTheApp() {
        // The quick settings have a button that powers the device off, and the touches found it once.
        Device.run("cmd statusbar send-disable-flag statusbar-expansion")
        try {
            assertTrue("The quick settings can still open", isShadeBlocked())
            for (seed in 1..5) {
                val output = Device.run("monkey -p ${Device.target} -s $seed --pct-syskeys 0 --throttle 20 4000", limitSeconds = 170)
                assertFalse("Seed $seed: ${output.takeLast(2_000)}", "CRASH" in output || "NOT RESPONDING" in output)
            }
        } finally {
            Device.run("cmd statusbar send-disable-flag none")
        }
        Frostnap.clearData()
        Frostnap.openConnected()
    }

    private fun isShadeBlocked() = Regex("mDisabled1=0x([0-9a-f]+)").findAll(Device.run("dumpsys statusbar")).any {
        it.groupValues[1].toLong(16) and DISABLE_EXPAND != 0L
    }

    private companion object {
        /** `StatusBarManager.DISABLE_EXPAND`, which is not public. */
        const val DISABLE_EXPAND = 0x00010000L
    }
}
