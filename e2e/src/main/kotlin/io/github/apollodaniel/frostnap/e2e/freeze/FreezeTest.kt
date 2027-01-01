package io.github.apollodaniel.frostnap.e2e.freeze

import android.os.Build
import android.os.SystemClock
import androidx.test.uiautomator.By
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Owner
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import io.github.apollodaniel.frostnap.e2e.support.TestOwner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** What a person does with one app, checked against what Android says about it. */
open class FreezeTest : E2eTest() {
    private val app = Sleeper(1)
    private val admin = Sleeper(3)

    @Before
    fun freshStart() {
        app.reset()
        // The list is read again after an installation, so nothing is installed once the app is open.
        admin.reset()
        Frostnap.clearData()
        Frostnap.openConnected()
        Frostnap.search(app.label)
        Frostnap.waitForFree(app)
    }

    @Test
    fun suspending_closesTheAppAndGivesEverythingBack() {
        app.setBackground("allow")
        // Where this is also the default, as on Android 12, the system names it so.
        val before = app.background()
        app.wake()
        Frostnap.open()
        freeze()
        assertTrue("Not suspended", app.isSuspended())
        // An owner may not restrict an app, nor close it.
        if (asOwner == null) {
            assertEquals("ignore", app.background())
            SystemClock.sleep(3_000)
            assertFalse("The app runs while it is frozen", app.isRunning())
        }

        unfreeze()
        assertFalse("Still suspended", app.isSuspended())
        assertEquals(before, app.background())
        app.wake()
    }

    @Test
    fun disabling_isInTheDetailsAndGivesTheStateBack() {
        assumeTrue("An owner cannot disable", asOwner == null)
        val before = app.enabledState()
        Frostnap.tap("app_${app.name}")
        Frostnap.tap("disable")
        Frostnap.find("unfreeze")
        assertEquals(DISABLED_USER, app.enabledState())

        Frostnap.tap("back")
        Frostnap.waitForFrozen(app)
        unfreeze()
        assertEquals(before, app.enabledState())
        app.wake()
    }

    @Test
    fun undo_unfreezes() {
        freeze()
        Device.waitFor("the undo button") { Device.ui.findObject(By.pkg(Device.target).text("Undo")) }.click()
        Frostnap.waitForFree(app)
        assertFalse("Still suspended", app.isSuspended())
    }

    @Test
    fun frozenByAnotherTool_isShownAndLeftAlone() {
        app.suspendOutside()
        Device.waitUntil("the other state") { !Frostnap.hasTag("freeze_${app.name}") }
        Frostnap.find("state_${app.name}")
        assertFalse("It offers to unfreeze what it did not freeze", Frostnap.hasTag("unfreeze_${app.name}"))
        Frostnap.reopen()
        Frostnap.search(app.label)
        Frostnap.find("state_${app.name}")
        assertFalse("It offers to unfreeze after opening again", Frostnap.hasTag("unfreeze_${app.name}"))
        assertTrue("Frostnap unfroze it", app.isSuspended())
    }

    /** The record is compared with the system when the app opens, and what was restricted is given back. */
    @Test
    fun unfrozenByAnotherTool_isNoticed() {
        assumeTrue("Nobody else can undo what Frostnap did as the owner", asOwner != Owner.Kind.FROSTNAP)
        freeze()
        Frostnap.forceStop()
        if (asOwner == null) app.unsuspendOutside() else TestOwner.setSuspended(listOf(app), false)
        Frostnap.openConnected()
        Frostnap.search(app.label)
        Frostnap.waitForFree(app)
        Device.waitUntil("the background to be given back") { app.background() == "default" }
        freeze()
    }

    @Test
    fun frozenApp_isStillKnownAfterReopening() {
        freeze()
        Frostnap.reopen()
        Frostnap.search(app.label)
        Frostnap.waitForFrozen(app)
        unfreeze()
    }

    @Test
    fun protectedApp_hasNoButton() {
        Frostnap.tap("systemApps")
        for (name in listOf(Device.target, Shizuku.PACKAGE, "com.android.systemui", launcher())) {
            Frostnap.search(name)
            Frostnap.find("state_$name")
            assertFalse("$name can be frozen", Frostnap.hasTag("freeze_$name"))
        }
    }

    @Test
    fun packageWithoutCode_isNotInTheList() {
        val overlay = "com.android.internal.systemui.navbar.gestural"
        assertTrue("$overlay is not on this device", "package:" in Device.run("pm path $overlay"))
        Frostnap.tap("systemApps")
        Frostnap.search(overlay)
        Frostnap.find("noAppFound")
    }

    /** The list was made before the app became protected, so only the service can refuse. */
    @Test
    fun service_refusesAProtectedApp() {
        Frostnap.search(admin.label)
        Frostnap.waitForFree(admin)
        admin.becomeAdmin()
        try {
            Device.run("logcat -c")
            Frostnap.tap("freeze_${admin.name}")
            Device.waitUntil("the service to refuse") {
                Regex("freeze ${admin.name}( as the owner)?: PROTECTED") in Device.run("logcat -d -s FrostnapPrivileged FrostnapOwner")
            }
            assertFalse("A protected app was suspended", admin.isSuspended())
            assertEquals("default", admin.background())
        } finally {
            admin.resignAsAdmin()
        }
    }

    @Test
    fun exemptApp_isExplainedAndCanBeSuspendedAnyway() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        assumeTrue("An owner may not take the mark away", asOwner == null)
        app.setExempt(true)
        Frostnap.tap("freeze_${app.name}")
        Device.waitFor("the details button") { Device.ui.findObject(By.pkg(Device.target).text("Details")) }.click()
        Frostnap.find("exemption")
        assertFalse("An exempt app was suspended", app.isSuspended())
        assertEquals("default", app.background())

        Frostnap.tap("clearExemption")
        Frostnap.find("unfreeze")
        assertTrue("Not suspended", app.isSuspended())
        assertFalse("The mark is still there", app.isExempt())
    }

    private fun freeze() {
        Frostnap.tap("freeze_${app.name}")
        Frostnap.waitForFrozen(app)
    }

    private fun unfreeze() {
        Frostnap.tap("unfreeze_${app.name}")
        Frostnap.waitForFree(app)
    }

    private fun launcher(): String =
        Device.run("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME")
            .trim().lines().last().substringBefore('/')

    private companion object {
        /** `PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER`. */
        const val DISABLED_USER = 3
    }
}
