package io.github.apollodaniel.frostnap.e2e.support

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** One of the copies of the app that exists to be frozen. It is inside the APK of the tests. */
class Sleeper(number: Int) {
    private val file = "sleeper-n$number-debug.apk"
    val name = "io.github.apollodaniel.frostnap.sleeper.n$number"

    fun install() {
        if ("package:" in Device.run("pm path $name")) return
        val context = InstrumentationRegistry.getInstrumentation().context
        val shared = File(context.getExternalFilesDir(null), file)
        context.assets.open("sleepers/$file").use { from -> shared.outputStream().use(from::copyTo) }
        // The installer cannot read the folder of another app, so it gets a copy.
        val copy = "/data/local/tmp/$file"
        Device.run("cp ${shared.path} $copy")
        val result = Device.run("pm install $copy").trim()
        check(result.startsWith("Success")) { "$name was not installed: $result" }
        shared.delete()
    }

    fun uninstall() {
        Device.run("pm uninstall $name")
    }

    /** Opens it and waits until its service runs. */
    fun wake() {
        Device.run("am start -W -n $name/io.github.apollodaniel.frostnap.sleeper.SleeperActivity")
        Device.waitUntil("$name to run") { isRunning() }
    }

    fun isRunning(): Boolean = Device.processNamed(name) != null

    fun isSuspended(): Boolean = "suspended=true" in userState()

    /** The number of `PackageManager.COMPONENT_ENABLED_STATE_*`. */
    fun enabledState(): Int = Regex("enabled=(\\d)").find(userState())?.groupValues?.get(1)?.toInt() ?: error("No state for $name")

    /** Android 14 brought a mark that makes the system refuse to suspend an app. */
    fun isExempt(): Boolean = "allow" in Device.run("cmd appops get $name $EXEMPTION")

    fun setExempt(exempt: Boolean) {
        Device.run("cmd appops set $name $EXEMPTION ${if (exempt) "allow" else "default"}")
    }

    private fun userState(): String = Device.run("dumpsys package $name").lines().firstOrNull { it.trim().startsWith("User 0:") }.orEmpty()

    private companion object {
        const val EXEMPTION = "SYSTEM_EXEMPT_FROM_SUSPENSION"
    }
}
