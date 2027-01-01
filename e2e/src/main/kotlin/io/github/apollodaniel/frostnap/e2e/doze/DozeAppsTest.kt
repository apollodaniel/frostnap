package io.github.apollodaniel.frostnap.e2e.doze

import android.os.Build
import android.os.SystemClock
import androidx.test.uiautomator.By
import io.github.apollodaniel.frostnap.e2e.support.AsShell
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Output
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import io.github.apollodaniel.frostnap.e2e.support.Status
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The apps that escape Doze, the ones that stay silent in it, its statistics and the history as a file. */
class DozeAppsTest : E2eTest() {
    private val app = Sleeper(1)
    private val other = Sleeper(2)

    @Before
    fun prepare() {
        Doze.reset()
        Device.run("dumpsys battery unplug")
        listOf(app, other).forEach { it.reset() }
        AsShell.distract(0, listOf(app.name, other.name))
        Doze.ask("whitelist -${app.name}")
        Frostnap.clearData()
        Frostnap.allowNotifications()
        Frostnap.openConnected()
    }

    @After
    fun reset() {
        Doze.reset()
        Doze.ask("whitelist -${app.name}")
        AsShell.distract(0, listOf(app.name, other.name))
        Device.run("rm -f $FILE")
        Frostnap.clearData()
    }

    @Test
    fun exemptApps_areTheOnesOfAndroid() {
        val line = "user,${app.name},"
        openPage("openExempt")
        Frostnap.search(app.label)
        val choice = "choose_${app.name}"
        assertFalse(Frostnap.find(choice).isChecked)
        Frostnap.tap(choice)
        Device.waitUntil("Android to have the app in the list") { line in Doze.ask("whitelist") }
        Frostnap.waitUntilChosen(choice)
        Frostnap.tap(choice)
        Device.waitUntil("Android to have the app out of the list") { line !in Doze.ask("whitelist") }
        Device.waitUntil("the app to be out of the list") { !Frostnap.find(choice).isChecked }

        // As the settings of Android do it.
        Doze.ask("whitelist +${app.name}")
        Device.ui.pressHome()
        Frostnap.open()
        Frostnap.waitUntilChosen(choice)

        val system = Doze.ask("whitelist").lines().first { it.startsWith("system,") }.split(",")[1]
        Frostnap.search(system)
        Frostnap.find("locked_$system")
        val locked = Frostnap.find("choose_$system")
        assertTrue("$system is not marked", locked.isChecked)
        assertFalse("$system can be changed", locked.isEnabled)
    }

    @Test
    fun notifications_waitForTheScreen() {
        // Something else restricted it in another way, and that has to stay.
        AsShell.distract(HIDE_SUGGESTIONS, listOf(other.name))
        chooseSilent()
        app.post()
        Device.waitUntil("the notification") { app.showsNotification() == true }
        enterDoze()
        assertEquals(HIDE, app.distractions())
        assertEquals(HIDE or HIDE_SUGGESTIONS, other.distractions())
        Device.waitUntil("the notification to hide") { app.showsNotification() == false }
        Doze.screenOn()
        waitUntilGivenBack()
        Device.waitUntil("the notification to come back") { app.showsNotification() == true }
    }

    @Test
    fun notifications_comeBackWithShizuku() {
        AsShell.distract(HIDE_SUGGESTIONS, listOf(other.name))
        chooseSilent()
        enterDoze()
        // Shizuku writes the permission about 10 seconds after it is given. Stopped before that, it asks for it again.
        SystemClock.sleep(15_000)
        Shizuku.stop()
        Doze.screenOn()
        SystemClock.sleep(2_000)
        assertEquals("Without access nothing changes", HIDE, app.distractions())
        Shizuku.start()
        // Android 17 does not tell Frostnap that Shizuku started. It finds out when the screen turns off or on.
        Doze.screenOff()
        Doze.screenOn()
        waitUntilGivenBack()
    }

    /** One minute of Doze, with a maintenance window in the middle of it. */
    @Test
    fun timeInDoze_isTheOneOfAndroid() {
        Frostnap.turnOnDoze()
        Device.ui.pressHome()
        Device.run("dumpsys batterystats --reset")
        enterDoze()
        SystemClock.sleep(20_000)
        Doze.ask("step deep")
        Device.waitUntil("the maintenance window") { Doze.deep() == Doze.MAINTENANCE }
        SystemClock.sleep(6_000)
        Doze.ask("step deep")
        Device.waitUntil("Doze after the window") { Doze.deep() == Doze.IDLE }
        SystemClock.sleep(25_000)
        Doze.screenOn()
        Device.waitUntil("Doze to end") { Doze.deep() == Doze.ACTIVE }
        val report = Device.run("dumpsys batterystats")
        val line = report.lines().first { "Idle mode full time:" in it }
        val system = seconds(line.substringAfter(":").substringBefore("("))

        openPage("openStats")
        val shown = Frostnap.textOf("totalDoze")
        val windows = Frostnap.textOf("totalWindows")
        Output.note("doze-apps.txt", "[${Build.VERSION.SDK_INT}] Android: ${line.trim()} / Frostnap: $shown, $windows")
        // The first number is the time in Doze.
        val ours = Regex("\\d+").find(shown)!!.value.toDouble()
        assertTrue("Under a minute it is shown in seconds: $shown", "sec" in shown.substringBefore(","))
        assertEquals("Android: $line", system, ours, system * 0.05)
        assertTrue(windows, windows.startsWith("1 "))
        assertTrue(Frostnap.hasTag("totalBattery"))
    }

    @Test
    fun exportedHistory_hasOnlyNamesTimesAndResults() {
        Frostnap.turnOnDoze()
        Frostnap.createProfile("Secret", listOf(app), listOf("onScreenOff"))
        Device.ui.pressHome()
        enterDoze()
        Doze.screenOn()
        Device.waitUntil("Doze to end") { Doze.deep() == Doze.ACTIVE }
        openPage("openHistory")
        Device.run("rm -f $FILE")
        Frostnap.tap("exportHistory")
        // The button of the window in which Android asks where to save.
        Device.waitFor("the window of Android") { Device.ui.findObject(By.res("android:id/button1").enabled(true)) }.click()
        Device.waitUntil("the file") { "Doze" in Device.run("cat $FILE") }
        val text = Device.run("cat $FILE")
        Output.note("doze-apps.txt", "[${Build.VERSION.SDK_INT}] $text")
        assertTrue(text, "${app.name} DONE" in text)
        assertEquals(text, emptyList<String>(), text.trim().lines().filter { line -> line.isNotEmpty() && LINES.none { it.matches(line) } })
    }

    private fun chooseSilent() {
        Frostnap.turnOnDoze()
        openPage("openSilent")
        for (sleeper in listOf(app, other)) {
            Frostnap.search(sleeper.label)
            Frostnap.tap("choose_${sleeper.name}")
            Frostnap.waitUntilChosen("choose_${sleeper.name}")
        }
        Device.ui.pressHome()
    }

    private fun waitUntilGivenBack() = Device.waitUntil("the apps to have what they had") {
        app.distractions() == 0 && other.distractions() == HIDE_SUGGESTIONS
    }

    private fun enterDoze() {
        Doze.screenOff()
        Device.waitUntil("Doze", 10_000) { Doze.deep() == Doze.IDLE && !Doze.isForced() }
    }

    private fun openPage(tag: String) {
        Frostnap.reopen()
        // Without access, the lists of apps go back to the settings.
        Frostnap.waitForStatus(Status.READY)
        Frostnap.tap("openSettings")
        Frostnap.tap(tag)
    }

    /** As Android writes it: `1m 5s 300ms`. */
    private fun seconds(text: String): Double = Regex("(\\d+)(ms|[hms])").findAll(text).sumOf {
        val (number, unit) = it.destructured
        number.toDouble() * mapOf("h" to 3_600.0, "m" to 60.0, "s" to 1.0, "ms" to 0.001).getValue(unit)
    }

    private companion object {
        const val FILE = "/sdcard/Download/frostnap-history.txt"

        /** `PackageManager.RESTRICTION_*`. */
        const val HIDE_SUGGESTIONS = 1
        const val HIDE = 2

        const val TIME = """\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(Z|[+-]\d\d:\d\d)"""
        val LINES = listOf(
            Regex("(off|on|Doze since): $TIME"),
            Regex("Doze [A-Z]+"),
            Regex("Doze time: \\d+ s"),
            Regex("[A-Z_]+"),
            Regex("[a-zA-Z0-9_.]+ [A-Z_]+")
        )
    }
}
