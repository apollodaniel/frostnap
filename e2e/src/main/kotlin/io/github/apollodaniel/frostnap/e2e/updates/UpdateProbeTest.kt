package io.github.apollodaniel.frostnap.e2e.updates

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import io.github.apollodaniel.frostnap.e2e.support.AsShell
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Notices
import io.github.apollodaniel.frostnap.e2e.support.Output
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** What another app can see of an installation, and how to open the stores. */
class UpdateProbeTest : E2eTest() {
    private val context: Context = InstrumentationRegistry.getInstrumentation().context
    private val installer = context.packageManager.packageInstaller
    private val app = Sleeper(3)
    private val events = CopyOnWriteArrayList<String>()

    private val callback = object : PackageInstaller.SessionCallback() {
        override fun onCreated(id: Int) = add("created", id)

        override fun onBadgingChanged(id: Int) = add("badging", id)

        override fun onActiveChanged(id: Int, active: Boolean) = add("active=$active", id)

        override fun onProgressChanged(id: Int, progress: Float) = add("progress=$progress", id)

        override fun onFinished(id: Int, success: Boolean) = add("finished success=$success", id)

        private fun add(what: String, id: Int) {
            events += "$id $what"
        }
    }

    @Before
    fun watch() {
        app.reset()
        installer.registerSessionCallback(callback, Handler(Looper.getMainLooper()))
    }

    @After
    fun stop() {
        installer.unregisterSessionCallback(callback)
        app.reset()
    }

    /** An update, as a store does it: create, write, commit. */
    @Test
    fun session_ofAnotherInstaller() {
        val apk = "/data/local/tmp/update.apk"
        Device.run("cp ${Device.run("pm path ${app.name}").trim().removePrefix("package:")} $apk")
        val size = Device.run("stat -c %s $apk").trim()
        Notices(Intent.ACTION_PACKAGE_REPLACED, packages = true) { it.dataString.orEmpty() }.use { notices ->
            val answer = Device.run("pm install-create -i $PLAY -r -S $size").trim()
            val id = Regex("\\[(\\d+)]").find(answer)!!.groupValues[1].toInt()
            look("$answer\nCreated", id)
            look("Written: ${Device.run("pm install-write -S $size $id base.apk $apk").trim()}", id)
            look("Committed: ${Device.run("pm install-commit $id").trim()}", id)
            note("Notices: ${notices.take()}")
            note("Installer of it: ${Device.run("pm list packages -i ${app.name}").trim()}")
            assertTrue("The end did not arrive", events.any { it == "$id finished success=true" })
        }
        Device.run("rm $apk")
    }

    @Test
    fun session_givenUp() {
        val answer = Device.run("pm install-create -i $PLAY -r").trim()
        val id = Regex("\\[(\\d+)]").find(answer)!!.groupValues[1].toInt()
        look("Created", id)
        look("Abandoned: ${Device.run("pm install-abandon $id").trim()}", id)
        assertTrue("The end did not arrive", events.any { it == "$id finished success=false" })
        assertEquals(emptyList<Int>(), installer.allSessions.map { it.sessionId }.filter { it == id })
    }

    /** What the system lets an app open. Without the Play Store there is nothing to find. */
    @Test
    fun pages_ofTheStores() {
        note("Play Store: ${Device.run("pm list packages --show-versioncode $PLAY").trim().ifEmpty { "not installed" }}")
        for (intent in PAGES) note("$intent -> ${Device.run("cmd package resolve-activity --brief $intent").trim().replace("\n", " ")}")
        if (Device.run("cmd package resolve-activity --brief ${PAGES[0]}").trim().lines().last().startsWith("$PLAY/")) {
            for (intent in PAGES) {
                Device.run("am force-stop $PLAY")
                val answer = Device.run("am start -W $intent")
                SystemClock.sleep(5_000)
                note("Opened $intent: ${answer.trim().replace("\n", " | ")}\n${AsShell.inUse().lines().first()}")
            }
            Device.run("am force-stop $PLAY")
        }
    }

    /** The updates page of Droid-ify has an action, but its manifest does not declare it. */
    @Test
    fun action_thatTheManifestDoesNotDeclare() {
        val target = ComponentName(app.name, "io.github.apollodaniel.frostnap.sleeper.SleeperActivity")
        for (action in listOf("com.example.intent.action.UPDATES", Intent.ACTION_MAIN)) {
            app.forceStop()
            val problem = try {
                context.startActivity(Intent(action).setComponent(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                null
            } catch (e: RuntimeException) {
                e.toString()
            }
            SystemClock.sleep(3_000)
            note("From an app, $action: error $problem, running ${app.isRunning()}")
        }
    }

    private fun look(what: String, id: Int) {
        SystemClock.sleep(1_000)
        val session = installer.getSessionInfo(id)
        val seen = session?.run {
            "active=$isActive installer=$installerPackageName app=$appPackageName progress=$progress committed=$isCommitted sealed=$isSealed"
        }
        note("$what\n  seen by an app: $seen, in the list: ${installer.allSessions.any { it.sessionId == id }}\n  events: $events")
    }

    private fun note(text: String) = Output.note("updates.txt", "[${Build.VERSION.SDK_INT}] $text")

    private companion object {
        const val PLAY = "com.android.vending"
        val PAGES = listOf(
            "-a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p $PLAY",
            "-a com.google.android.finsky.VIEW_MY_DOWNLOADS",
            "-a com.google.android.finsky.VIEW_MY_DOWNLOADS -p $PLAY",
            "-a android.intent.action.VIEW -d market://myapps -p $PLAY",
            "-a android.intent.action.VIEW -d market://details?id=$PLAY -p $PLAY",
            "-a android.intent.action.VIEW -d https://play.google.com/apps -p $PLAY",
            "-a android.intent.action.VIEW -d https://play.google.com/store/account -p $PLAY"
        )
    }
}
