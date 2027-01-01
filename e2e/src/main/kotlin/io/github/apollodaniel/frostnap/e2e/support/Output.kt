package io.github.apollodaniel.frostnap.e2e.support

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Files the runner copies from the device when the tests end. */
object Output {
    val failures get() = folder("failures")
    val screens get() = folder("screens")

    /** What a test measured or read, also when it passes. */
    fun note(name: String, text: String) = File(folder("notes"), name).appendText(text.trimEnd() + "\n")

    private fun folder(name: String) = File(InstrumentationRegistry.getInstrumentation().context.getExternalFilesDir(null), name).apply {
        mkdirs()
    }
}
