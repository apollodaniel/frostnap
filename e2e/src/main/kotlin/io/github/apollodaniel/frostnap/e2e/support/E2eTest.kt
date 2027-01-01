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

    @get:Rule
    val rules: TestRule get() = RuleChain.outerRule(Evidence()).let { if (asRoot) it.around(Root.Allowed()) else it }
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
    }
}
