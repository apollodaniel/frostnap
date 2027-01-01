package io.github.apollodaniel.frostnap.e2e.support

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** The device and its shell. Commands run as the ADB user, the same access Shizuku has. */
object Device {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    val ui: UiDevice = UiDevice.getInstance(instrumentation)

    /** The package under test. The runner says which: preview, release or debug. */
    val target: String = InstrumentationRegistry.getArguments().getString("target") ?: "io.github.apollodaniel.frostnap.preview"

    /** Runs one command, without a shell: no pipes, quotes or variables. One that never ends fails by name. */
    fun run(command: String, limitSeconds: Long = 60): String {
        val output = ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
        val text = CompletableFuture.supplyAsync { output.use { it.readBytes().decodeToString() } }
        return try {
            text.get(limitSeconds, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            throw AssertionError("The command did not end in $limitSeconds s: $command", e)
        }
    }

    fun processes(): List<Process> = run("ps -A -o USER,PID,NAME").lines().drop(1).mapNotNull { line ->
        line.trim().split(Regex("\\s+")).takeIf { it.size == 3 }?.let { (user, pid, name) -> Process(user, pid, name) }
    }

    fun processNamed(name: String): Process? = processes().firstOrNull { it.name == name }

    /** Repeats [check] until it returns something, also when the screen changes under it. The message says what never happened. */
    fun <T : Any> waitFor(what: String, timeoutMs: Long = 20_000, check: () -> T?): T {
        val end = SystemClock.uptimeMillis() + timeoutMs
        var look = SystemClock.uptimeMillis() + FIRST_LOOK_MS
        while (true) {
            try {
                check()?.let { return it }
                if (SystemClock.uptimeMillis() > look) {
                    waitForSystemUi()
                    look = SystemClock.uptimeMillis() + FIRST_LOOK_MS
                }
            } catch (_: StaleObjectException) {
                // An element was replaced between finding it and reading it, as in a rotation. The next try finds the new one.
            }
            if (SystemClock.uptimeMillis() > end) {
                Output.keepScreen()
                throw AssertionError("After ${timeoutMs / 1000} s, still waiting for: $what")
            }
            SystemClock.sleep(200)
        }
    }

    /**
     * Right after a restart, a slow emulator can say that its own interface does not answer, over everything else. It goes on
     * when it gets more time. The same message about any other app stays, and the test fails.
     */
    private fun waitForSystemUi() {
        if (ui.findObject(By.res("android:id/alertTitle"))?.text?.startsWith("System UI") != true) return
        ui.findObject(By.res("android:id/aerr_wait"))?.click()
    }

    fun waitUntil(what: String, timeoutMs: Long = 20_000, check: () -> Boolean) {
        waitFor(what, timeoutMs) { if (check()) true else null }
    }

    /** Presses an element of another app through accessibility. Returns false when it is not there. */
    fun press(owner: String, id: String): Boolean = instrumentation.uiAutomation.windows.mapNotNull { it.root }
        .filter { it.packageName == owner }
        .flatMap { it.findAccessibilityNodeInfosByViewId(id) }
        .firstOrNull()?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false

    /** What the short message at the bottom of the screen says, after [action]. Android can add the name of the app to it. */
    fun messageAfter(action: () -> Unit): String = instrumentation.uiAutomation.executeAndWaitForEvent(
        action,
        { it.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED && it.className == "android.widget.Toast" },
        20_000
    ).text.first().toString()

    private const val FIRST_LOOK_MS = 3_000L

    data class Process(val user: String, val pid: String, val name: String)
}
