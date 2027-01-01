package io.github.apollodaniel.frostnap.e2e.screen

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Radio
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import org.junit.Assert.assertTrue
import org.junit.Test

/** In two parts, with a restart of the device between them, while everything is off. */
class SwitchRestartTest : E2eTest() {
    @Test
    fun before_turnsEverythingOff() {
        Doze.reset()
        Device.run("dumpsys battery unplug")
        Frostnap.clearData()
        Radio.reset()
        Frostnap.allowNotifications()
        Frostnap.openConnected()
        Frostnap.turnOff(Radio.there)
        Doze.screenOff()
        Device.waitUntil("everything to rest") { Radio.there.all { it.isAsleep() } }
        // Android and Shizuku write settings and a new permission up to 10 s later, and a restart does not wait for it.
        SystemClock.sleep(15_000)
    }

    @Test
    fun after_everythingReturnsWithoutOpeningTheApp() {
        assertTrue("The restart gave it back by itself, so this proves nothing", Radio.there.any { it.isAsleep() })
        try {
            Device.waitUntil("Frostnap to start by itself", 60_000) {
                "ScreenService" in
                    Device.run("dumpsys activity services ${Device.target}")
            }
            Shizuku.start()
            // Android 17 does not tell Frostnap that Shizuku started. It finds out when the screen turns off or on.
            Doze.screenOff()
            Doze.screenOn()
            Device.waitUntil("everything to return", 40_000) { Radio.there.none { it.isAsleep() } }
        } finally {
            // Also when it fails, so that the next test finds the radios on.
            Frostnap.clearData()
            Doze.reset()
            Radio.reset()
        }
    }
}
