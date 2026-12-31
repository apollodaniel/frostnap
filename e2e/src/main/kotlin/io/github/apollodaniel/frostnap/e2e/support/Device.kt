package io.github.apollodaniel.frostnap.e2e.support

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice

/** The device and its shell. Commands run as the ADB user, the same access Shizuku has. */
object Device {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    val ui: UiDevice = UiDevice.getInstance(instrumentation)

    /** The package under test. The runner says which: preview, release or debug. */
    val target: String = InstrumentationRegistry.getArguments().getString("target") ?: "io.github.apollodaniel.frostnap.preview"

    /** Runs one command, without a shell: no pipes, quotes or variables. */
    fun run(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
        .use { it.readBytes().decodeToString() }

    fun processes(): List<Process> = run("ps -A -o USER,PID,NAME").lines().drop(1).mapNotNull { line ->
        line.trim().split(Regex("\\s+")).takeIf { it.size == 3 }?.let { (user, pid, name) -> Process(user, pid, name) }
    }

    fun processNamed(name: String): Process? = processes().firstOrNull { it.name == name }

    /** Repeats [check] until it returns something. The message says what never happened. */
    fun <T : Any> waitFor(what: String, timeoutMs: Long = 20_000, check: () -> T?): T {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (true) {
            check()?.let { return it }
            if (SystemClock.uptimeMillis() > end) throw AssertionError("After ${timeoutMs / 1000} s, still waiting for: $what")
            SystemClock.sleep(200)
        }
    }

    fun waitUntil(what: String, timeoutMs: Long = 20_000, check: () -> Boolean) {
        waitFor(what, timeoutMs) { if (check()) true else null }
    }

    data class Process(val user: String, val pid: String, val name: String)
}
