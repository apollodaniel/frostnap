package io.github.apollodaniel.frostnap.e2e.support

import android.graphics.Rect
import android.os.SystemClock
import androidx.test.uiautomator.By

/** Installs, starts and stops the real Shizuku, and answers its window. */
object Shizuku {
    const val PACKAGE = "moe.shizuku.privileged.api"
    private const val APK = "/data/local/tmp/shizuku.apk"
    private const val SERVER = "shizuku_server"
    private const val TAP_AGAIN_MS = 3_000L

    fun isInstalled(): Boolean = "package:" in Device.run("pm path $PACKAGE")

    fun isRunning(): Boolean = Device.processNamed(SERVER) != null

    fun install() {
        if (isInstalled()) return
        val result = Device.run("pm install -r $APK").trim()
        check(result.startsWith("Success")) { "Shizuku was not installed: $result" }
    }

    fun uninstall() {
        stop()
        if (isInstalled()) Device.run("pm uninstall $PACKAGE")
        Device.waitUntil("Shizuku to be removed") { !isInstalled() }
    }

    /** Starts the server as a computer would, through ADB. */
    fun start() {
        install()
        if (isRunning()) return
        Device.run(starter())
        Device.waitUntil("the Shizuku server to start") { isRunning() }
        // It now starts every app that uses it. Android never finishes opening an app that is stopped in that instant.
        SystemClock.sleep(3_000)
    }

    fun stop() {
        Device.processNamed(SERVER)?.let { Device.run("kill -9 ${it.pid}") }
        Device.waitUntil("the Shizuku server to stop") { !isRunning() }
    }

    fun restart() {
        stop()
        start()
    }

    /** Taps "Allow all the time" in the window of Shizuku. */
    fun allow() = answer("android:id/button1")

    /** Taps "Deny" in the window of Shizuku. */
    fun deny() = answer("android:id/button3")

    /** Takes the permission away. The server only reads it again when it starts. */
    fun revoke() {
        stop()
        Device.run("pm revoke ${Device.target} moe.shizuku.manager.permission.API_V23")
        start()
    }

    /** While the window opens, Android can give a place where the button will not be. So the tap waits until it holds still, and is repeated if it missed. */
    private fun answer(button: String) {
        val selector = By.pkg(PACKAGE).res(button)
        Device.waitFor("the permission window of Shizuku") { Device.ui.findObject(selector) }
        var lastPlace: Rect? = null
        var lastTap = 0L
        Device.waitUntil("the permission window to close") {
            val found = Device.ui.findObject(selector) ?: return@waitUntil true
            val place = found.visibleBounds
            if (place == lastPlace && SystemClock.uptimeMillis() - lastTap > TAP_AGAIN_MS) {
                found.click()
                lastTap = SystemClock.uptimeMillis()
            }
            lastPlace = place
            false
        }
    }

    /** The starter is a native library. Shizuku 13.5 leaves it inside its APK, and it only runs from a copy with this name. */
    private fun starter(): String {
        val base = Device.run("pm path $PACKAGE").lines().first { it.startsWith("package:") }.removePrefix("package:").trim()
        val folder = base.substringBeforeLast('/')
        val abi = Device.run("getprop ro.product.cpu.abi").trim()
        val instructionSet = mapOf("x86_64" to "x86_64", "x86" to "x86", "arm64-v8a" to "arm64", "armeabi-v7a" to "arm").getValue(abi)
        val installed = "$folder/lib/$instructionSet/libshizuku.so"
        if (Device.run("ls $installed").trim() == installed) return installed
        val copy = "/data/local/tmp/shizuku_starter"
        Device.run("unzip -o -d /data/local/tmp $base lib/$abi/libshizuku.so")
        Device.run("cp /data/local/tmp/lib/$abi/libshizuku.so $copy")
        Device.run("chmod 700 $copy")
        return copy
    }
}
