package io.github.apollodaniel.frostnap.e2e.support

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Files the runner copies from the device when the tests end. */
object Output {
    val failures get() = folder("failures")
    val screens get() = folder("screens")

    private fun folder(name: String) = File(InstrumentationRegistry.getInstrumentation().context.getExternalFilesDir(null), name).apply {
        mkdirs()
    }
}
