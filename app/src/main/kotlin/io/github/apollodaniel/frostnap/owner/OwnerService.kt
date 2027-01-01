package io.github.apollodaniel.frostnap.owner

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Process
import android.util.Log
import io.github.apollodaniel.frostnap.core.doze.Distractions
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.screen.DozeState
import io.github.apollodaniel.frostnap.core.screen.SkipReason
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.privileged.RoleReader

/**
 * The same service, in the process of the app and with the access of the device owner. [admin] is null when another app is
 * the owner and gave Frostnap the scope to freeze.
 *
 * An owner may hide an app, but not disable it. It may also not close an app nor restrict it: Android itself holds back what
 * a suspended app does.
 */
class OwnerService(private val context: Context, private val admin: ComponentName?) : IPrivilegedService.Stub() {
    private val packages = context.packageManager
    private val policies = context.getSystemService(DevicePolicyManager::class.java)
    private val roles by lazy { RoleReader(context, asApp = true) }
    private val use by lazy { AppsInUse(context) }

    /** It belongs to the app, and lives as long as it does. */
    override fun destroy() = Unit

    override fun endWith(life: IBinder) = Unit

    override fun uid(): Int = Process.myUid()

    override fun protectedApps(): Map<String, String> {
        val protectedApps = roles.protectedApps()
        return buildMap {
            packages.getInstalledApplications(0).forEach { app ->
                protectedApps.reasonFor(roles.factsOf(app))?.let { put(app.packageName, it.name) }
            }
        }
    }

    /** Nothing of this changes, so there is nothing to give back. */
    override fun before(packageNames: Array<String>): IntArray = IntArray(packageNames.size * 2)

    /** With [disable], every app is refused. See [hide]. */
    @Synchronized
    override fun freeze(packageNames: Array<String>, disable: Boolean): IntArray =
        answers("freeze", packageNames, protect = true) { names ->
            if (disable) names.associateWith { FreezeResult.REFUSED } else setSuspended(names, true)
        }

    @Synchronized
    override fun unfreeze(packageNames: Array<String>, disabled: Boolean, before: IntArray): IntArray =
        answers("unfreeze", packageNames) { names ->
            if (disabled) names.associateWith { FreezeResult.REFUSED } else setSuspended(names, false)
        }

    @Synchronized
    override fun hide(packageNames: Array<String>): IntArray = answers("hide", packageNames, protect = true) { setHidden(it, true) }

    @Synchronized
    override fun unhide(packageNames: Array<String>): IntArray = answers("unhide", packageNames) { setHidden(it, false) }

    /** An owner may not change the mark. */
    override fun clearExemption(packageName: String): Int = FreezeResult.REFUSED.code

    /** As if Android had just begun to remember, so no app is suggested. An owner does not see the use of the apps by itself. */
    override fun lastUses(packageNames: Array<String>): LongArray = longArrayOf(System.currentTimeMillis()) + LongArray(packageNames.size)

    override fun inUse(): Map<String, String> = use.read().associateWith { SkipReason.IN_USE.name }

    /** As if the phone had none: an owner can turn nothing of this off. */
    override fun switchState(id: String): Int = -1

    override fun setSwitch(id: String, on: Boolean, limitMs: Int): Int = -1

    /** Only the shell user and root see this list. */
    override fun dozeExemptions(): Map<String, String> = emptyMap()

    override fun setDozeExemption(packageName: String, exempt: Boolean): Map<String, String> = emptyMap()

    /** Nothing that an owner can read or change. */
    override fun distractions(packageNames: Array<String>): IntArray = IntArray(packageNames.size) { Distractions.UNKNOWN }

    override fun hideNotifications(packageNames: Array<String>): IntArray = distractions(packageNames)

    /** No answer at all, so that what another access hid is not forgotten. */
    override fun showNotifications(packageNames: Array<String>, before: IntArray): IntArray =
        throw IllegalStateException("An owner cannot show notifications again")

    /** Only the shell user and root can force Doze. */
    override fun dozeState(): String = DozeState.UNAVAILABLE

    override fun enterDoze(): String = DozeState.UNAVAILABLE

    /** There is never one to end. */
    override fun leaveDoze(): String = DozeState.UNAVAILABLE

    /**
     * Gives back everything that this owner still holds, whatever froze it, and stops being the owner. False when something is
     * left, and then Frostnap stays: what an owner froze stays frozen without it, and nobody else can undo that.
     */
    @Synchronized
    fun leave(): Boolean {
        val names = packages.getInstalledApplications(PackageManager.MATCH_UNINSTALLED_PACKAGES).map { it.packageName }
        var free = true
        attempt("leave") {
            // The answer has what Android refused. An app can still be suspended after it, by another app, and that is not ours.
            val suspended = names.filter(::isSuspended)
            if (suspended.isNotEmpty()) free = policies.setPackagesSuspended(admin, suspended.toTypedArray(), false).isEmpty()
            free = setHidden(names.filter(::isHidden), false).values.all { it == FreezeResult.DONE } && free
            // There is no other way for an owner to leave without erasing the phone.
            @Suppress("DEPRECATION")
            if (free) policies.clearDeviceOwnerApp(context.packageName)
        }
        return !policies.isDeviceOwnerApp(context.packageName)
    }

    private fun setSuspended(names: List<String>, suspended: Boolean): Map<String, FreezeResult> {
        if (names.isEmpty()) return emptyMap()
        attempt("change ${names.size} apps") { policies.setPackagesSuspended(admin, names.toTypedArray(), suspended) }
        // What Android says about each app, and not what the call answered.
        return names.associateWith { doneWhen(isSuspended(it) == suspended) }
    }

    private fun setHidden(names: List<String>, hidden: Boolean): Map<String, FreezeResult> = names.associateWith { name ->
        attempt("change $name") { policies.setApplicationHidden(admin, name, hidden) }
        doneWhen(isHidden(name) == hidden)
    }

    private fun isSuspended(name: String): Boolean = try {
        packages.isPackageSuspended(name)
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun isHidden(name: String): Boolean = policies.isApplicationHidden(admin, name)

    /** Also when it is hidden. */
    private fun installed(name: String): ApplicationInfo? = try {
        packages.getApplicationInfo(name, PackageManager.MATCH_UNINSTALLED_PACKAGES).takeIf {
            it.flags and ApplicationInfo.FLAG_INSTALLED !=
                0
        }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private fun doneWhen(done: Boolean) = if (done) FreezeResult.DONE else FreezeResult.REFUSED

    private fun answers(
        what: String,
        packageNames: Array<String>,
        protect: Boolean = false,
        action: (List<String>) -> Map<String, FreezeResult>
    ): IntArray {
        val protectedApps = if (protect) roles.protectedApps() else null
        val refused = mutableMapOf<String, FreezeResult>()
        for (name in packageNames) {
            val app = installed(name)
            if (app == null) {
                refused[name] = FreezeResult.NOT_INSTALLED
            } else if (protectedApps?.reasonFor(roles.factsOf(app)) != null) {
                refused[name] = FreezeResult.PROTECTED
            }
        }
        val results = refused + action(packageNames.distinct() - refused.keys)
        return packageNames.map { name ->
            val result = results.getValue(name)
            Log.i(TAG, "$what $name as the owner: $result")
            result.code
        }.toIntArray()
    }

    /** Android answers with an exception when it does not allow something, as when the owner left in the meantime. */
    private fun attempt(what: String, action: () -> Unit) = try {
        action()
    } catch (e: RuntimeException) {
        Log.w(TAG, "Could not $what", e)
        Unit
    }

    private companion object {
        const val TAG = "FrostnapOwner"
    }
}
