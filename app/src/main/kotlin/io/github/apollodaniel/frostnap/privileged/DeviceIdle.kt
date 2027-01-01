package io.github.apollodaniel.frostnap.privileged

import android.util.Log
import io.github.apollodaniel.frostnap.core.screen.DozeState
import java.util.concurrent.TimeUnit

/** Doze, through the command that Android gives to the ADB user. There is no call for it. */
class DeviceIdle {
    fun state(): String = run("get", "deep")

    /**
     * Forces deep Doze and lets go of it right away. With the screen off and no charger, the phone stays in it, and from
     * then on Android ends it by itself when the screen turns on. Nothing stays forced, even if this process ends.
     */
    fun enter(): String {
        // In one process of its own, which finishes both even if this one is closed in between.
        val answer = reportOf("sh", "-c", "$DUMP force-idle deep; $DUMP unforce")
        return state().also { if (DozeState.of(it)?.isDeep != true) Log.w(TAG, "Android did not stay in Doze: $answer") }
    }

    /** With the screen on. On the lock screen, Android would wait for the person to unlock the phone, and letting go does not. */
    fun leave(): String {
        run("unforce")
        if (DozeState.of(state())?.isDeep == true) enter()
        return state()
    }

    private fun run(vararg arguments: String): String = report("deviceidle", *arguments)

    private companion object {
        const val TAG = "FrostnapPrivileged"
        const val DUMP = "dumpsys -t $LIMIT_SECONDS deviceidle"
    }
}

private const val LIMIT_SECONDS = 5L

/** What `dumpsys` says about a service of the system. It gives up by itself after a few seconds. */
internal fun report(vararg arguments: String): String = reportOf("dumpsys", "-t", "$LIMIT_SECONDS", *arguments)

/** The answer of a command, which is always a fixed one. */
internal fun reportOf(vararg command: String): String {
    val process = ProcessBuilder(*command).redirectErrorStream(true).start()
    val answer = process.inputStream.bufferedReader().readText().trim()
    if (!process.waitFor(LIMIT_SECONDS, TimeUnit.SECONDS)) process.destroyForcibly()
    return answer
}
