package io.github.apollodaniel.frostnap.e2e.doze

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.Assert.assertEquals
import org.junit.Test

/** In two parts, with a restart of the device between them. Android keeps the notifications hidden through it. */
class SilenceRestartTest : E2eTest() {
    private val app = Sleeper(1)

    @Test
    fun before_hides() {
        Doze.reset()
        app.reset()
        Frostnap.allowNotifications()
        Frostnap.openConnected()
        Frostnap.tap("openSettings")
        // An earlier test may have turned it on.
        if (!Frostnap.find("doze").isChecked) Frostnap.tap("doze")
        Frostnap.waitUntilChosen("doze")
        Frostnap.tap("openSilent")
        Frostnap.search(app.label)
        Frostnap.tap("choose_${app.name}")
        Frostnap.waitUntilChosen("choose_${app.name}")
        Device.run("dumpsys battery unplug")
        Doze.screenOff()
        Device.waitUntil("the app to be silent") { app.distractions() == HIDE }
        // Android writes what it knows about the packages a while after it changes.
        SystemClock.sleep(12_000)
    }

    @Test
    fun after_comesBack() {
        assertEquals("Before there is access", HIDE, app.distractions())
        Shizuku.start()
        // Android 17 does not tell Frostnap that Shizuku started. It finds out when the screen turns off or on.
        Doze.screenOff()
        Doze.screenOn()
        Device.waitUntil("the app to have its notifications back", 30_000) { app.distractions() == 0 }
    }

    private companion object {
        /** `PackageManager.RESTRICTION_HIDE_NOTIFICATIONS`. */
        const val HIDE = 2
    }
}
