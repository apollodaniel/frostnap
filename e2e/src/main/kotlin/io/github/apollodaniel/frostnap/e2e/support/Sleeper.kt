package io.github.apollodaniel.frostnap.e2e.support

import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** One of the copies of the app that exists to be frozen. They are inside the APK of the tests: 1 to 3, and [crowd]. */
class Sleeper private constructor(val name: String, val label: String, private val file: String) {
    constructor(number: Int) : this("$PACKAGE.n$number", "Sleeper $number", "sleeper-n$number-debug.apk")

    fun install() {
        if ("package:" in Device.run("pm path $name")) return
        install(file)
    }

    /** The same name and another signature. Only number 3 has it. */
    fun installFromSomeoneElse() {
        uninstall()
        install(file.replace("debug", "other"))
    }

    private fun install(file: String) {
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

    fun isHidden(): Boolean = "hidden=true" in userState()

    /** Opens it and waits until its service runs. */
    fun wake() {
        Device.run("am start -W -n $name/$PACKAGE.SleeperActivity")
        Device.waitUntil("$name to run") { isRunning() }
    }

    /** Goes on playing after another app is opened. */
    fun play() {
        Device.run("am start -W -S -n $name/$PACKAGE.SleeperActivity --ez play true")
        val user = Regex("(?:userId|appId)=(\\d+)").find(Device.run("dumpsys package $name"))!!.groupValues[1]
        Device.waitUntil("$name to play") {
            Device.run("dumpsys audio").lines().any { "AudioPlaybackConfiguration" in it && "u/pid:$user/" in it && "state:started" in it }
        }
    }

    /** Opens it, and it posts a notification. */
    fun post() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Device.run("pm grant $name android.permission.POST_NOTIFICATIONS")
        Device.run("am start -W -S -n $name/$PACKAGE.SleeperActivity --ez notify true")
    }

    /** If its notification can be seen. Null when there is none. */
    fun showsNotification(): Boolean? {
        val records = Device.run("dumpsys notification --noredact").split("NotificationRecord(").drop(1)
        return records.firstOrNull { "pkg=$name " in it }?.let { "mHidden==true" !in it }
    }

    /** What Android restricts because the app distracts: 2 is to hide its notifications. */
    fun distractions(): Int =
        Regex("distractionFlags=(\\d+)").find(userState())?.groupValues?.get(1)?.toInt() ?: error("No state for $name")

    fun forceStop() {
        Device.run("am force-stop $name")
    }

    /** The number of `AppOpsManager.MODE_*` as the system names it: allow, ignore, or default when nothing was set. */
    fun background(): String {
        val answer = Device.run("cmd appops get $name RUN_ANY_IN_BACKGROUND")
        return Regex("RUN_ANY_IN_BACKGROUND: (\\w+)").find(answer)?.groupValues?.get(1) ?: "default"
    }

    fun setBackground(mode: String) {
        Device.run("cmd appops set $name RUN_ANY_IN_BACKGROUND $mode")
    }

    /** As another tool would do it. */
    fun suspendOutside() {
        Device.run("pm suspend --user 0 $name")
        Device.waitUntil("$name to be suspended") { isSuspended() }
    }

    fun unsuspendOutside() {
        Device.run("pm unsuspend --user 0 $name")
        Device.waitUntil("$name to be free") { !isSuspended() }
    }

    /** Nothing frozen, restricted or marked, whatever an earlier test left. */
    fun reset() {
        if (isHidden()) Device.run("su 0 pm unhide $name")
        install()
        Device.run("pm unsuspend --user 0 $name")
        Device.run("pm default-state --user 0 $name")
        setBackground("default")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) setExempt(false)
        forceStop()
    }

    fun becomeAdmin() {
        val answer = Device.run("dpm set-active-admin --user 0 $name/$PACKAGE.AdminReceiver")
        check("Success" in answer) { "$name is not an administrator: $answer" }
    }

    fun resignAsAdmin() {
        Device.run("am start -W -S -n $name/$PACKAGE.SleeperActivity --ez resign true")
        Device.waitUntil("$name to stop being an administrator") { !isAdmin() }
    }

    /** Other parts of the report still name the app after it stops being one. */
    private fun isAdmin(): Boolean = Device.run("dumpsys device_policy").lines().any { it.trim() == "$name/$PACKAGE.AdminReceiver:" }

    fun isRunning(): Boolean = Device.processNamed(name) != null

    fun isSuspended(): Boolean = "suspended=true" in userState()

    /** The number of `PackageManager.COMPONENT_ENABLED_STATE_*`. */
    fun enabledState(): Int = Regex("enabled=(\\d)").find(userState())?.groupValues?.get(1)?.toInt() ?: error("No state for $name")

    /** Android 14 brought a mark that makes the system refuse to suspend an app. */
    fun isExempt(): Boolean = "allow" in Device.run("cmd appops get $name $EXEMPTION")

    /** Right after an installation the system can still drop the change, so it is made until it stays. */
    fun setExempt(exempt: Boolean) = Device.waitUntil("the exemption of $name to be $exempt") {
        Device.run("cmd appops set $name $EXEMPTION ${if (exempt) "allow" else "default"}")
        isExempt() == exempt
    }

    private fun userState(): String = Device.run("dumpsys package $name").lines().firstOrNull { it.trim().startsWith("User 0:") }.orEmpty()

    companion object {
        /** It has the name and the screen of Droid-ify, and nothing else of it. */
        val store get() = Sleeper("com.looker.droidify", "Store", "sleeper-droidify-debug.apk")

        /** Many apps at once, up to 200, with numbers from 100 on. */
        fun crowd(size: Int): List<Sleeper> = (0 until size).map { Sleeper(100 + it) }

        fun installAll(sleepers: List<Sleeper>) = inParallel(sleepers) { it.install() }

        fun removeCrowd() {
            val installed = Device.run("pm list packages $PACKAGE").lines().map { it.removePrefix("package:") }.toSet()
            inParallel(crowd(200).filter { it.name in installed }) { it.uninstall() }
        }

        /** Several at the same time take a third of the time. */
        private fun inParallel(sleepers: List<Sleeper>, action: (Sleeper) -> Unit) {
            val workers = Executors.newFixedThreadPool(4)
            try {
                workers.invokeAll(sleepers.map { Callable { action(it) } }).forEach { it.get() }
            } finally {
                workers.shutdown()
            }
        }

        private const val PACKAGE = "io.github.apollodaniel.frostnap.sleeper"
        private const val EXEMPTION = "SYSTEM_EXEMPT_FROM_SUSPENSION"
    }
}
