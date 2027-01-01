package io.github.apollodaniel.frostnap.e2e.support

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.IOException

/** Files the runner copies from the device when the tests end. */
object Output {
    /** The name of the test that runs, as a file can have it. */
    var test = "none"

    val failures get() = folder("failures")
    val screens get() = folder("screens")

    /** What a test measured or read, also when it passes. */
    fun note(name: String, text: String) = File(folder("notes"), name).appendText(text.trimEnd() + "\n")

    /** The screen as it is now. The runner copies this folder from the device when something fails. */
    fun keepScreen() {
        try {
            Device.ui.takeScreenshot(File(failures, "$test.png"))
            Device.ui.dumpWindowHierarchy(File(failures, "$test.xml"))
        } catch (e: IOException) {
            Log.w(E2eTest.TAG, "No evidence for $test", e)
        }
    }

    private fun folder(name: String) = File(InstrumentationRegistry.getInstrumentation().context.getExternalFilesDir(null), name).apply {
        mkdirs()
    }
}
