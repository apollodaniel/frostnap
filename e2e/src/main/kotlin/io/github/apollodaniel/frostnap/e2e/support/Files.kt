package io.github.apollodaniel.frostnap.e2e.support

import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import java.io.File

/** What other apps leave for Frostnap to read, and the screens of Android that choose a file. */
object Files {
    private const val FOLDER = "/sdcard/Download"
    private val context = InstrumentationRegistry.getInstrumentation().context

    /** As Hail does with its list. */
    fun copy(text: String) = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        val clip = ClipData.newPlainText("", text)
        // Since Android 13 a window shows what was copied, over the buttons. Emulators let a test keep it away.
        clip.description.extras = PersistableBundle().apply { putBoolean("com.android.systemui.SUPPRESS_CLIPBOARD_OVERLAY", true) }
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }

    fun write(name: String, text: String) {
        val own = File(context.getExternalFilesDir(null), name).apply { writeText(text) }
        // The shell makes the copy, so that no permission is needed.
        Device.run("cp ${own.path} $FOLDER/$name")
        own.delete()
    }

    fun delete(name: String) {
        Device.run("rm -f $FOLDER/$name")
    }

    fun exists(name: String) = name in Device.run("ls $FOLDER").lines()

    /** Taps the file in the chooser of Android, which opens in the folder of the downloads. */
    fun choose(name: String) {
        Device.waitFor("$name in the chooser") { Device.ui.findObject(By.text(name).pkg(CHOOSER)) }.click()
        waitForFrostnap()
    }

    fun save() {
        Device.waitFor("the button to save") { Device.ui.findObject(By.res("android:id/button1").pkg(CHOOSER).enabled(true)) }.click()
        waitForFrostnap()
    }

    private fun waitForFrostnap() = Device.waitUntil("Frostnap again") { Device.ui.hasObject(By.pkg(Device.target).depth(0)) }

    private val CHOOSER = Regex("com\\.(google\\.)?android\\.documentsui").toPattern()
}
