package io.github.apollodaniel.frostnap.e2e.doze

import android.os.Build
import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.AsShell
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Output
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** What the ADB user can do to the apps in Doze, without Frostnap in between. */
class DozeAppsProbeTest : E2eTest() {
    private val app = Sleeper(1)

    @Before
    fun prepare() {
        app.reset()
        reset()
    }

    @After
    fun reset() {
        Doze.ask("whitelist -${app.name}")
        AsShell.distract(0, listOf(app.name))
    }

    @Test
    fun exemption_isAddedAndRemoved() {
        val before = Doze.ask("whitelist")
        note("add: ${Doze.ask("whitelist +${app.name}")}")
        assertTrue(Doze.ask("whitelist").lines().any { it.startsWith("user,${app.name},") })
        note("remove: ${Doze.ask("whitelist -${app.name}")}")
        assertEquals(before, Doze.ask("whitelist"))
        note(before)
    }

    /** The notification is kept, out of sight, and comes back. The app is not closed, and keeps its permission. */
    @Test
    fun notifications_areHiddenAndComeBack() {
        app.post()
        Device.waitUntil("the notification") { app.showsNotification() == true }
        assertEquals(0, app.distractions())
        val answer = AsShell.distract(HIDE, listOf(app.name))
        note("hide: $answer")
        assertEquals(HIDE, app.distractions())
        Device.waitUntil("the notification to hide") { app.showsNotification() == false }
        assertTrue("The app was closed", app.isRunning())
        // One that comes while it is hidden is hidden too.
        app.post()
        Device.waitUntil("the app to run again") { app.isRunning() }
        assertFalse("A new notification was shown", app.showsNotification() == true)
        AsShell.distract(0, listOf(app.name))
        assertEquals(0, app.distractions())
        Device.waitUntil("the notification to come back") { app.showsNotification() == true }
    }

    /** The other two ways, and why they are not used. It only takes notes, because each version answers in its own way. */
    @Test
    fun notifications_otherWays() {
        Device.run("cmd appops set ${app.name} POST_NOTIFICATION ignore")
        app.post()
        SystemClock.sleep(2_000)
        note("with the mode ignore, a new notification shows: ${app.showsNotification()}")
        Device.run("cmd appops set ${app.name} POST_NOTIFICATION allow")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        app.post()
        Device.waitUntil("the app to run") { app.isRunning() }
        Device.run("pm revoke ${app.name} android.permission.POST_NOTIFICATIONS")
        SystemClock.sleep(2_000)
        note("without the permission, the app runs: ${app.isRunning()}")
    }

    private fun note(text: String) = Output.note("doze-apps.txt", "[${Build.VERSION.SDK_INT}] $text")

    private companion object {
        /** `PackageManager.RESTRICTION_HIDE_NOTIFICATIONS`. */
        const val HIDE = 2
    }
}
