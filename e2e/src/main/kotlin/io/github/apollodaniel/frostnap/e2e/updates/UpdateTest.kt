package io.github.apollodaniel.frostnap.e2e.updates

import android.os.SystemClock
import android.widget.EditText
import androidx.test.uiautomator.By
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The update window, with a small app in the place of Droid-ify. */
open class UpdateTest : E2eTest() {
    private val app = Sleeper(1)
    private val store = Sleeper.store

    @Before
    fun freezeOne() {
        Doze.reset()
        app.reset()
        store.install()
        store.forceStop()
        Frostnap.clearData()
        Frostnap.allowNotifications()
        Frostnap.openConnected()
        Frostnap.search(app.label)
        Frostnap.tap("freeze_${app.name}")
        Frostnap.waitForFrozen(app)
    }

    @After
    fun reset() {
        Device.ui.pressHome()
        Doze.reset()
        Device.run("settings delete system time_12_24")
        Frostnap.clearData()
        store.uninstall()
        app.reset()
    }

    @Test
    fun appsAreFreeBeforeTheStoreOpens_andFreezeAgainAtOnce() {
        Frostnap.tap("openSettings")
        Frostnap.tap("update_droidify")
        Device.waitUntil("the store to open") { store.isRunning() }
        assertFalse("The store opened before the app was free", app.isSuspended())

        pressInNotification("The apps are free to update", "Freeze again")
        Device.waitUntil("the app to be frozen again") { app.isSuspended() }
        Device.waitUntil("the service to stop") { !serviceRuns() }
    }

    @Test
    fun whileOpen_theScreenDoesNotForceDoze() {
        Device.run("dumpsys battery unplug")
        Frostnap.turnOnDoze()
        Frostnap.tap("openSettings")
        Frostnap.tap("update_droidify")
        Device.waitUntil("the app to be free") { !app.isSuspended() && store.isRunning() }

        Doze.screenOff()
        SystemClock.sleep(8_000)
        assertFalse("Doze in the middle of the updates", Doze.deep() == Doze.IDLE)
        assertFalse("Frozen in the middle of the updates", app.isSuspended())

        Doze.screenOn()
        Frostnap.open()
        Frostnap.tap("back")
        Frostnap.tap("freezeAgain")
        Device.waitUntil("the app to be frozen again") { app.isSuspended() }
        Doze.screenOff()
        Device.waitUntil("Doze", 10_000) { Doze.deep() == Doze.IDLE }
    }

    @Test
    fun withoutAStore_itsOptionIsNotShown() {
        Frostnap.tap("openSettings")
        Frostnap.find("update_droidify")
        store.uninstall()
        Frostnap.reopen()
        Frostnap.tap("openSettings")
        Frostnap.find("dynamicColor")
        assertFalse("Droid-ify is not installed", Frostnap.hasTag("update_droidify"))
    }

    @Test
    fun withoutShizuku_itSaysWhatIsMissing_andChangesNothing() {
        Shizuku.stop()
        Frostnap.tap("openSettings")
        Frostnap.tap("update_droidify")
        SystemClock.sleep(10_000)
        assertFalse("The store opened", store.isRunning())
        assertTrue("The app is not frozen", app.isSuspended())
        assertFalse("The window is open", serviceRuns())
    }

    /** In Doze, where a common alarm would wait for the next maintenance. */
    @Test
    fun reminder_comesAtTheChosenTime_alsoInDoze() {
        Device.run("settings put system time_12_24 24")
        Frostnap.tap("openSettings")
        Frostnap.tap("updateReminder")
        Frostnap.waitUntilChosen("updateReminder")
        Frostnap.tap("updateTime")
        // At least one whole minute from now, to have time to enter Doze.
        val time = LocalDateTime.now().plusMinutes(2).truncatedTo(ChronoUnit.MINUTES)
        typeTime("hour", time.hour)
        typeTime("minutes", time.minute)
        Frostnap.tap("saveTime")
        Device.waitUntil("the new time") { Device.ui.hasObject(By.text("%02d:%02d".format(time.hour, time.minute))) }

        Device.run("dumpsys battery unplug")
        Doze.screenOff()
        Doze.force()
        assertEquals(Doze.IDLE, Doze.deep())
        Device.waitUntil("the reminder", 150_000) { "channel=reminder" in Device.run("dumpsys notification --noredact") }
        val late = Duration.between(time, LocalDateTime.now()).seconds
        assertTrue("It came $late s after its time", late in 0..20)

        Doze.reset()
        openNotification("Time to update your apps")
        Device.waitUntil("the app to be free") { !app.isSuspended() }
    }

    /** Only the field that is in use can be typed in. The other one is a button that changes to it. */
    private fun typeTime(field: String, value: Int) {
        val text = "%02d".format(value)
        Device.waitUntil("the time to have $text in $field") {
            val place = Device.ui.findObject(By.desc("for $field")) ?: Device.ui.findObject(By.desc("Select $field"))
            val input = Device.ui.findObject(By.clazz(EditText::class.java))
            when {
                place == null || input == null -> false

                input.visibleCenter != place.visibleCenter -> {
                    place.click()
                    false
                }

                input.text == text -> true

                else -> {
                    input.text = text
                    false
                }
            }
        }
    }

    private fun openNotification(title: String) {
        Device.waitFor("the notification $title") { Device.ui.findObject(By.text(title)) ?: expand() }.click()
    }

    /** Right after the screen turns on, Android can ignore it, so it is asked again. */
    private fun expand(): Nothing? {
        Device.run("cmd statusbar expand-notifications")
        SystemClock.sleep(1_000)
        return null
    }

    /** The quiet ones only show their buttons after they are expanded. */
    private fun pressInNotification(title: String, button: String) {
        Device.waitUntil("the button $button") {
            Device.ui.findObject(By.text(button))?.click() ?: run {
                expand()
                val line = Device.ui.findObject(By.text(title))?.visibleCenter?.y
                Device.ui.findObjects(By.res("android:id/expand_button").desc("Expand"))
                    .firstOrNull { line != null && line in it.visibleBounds.top..it.visibleBounds.bottom }?.click()
                return@waitUntil false
            }
            true
        }
    }

    private fun serviceRuns() = "UpdateService" in Device.run("dumpsys activity services ${Device.target}")
}
