package io.github.apollodaniel.frostnap.e2e.root

import android.net.Uri
import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Root
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import io.github.apollodaniel.frostnap.e2e.support.Status
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** What only root does, and what happens when it is refused, comes and goes. */
class RootTest : E2eTest() {
    private val app = Sleeper(1)
    private val other = Sleeper(2)

    @Before
    fun freshStart() {
        app.reset()
        other.reset()
        Frostnap.clearData()
    }

    @After
    fun noRoot() = Root.refuse()

    /** Frostnap may not run the `su` of the emulator, as on a phone where it was not allowed. */
    @Test
    fun refused_saysWhatToDo_andWaits() {
        Frostnap.openConnected()
        Frostnap.chooseAccess("root")
        Frostnap.waitForStatus(Status.NOT_INSTALLED)
        assertNull("The service of Shizuku did not end", Root.service)
        Frostnap.find("primaryAction")
        Frostnap.find("chooseAccess")

        // Shizuku is still there, and Frostnap does not go back to it by itself.
        Frostnap.reopen()
        Frostnap.waitForStatus(Status.NOT_INSTALLED)

        assumeTrue("This device has no su", Root.isAvailable())
        Root.allow(answerLast = false)
        Frostnap.tap("primaryAction")
        Frostnap.waitForStatus(Status.READY)
        assertEquals("root", Root.service?.user)
    }

    @Test
    fun serviceKilled_startsAgain_andEndsWithTheApp() {
        connect()
        val before = Root.service!!.pid
        Root.killService()
        Frostnap.waitForRecovery()
        assertNotEquals(before, Root.service?.pid)

        Frostnap.forceStop()
        Device.waitUntil("the service to end with the app") { Root.service == null }
    }

    @Test
    fun hiding_takesTheAppAway_andGivesItBack() {
        connect()
        hide(app)
        assertTrue("Not hidden", app.isHidden())
        assertFalse("It is still running", app.isRunning())
        assertFalse("It is still there for the others", app.name in Device.run("pm list packages"))

        // The list has to know it after the app opens again, too.
        Frostnap.openConnected()
        Frostnap.search(app.label)
        Frostnap.waitForFrozen(app)
        Frostnap.tap("unfreeze_${app.name}")
        Frostnap.waitForFree(app)
        assertFalse("Still hidden", app.isHidden())
        app.wake()
    }

    @Test
    fun fromShizukuToRootAndBack_keepsWhatTheNextOneCanUndo() {
        assumeTrue("This device has no su", Root.isAvailable())
        Frostnap.openConnected()
        Frostnap.createProfile("Games", listOf(app))
        Frostnap.tap("freezeProfile_Games")
        Device.waitUntil("${app.name} to be suspended") { app.isSuspended() }

        connect()
        assertTrue("The change unfroze the app", app.isSuspended())
        Frostnap.find("profile_Games")
        hide(other)
        Frostnap.chooseAccess("shizuku")
        Frostnap.waitForStatus(Status.READY)
        assertEquals("shell", Root.service?.user)
        assertFalse("The hidden app was left behind", other.isHidden())
        assertTrue("The suspended app was unfrozen", app.isSuspended())

        Frostnap.search(app.label)
        Frostnap.tap("unfreeze_${app.name}")
        Frostnap.waitForFree(app)
        assertFalse("What root kept cannot be undone", app.isSuspended())
    }

    @Test
    fun onlyRoot_mayHandOverTheService() {
        connect()
        val before = Root.service?.pid
        val uri = "content://${Device.target}.root"
        val context = InstrumentationRegistry.getInstrumentation().context
        assertThrows(SecurityException::class.java) { context.contentResolver.call(Uri.parse(uri), "handOver", null, Bundle()) }
        val answer = Device.run("content call --uri $uri --method handOver")
        assertFalse("The shell user could call it: $answer", "Result: Bundle" in answer)
        assertEquals(before, Root.service?.pid)
        Frostnap.waitForStatus(Status.READY)
    }

    private fun connect() {
        assumeTrue("This device has no su", Root.isAvailable())
        Root.allow()
        Frostnap.openConnected()
        assertEquals("root", Root.service?.user)
    }

    private fun hide(app: Sleeper) {
        Frostnap.search(app.label)
        Frostnap.tap("app_${app.name}")
        Frostnap.tap("hide")
        Frostnap.find("unfreeze")
        Frostnap.tap("back")
        Frostnap.waitForFrozen(app)
    }
}
