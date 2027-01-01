package io.github.apollodaniel.frostnap.e2e.support

import org.junit.rules.ExternalResource

/**
 * Frostnap as the device owner. Android refuses to clear the data of the owner, to stop it or to remove it, and no command can
 * end it, so every test that makes one uses [Cleanup].
 */
object Owner {
    private const val CODE = "io.github.apollodaniel.frostnap.owner"

    fun become() {
        val answer = Device.run("dpm set-device-owner --user 0 ${Device.target}/$CODE.FrostnapAdmin")
        check("Success" in answer) { "Frostnap does not own the device: $answer" }
    }

    fun exists(): Boolean = TestOwner.owner() != null

    /** Only the preview has what answers this. It frees what the owner froze, too. */
    private fun resign() {
        if (!exists()) return
        val answer = Device.run("am broadcast --receiver-foreground -n ${Device.target}/$CODE.ResignReceiver")
        Device.waitUntil("the device to have no owner, after: $answer") { !exists() }
    }

    /** Opens the guide from the home screen. */
    fun openGuide() {
        Frostnap.tap("openSettings")
        Frostnap.tap("openAccess")
        Frostnap.tap("access_owner")
        Frostnap.find("back")
    }

    /** Android refuses to force the app that owns the device to stop, and only ends it in the background. */
    fun reopen() {
        val before = Frostnap.pid()
        Device.ui.pressHome()
        Device.waitUntil("Frostnap to stop") {
            Device.run("am kill ${Device.target}")
            before == null || Frostnap.pid() != before
        }
        Frostnap.open()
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

    /** Puts the device right, also after a failure and after the time limit of the test. */
    class Cleanup : ExternalResource() {
        override fun before() = resign()

        override fun after() = resign()

        /** For a test that gets the owner from another one. */
        fun finish() = resign()
    }
}
