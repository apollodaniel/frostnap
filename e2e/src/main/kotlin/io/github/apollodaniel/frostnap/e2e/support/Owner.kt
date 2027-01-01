package io.github.apollodaniel.frostnap.e2e.support

import org.junit.rules.ExternalResource
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Frostnap as the device owner. Android refuses to clear the data of the owner, to stop it or to remove it, and no command can
 * end it, so every test that makes one uses [Cleanup].
 */
object Owner {
    /** Who owns the device in a test that runs as the owner. */
    enum class Kind {
        /** Frostnap itself. */
        FROSTNAP,

        /** Another app, which gives Frostnap the scope to freeze, as Dhizuku does. */
        ANOTHER
    }

    /** Not null while a test runs with this access. [Frostnap.openConnected] then uses it, and not Shizuku. */
    @Volatile
    var kind: Kind? = null
        private set

    private const val CODE = "io.github.apollodaniel.frostnap.owner"

    fun become() {
        // Android can refuse it in the first seconds after another owner left.
        Device.waitUntil("Frostnap to own the device") {
            "Success" in Device.run("dpm set-device-owner --user 0 ${Device.target}/$CODE.FrostnapAdmin")
        }
    }

    fun exists(): Boolean = TestOwner.owner() != null

    /** Both ways free what the owner froze, too. */
    private fun resign() {
        if (!exists()) return
        val answer = if (Device.target.endsWith(".preview")) askPreview() else leaveByHand()
        Device.waitUntil("the device to have no owner, after: $answer") { !exists() }
        // Android tells the app before it finishes, and accepts no other owner until then. Clearing the data now would delay it.
        Device.waitUntil("Android to finish with the old owner", 60_000) { "FrostnapAdmin" !in Device.run("dumpsys device_policy") }
    }

    /** Works on any screen, but only the preview has what answers this. */
    private fun askPreview() = Device.run("am broadcast --receiver-foreground -n ${Device.target}/$CODE.ResignReceiver")

    /** What a person does, for the APK of a release. */
    private fun leaveByHand(): String {
        Device.run("input keyevent KEYCODE_WAKEUP")
        Device.run("wm dismiss-keyguard")
        // From its first screen, wherever the test stopped.
        Device.run("am start -W --activity-clear-task -n ${Device.target}/io.github.apollodaniel.frostnap.MainActivity")
        Frostnap.open()
        openGuide()
        Frostnap.tap("stopOwner")
        Frostnap.tap("confirmStopOwner")
        return "leaving in the app"
    }

    /** Opens the guide from the home screen. */
    fun openGuide() {
        Frostnap.tap("openSettings")
        Frostnap.tap("openAccess")
        Frostnap.tap("access_owner")
        Frostnap.find("back")
    }

    /** Android refuses to clear the data of the owner. */
    fun beforeClearingData() {
        if (kind == Kind.FROSTNAP) resign()
    }

    /** From any screen of Frostnap to the home screen, with the access of [kind]. */
    fun openConnected(kind: Kind) {
        // It is one of the apps that are never frozen, so the tests of the list look for it.
        Shizuku.install()
        if (kind == Kind.ANOTHER) {
            Frostnap.reopen()
            Frostnap.chooseAccess("dhizuku")
            Frostnap.waitForStatus(Status.READY)
        } else if (exists()) {
            reopen()
            Frostnap.waitForStatus(Status.READY)
        } else {
            openAsOwner()
        }
    }

    /** Android refuses to force the app that owns the device to stop, and only ends it in the background. */
    fun reopen() {
        close()
        Frostnap.open()
    }

    fun close() {
        val before = Frostnap.pid()
        Device.ui.pressHome()
        Device.waitUntil("Frostnap to stop") {
            Device.run("am kill ${Device.target}")
            before == null || Frostnap.pid() != before
        }
    }

    /** From an app with no data to one that freezes as the owner, without Shizuku. */
    fun openAsOwner() {
        become()
        Frostnap.open()
        openGuide()
        Frostnap.tap("useOwner")
        Frostnap.tap("back")
        Frostnap.tap("back")
        Frostnap.waitForStatus(Status.READY)
    }

    /** The test runs while the device has an owner, and ends without one. */
    class During(private val wanted: Kind) : TestRule {
        override fun apply(base: Statement, description: Description): Statement = object : Statement() {
            override fun evaluate() {
                resign()
                Shizuku.stop()
                kind = wanted
                try {
                    if (wanted == Kind.ANOTHER) TestOwner.sharing((1..3).map(::Sleeper)) { base.evaluate() } else base.evaluate()
                } finally {
                    kind = null
                    resign()
                }
            }
        }
    }

    /** Puts the device right, also after a failure and after the time limit of the test. */
    class Cleanup : ExternalResource() {
        override fun before() = resign()

        override fun after() = resign()

        /** For a test that gets the owner from another one. */
        fun finish() = resign()
    }
}
