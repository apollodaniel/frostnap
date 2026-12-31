package io.github.apollodaniel.frostnap.privileged

import android.system.Os
import androidx.annotation.Keep
import kotlin.system.exitProcess

/**
 * Runs in a process of its own, started by Shizuku as the ADB or root user.
 * It is not an Android service and has no app context. Shizuku creates it by name.
 */
@Keep
class PrivilegedService : IPrivilegedService.Stub() {
    override fun destroy() {
        exitProcess(0)
    }

    override fun uid(): Int = Os.getuid()
}
