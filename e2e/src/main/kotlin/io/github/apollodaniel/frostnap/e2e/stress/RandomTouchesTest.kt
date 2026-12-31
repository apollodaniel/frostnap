package io.github.apollodaniel.frostnap.e2e.stress

import androidx.test.platform.app.InstrumentationRegistry
import io.github.apollodaniel.frostnap.e2e.support.AdminReceiver
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Thousands of touches anywhere in the app. It has a device of its own because it takes the longest. */
class RandomTouchesTest : E2eTest() {
    override val limitMinutes get() = 15L

    @Before
    fun connected() {
        // The touches freeze whatever they find. An administrator of the device is protected, so the tests go on.
        val tests = InstrumentationRegistry.getInstrumentation().context.packageName
        val answer = Device.run("dpm set-active-admin --user 0 $tests/${AdminReceiver::class.java.name}")
        check("Success" in answer) { "The tests are not protected: $answer" }
        Frostnap.openConnected()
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
