package io.github.apollodaniel.frostnap.e2e.support

import android.util.Log
import java.io.File
import java.io.IOException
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

    @get:Rule
    val rules: TestRule get() = RuleChain.outerRule(Evidence()).around(Timeout(limitMinutes, TimeUnit.MINUTES))

    private class Evidence : TestWatcher() {
        override fun starting(description: Description) {
            Log.i(TAG, "== ${description.className}#${description.methodName}")
            Device.ui.wakeUp()
            Device.run("wm dismiss-keyguard")
            Device.ui.pressHome()
        }

        /** The runner copies this folder from the device when something fails. */
        override fun failed(e: Throwable, description: Description) {
            Log.e(TAG, "FAILED ${description.className}#${description.methodName}", e)
            val name = "${description.testClass.simpleName}.${description.methodName}".replace(Regex("[^\\w.-]+"), "_")
            try {
                Device.ui.takeScreenshot(File(Output.failures, "$name.png"))
                Device.ui.dumpWindowHierarchy(File(Output.failures, "$name.xml"))
            } catch (problem: IOException) {
                Log.w(TAG, "No evidence for $name", problem)
            }
        }
    }

    companion object {
        const val TAG = "FrostnapE2E"
    }
}
