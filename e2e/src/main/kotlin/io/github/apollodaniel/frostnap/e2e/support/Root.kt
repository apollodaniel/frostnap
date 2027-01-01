package io.github.apollodaniel.frostnap.e2e.support

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.concurrent.thread
import org.junit.Assume.assumeTrue
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Takes the place of a root manager that allows Frostnap.
 *
 * The emulators have a `su` that only the shell user may run, so Frostnap is always refused. What it wanted to run is in
 * its log, and this runs the same text through that `su`, each time that Frostnap asks.
 */
object Root {
    private const val LOG = "FrostnapAccess"
    private const val ASKING = "Asking root to run: "
    private val automation get() = InstrumentationRegistry.getInstrumentation().uiAutomation

    /** A shell may end when what it writes has nobody to read it. */
    private val open = mutableListOf<ParcelFileDescriptor>()
    private var watcher: Thread? = null

    /** While it is true, [Frostnap.openConnected] uses root, and not Shizuku. */
    @Volatile
    var allowing = false
        private set

    val service: Device.Process? get() = Device.processNamed("${Device.target}:privileged")

    /** The images with the Play Store have no `su`. */
    fun isAvailable(): Boolean = "uid=0" in runCatching { Device.run("su 0 id") }.getOrDefault("")

    /** The last line where Frostnap says what it wants to run as root, with the time, which makes each one different. */
    private fun lastAsk(): String? = Device.run("logcat -d -v epoch -s $LOG").lines().lastOrNull { ASKING in it }

    /** With [answerLast] false, it waits for the next time that Frostnap asks. */
    fun allow(answerLast: Boolean = true) {
        if (allowing) return
        allowing = true
        // After a restart of the device, Frostnap asked before the tests began.
        if (answerLast && service == null &&
            Device.processNamed(Device.target) != null
        ) {
            lastAsk()?.let { runAsRoot(it.substringAfter(ASKING)) }
        }
        // Read again and again, because Android may hold back what a command writes until there is more of it.
        var seen = lastAsk()
        watcher = thread(name = "root manager", isDaemon = true) {
            while (allowing) {
                val ask = lastAsk()
                if (ask != null && ask != seen && allowing) runAsRoot(ask.substringAfter(ASKING))
                seen = ask ?: seen
                SystemClock.sleep(500)
            }
        }
    }

    fun refuse() {
        allowing = false
        watcher?.join()
        watcher = null
        synchronized(open) {
            open.forEach { it.close() }
            open.clear()
        }
    }

    /** Frostnap asks again when the service ends, and is refused. */
    fun takeAway() {
        refuse()
        service?.let { Device.run("su 0 kill -9 ${it.pid}") }
        Device.waitUntil("the service to end") { service == null }
    }

    fun killService() {
        val before = checkNotNull(service) { "There is no service to end" }
        Device.run("su 0 kill -9 ${before.pid}")
        Device.waitUntil("the service to end") { service?.pid != before.pid }
    }

    private fun runAsRoot(command: String) {
        Log.i(E2eTest.TAG, "Root runs: $command")
        val (output, input) = automation.executeShellCommandRw("su 0 sh")
        synchronized(open) { open += output }
        ParcelFileDescriptor.AutoCloseOutputStream(input).bufferedWriter().use { it.write("$command\n") }
    }

    /** For a test that needs root from the start to the end. The ones that begin with [except] allow it themselves. */
    class Allowed(private val except: String) : TestRule {
        override fun apply(base: Statement, description: Description): Statement = object : Statement() {
            override fun evaluate() {
                assumeTrue("This device has no su", isAvailable())
                if (!description.methodName.startsWith(except)) allow()
                try {
                    base.evaluate()
                } finally {
                    refuse()
                }
            }
        }
    }
}
