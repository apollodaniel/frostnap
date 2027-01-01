package io.github.apollodaniel.frostnap.e2e.support

import android.util.Log
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Rule
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.rules.TestWatcher
import org.junit.rules.Timeout
import org.junit.runner.Description

/** What every end-to-end test has: a time limit, a clean screen, and evidence when it fails. */
abstract class E2eTest {
    /** How long one test may take. */
    protected open val limitMinutes get() = 3L

    /** Runs the same test with root in the place of Shizuku. */
    protected open val asRoot get() = false

    /** Runs the same test with the access of a device owner in the place of Shizuku. */
    protected open val asOwner: Owner.Kind? get() = null

    /** The step that Frostnap asks for while there is no access. */
    protected val missing get() = if (asRoot) "Root was not found" else "Start Shizuku"

    /** What the home screen says then. */
    protected val withoutAccess get() = if (asRoot) Status.NOT_INSTALLED else Status.NOT_RUNNING

    /** As when Shizuku stops, or when the root manager takes the permission back. */
    protected fun loseAccess() = if (asRoot) Root.takeAway() else Shizuku.stop()

    /** As a person brings it back. After a refusal, Frostnap asks for root again when it starts. */
    protected fun bringAccessBack() {
        if (!asRoot) return Shizuku.start()
        Root.allow(answerLast = false)
        Frostnap.reopen()
        Frostnap.waitForStatus(Status.READY)
    }

    /**
     * Ends the app, for what has to start it again. Not with root: the `su` of the emulator refuses Frostnap at once, and what
     * started it would get that answer before [Root] can take the place of the root manager.
     */
    protected fun closeApp() {
        if (!asRoot) Frostnap.forceStop()
    }

    /** After a restart of the device, in the half of the test that begins with [AFTER]. Until then there is no access. */
    protected fun startAccess() = if (asRoot) Root.allow() else Shizuku.start()

    @get:Rule
    val rules: TestRule get() = RuleChain.outerRule(Evidence())
        .let { if (asRoot) it.around(Root.Allowed(except = AFTER)) else it }
        .let { chain -> asOwner?.let { chain.around(Owner.During(it)) } ?: chain }
        .around(Timeout(limitMinutes, TimeUnit.MINUTES))

    private class Evidence : TestWatcher() {
        override fun starting(description: Description) {
            Log.i(TAG, "== ${description.className}#${description.methodName}")
            Output.test = "${description.testClass.simpleName}.${description.methodName}".replace(Regex("[^\\w.-]+"), "_")
            Device.ui.wakeUp()
            Device.run("wm dismiss-keyguard")
            Device.ui.pressHome()
        }

        /** By now the test has cleaned up, so what a wait saw at its end is better, when there is one. */
        override fun failed(e: Throwable, description: Description) {
            Log.e(TAG, "FAILED ${description.className}#${description.methodName}", e)
            if (!File(Output.failures, "${Output.test}.png").exists()) Output.keepScreen()
        }
    }

    companion object {
        const val TAG = "FrostnapE2E"

        /** How the second half of a test begins, when the device restarts in the middle. */
        private const val AFTER = "after_"
    }
}
