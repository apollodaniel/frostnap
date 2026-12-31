package io.github.apollodaniel.frostnap.privileged

import android.app.AppOpsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.system.Os
import android.util.Log
import androidx.annotation.Keep
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.freeze.PackageNames
import kotlin.system.exitProcess

/**
 * Runs in a process of its own, started by Shizuku as the ADB or root user.
 * It is not an Android service. Shizuku creates it by name, with a [Context] that can do little by itself.
 *
 * Calls arrive on several threads. The ones that change something take turns.
 */
@Keep
class PrivilegedService(context: Context) : IPrivilegedService.Stub() {
    private val system by lazy { SystemCalls(context) }
    private val roles by lazy { RoleReader(system) }

    override fun destroy() {
        exitProcess(0)
    }

    override fun uid(): Int = Os.getuid()

    override fun protectedApps(): Map<String, String> {
        val protectedApps = roles.protectedApps()
        return buildMap {
            system.installedApps().forEach { app -> protectedApps.reasonFor(roles.factsOf(app))?.let { put(app.packageName, it.name) } }
        }
    }

    override fun before(packageName: String): IntArray? = installed(packageName)?.let {
        intArrayOf(system.backgroundMode(it), system.enabledState(packageName))
    }

    @Synchronized
    override fun freeze(packageName: String, disable: Boolean): Int = answer("freeze $packageName") {
        val app = installed(packageName)
        when {
            app == null -> FreezeResult.NOT_INSTALLED
            roles.protectedApps().reasonFor(roles.factsOf(app)) != null -> FreezeResult.PROTECTED
            disable -> disable(app)
            system.isExempt(app) -> FreezeResult.EXEMPT
            else -> suspend(app)
        }
    }

    @Synchronized
    override fun unfreeze(packageName: String, disabled: Boolean, background: Int, enabled: Int): Int = answer("unfreeze $packageName") {
        val app = installed(packageName)
        when {
            app == null -> FreezeResult.NOT_INSTALLED

            disabled -> {
                if (system.enabledState(packageName) == DISABLED) system.setEnabledState(packageName, enabled)
                doneWhen(system.enabledState(packageName) != DISABLED)
            }

            else -> {
                system.setSuspended(packageName, false)
                val free = !isSuspended(packageName)
                if (free) giveBackBackground(app, background)
                doneWhen(free)
            }
        }
    }

    @Synchronized
    override fun clearExemption(packageName: String): Int = answer("clear the exemption of $packageName") {
        val app = installed(packageName)
        when {
            app == null -> FreezeResult.NOT_INSTALLED

            roles.protectedApps().reasonFor(roles.factsOf(app)) != null -> FreezeResult.PROTECTED

            else -> {
                system.clearExemption(app)
                doneWhen(!system.isExempt(app))
            }
        }
    }

    /** Restricted and closed first, so that nothing starts the app again before it is suspended. */
    private fun suspend(app: ApplicationInfo): FreezeResult {
        val background = system.backgroundMode(app)
        var frozen = false
        try {
            system.setBackgroundMode(app, RESTRICTED)
            system.forceStop(app.packageName)
            system.setSuspended(app.packageName, true)
            frozen = isSuspended(app.packageName)
        } finally {
            if (!frozen) giveBackBackground(app, background)
        }
        return doneWhen(frozen)
    }

    private fun disable(app: ApplicationInfo): FreezeResult {
        system.forceStop(app.packageName)
        system.setEnabledState(app.packageName, DISABLED)
        return doneWhen(system.enabledState(app.packageName) == DISABLED)
    }

    /** Someone may have changed it in the meantime, and then that choice stays. */
    private fun giveBackBackground(app: ApplicationInfo, mode: Int) {
        if (system.backgroundMode(app) == RESTRICTED) system.setBackgroundMode(app, mode)
    }

    private fun installed(packageName: String): ApplicationInfo? =
        if (PackageNames.isValid(packageName)) system.appInfo(packageName) else null

    private fun isSuspended(packageName: String): Boolean =
        system.appInfo(packageName).let { it != null && it.flags and ApplicationInfo.FLAG_SUSPENDED != 0 }

    private fun doneWhen(done: Boolean) = if (done) FreezeResult.DONE else FreezeResult.REFUSED

    /** Android answers with an exception when it does not allow something. */
    private fun answer(what: String, action: () -> FreezeResult): Int {
        val result = try {
            action()
        } catch (e: ReflectiveOperationException) {
            Log.w(TAG, "Could not $what", e)
            FreezeResult.REFUSED
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not $what", e)
            FreezeResult.REFUSED
        }
        Log.i(TAG, "$what: $result")
        return result.code
    }

    companion object {
        const val TAG = "FrostnapPrivileged"
        private const val RESTRICTED = AppOpsManager.MODE_IGNORED

        /** The only way to be disabled that the ADB user may choose. */
        private const val DISABLED = PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
    }
}
