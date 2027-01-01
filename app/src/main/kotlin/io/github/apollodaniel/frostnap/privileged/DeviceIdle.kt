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
        try {
            val answer = run("force-idle", "deep")
            if (DozeState.of(state())?.isDeep != true) Log.w(TAG, "Android did not enter Doze: $answer")
        } finally {
            run("unforce")
        }
        return state()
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
    }
}

private const val LIMIT_SECONDS = 5L

/** What `dumpsys` says about a service of the system. It gives up by itself after a few seconds. */
internal fun report(vararg arguments: String): String {
    val process = ProcessBuilder("dumpsys", "-t", "$LIMIT_SECONDS", *arguments).redirectErrorStream(true).start()
    val answer = process.inputStream.bufferedReader().readText().trim()
    if (!process.waitFor(LIMIT_SECONDS, TimeUnit.SECONDS)) process.destroyForcibly()
    return answer
}
