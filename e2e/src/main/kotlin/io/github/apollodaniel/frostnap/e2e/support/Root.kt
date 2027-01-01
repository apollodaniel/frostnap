package io.github.apollodaniel.frostnap.e2e.support

import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import java.io.InputStream
import kotlin.concurrent.thread
import org.junit.Assume.assumeTrue
import org.junit.rules.ExternalResource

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
    private var asked: InputStream? = null

    /** While it is true, [Frostnap.openConnected] uses root, and not Shizuku. */
    @Volatile
    var allowing = false
        private set

    val service: Device.Process? get() = Device.processNamed("${Device.target}:privileged")

    /** The images with the Play Store have no `su`. */
    fun isAvailable(): Boolean = "uid=0" in runCatching { Device.run("su 0 id") }.getOrDefault("")

    /** The last text that Frostnap wanted to run as root. */
    fun command(): String? = Device.run("logcat -d -v raw -s $LOG").lines().lastOrNull { it.startsWith(ASKING) }?.removePrefix(ASKING)

    fun allow() {
        allowing = true
        // After a restart of the device, Frostnap asked before the tests began.
        if (service == null && Device.processNamed(Device.target) != null) command()?.let(::runAsRoot)
        val stream = ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("logcat -T 1 -v raw -s $LOG"))
        asked = stream
        thread(name = "root manager", isDaemon = true) {
            var first = true
            runCatching {
                stream.bufferedReader().forEachLine { line ->
                    // The log starts with the last line of before.
                    if (!line.startsWith("-") && !first && allowing && line.startsWith(ASKING)) runAsRoot(line.removePrefix(ASKING))
                    if (!line.startsWith("-")) first = false
                }
            }.onFailure { if (allowing) Log.w(E2eTest.TAG, "The log ended", it) }
        }
    }

    fun refuse() {
        allowing = false
        asked?.close()
        asked = null
        Device.run("pkill -f logcat.-T.1.-v.raw")
        synchronized(open) {
            open.forEach { it.close() }
            open.clear()
        }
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

    /** For a test that needs root from the start to the end. */
    class Allowed : ExternalResource() {
        override fun before() {
            assumeTrue("This device has no su", isAvailable())
            allow()
        }

        override fun after() = refuse()
    }
}
