package io.github.apollodaniel.frostnap.privileged

import android.app.AppOpsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.RemoteException
import android.system.Os
import android.util.Log
import androidx.annotation.Keep
import io.github.apollodaniel.frostnap.core.doze.Distractions
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.freeze.PackageNames
import io.github.apollodaniel.frostnap.core.screen.SkipReason
import java.io.IOException
import kotlin.system.exitProcess

/**
 * Runs in a process of its own, started by Shizuku as the ADB or root user, or by [RootMain].
 * It is not an Android service. Shizuku creates it by name, with a [Context] that can do little by itself.
 *
 * Calls arrive on several threads. The ones that change something take turns.
 */
@Keep
class PrivilegedService(context: Context) : IPrivilegedService.Stub() {
    private val system by lazy { SystemCalls(context) }
    private val roles by lazy { RoleReader(system.context) }
    private val idle = DeviceIdle()
    private val switches by lazy { SwitchCommands(system) }
    private val dozeApps by lazy { DozeApps(system) }

    override fun destroy() {
        exitProcess(0)
    }

    override fun uid(): Int = Os.getuid()

    /** Has to be held. Android drops the notice that a process ended when nothing points to its binder anymore. */
    private var life: IBinder? = null

    override fun endWith(life: IBinder) {
        this.life = life
        try {
            life.linkToDeath({ exitProcess(0) }, 0)
        } catch (_: RemoteException) {
            exitProcess(0)
        }
    }

    override fun protectedApps(): Map<String, String> {
        val protectedApps = roles.protectedApps()
        return buildMap {
            system.installedApps().forEach { app -> protectedApps.reasonFor(roles.factsOf(app))?.let { put(app.packageName, it.name) } }
        }
    }

    override fun before(packageNames: Array<String>): IntArray {
        // An app that is not installed keeps the zeros, and freeze says so.
        val numbers = IntArray(packageNames.size * 2)
        packageNames.forEachIndexed { index, name ->
            attempt("read $name") {
                installed(name)?.let {
                    numbers[index * 2] = system.backgroundMode(it)
                    numbers[index * 2 + 1] = system.enabledState(name)
                }
                FreezeResult.DONE
            }
        }
        return numbers
    }

    @Synchronized
    override fun freeze(packageNames: Array<String>, disable: Boolean): IntArray = answers("freeze", packageNames) { apps ->
        val protectedApps = roles.protectedApps()
        val refused = apps.associateWith { app ->
            attempt("look at ${app.packageName}") {
                when {
                    protectedApps.reasonFor(roles.factsOf(app)) != null -> FreezeResult.PROTECTED
                    !disable && system.isExempt(app) -> FreezeResult.EXEMPT
                    else -> FreezeResult.DONE
                }
            }
        }.filterValues { it != FreezeResult.DONE }
        val allowed = apps - refused.keys
        refused + if (disable) allowed.associateWith(::disable) else suspend(allowed)
    }

    @Synchronized
    override fun unfreeze(packageNames: Array<String>, disabled: Boolean, before: IntArray): IntArray =
        answers("unfreeze", packageNames) { apps ->
            val place = packageNames.withIndex().associate { (index, name) -> name to index * 2 }
            if (disabled) {
                apps.associateWith { enable(it, before[place.getValue(it.packageName) + 1]) }
            } else {
                setSuspended(apps, false)
                apps.associateWith { app ->
                    attempt("unfreeze ${app.packageName}") {
                        val free = !isSuspended(app.packageName)
                        if (free) giveBackBackground(app, before[place.getValue(app.packageName)])
                        doneWhen(free)
                    }
                }
            }
        }

    @Synchronized
    override fun clearExemption(packageName: String): Int = answers("clear the exemption of", arrayOf(packageName)) { apps ->
        apps.associateWith { app ->
            if (roles.protectedApps().reasonFor(roles.factsOf(app)) != null) {
                FreezeResult.PROTECTED
            } else {
                system.clearExemption(app)
                doneWhen(!system.isExempt(app))
            }
        }
    }.single()

    override fun inUse(): Map<String, String> = answering {
        // An app that is open and also plays counts as one that plays, because that goes on with the screen off.
        system.openApps().associateWith { SkipReason.IN_USE.name } + system.playingApps().associateWith { SkipReason.PLAYING.name }
    }

    override fun dozeState(): String = answering { idle.state() }

    @Synchronized
    override fun enterDoze(): String = answering { idle.enter() }.also { Log.i(TAG, "enter Doze: $it") }

    @Synchronized
    override fun leaveDoze(): String = answering { idle.leave() }.also { Log.i(TAG, "leave Doze: $it") }

    override fun lastUses(packageNames: Array<String>): LongArray = answering {
        UsageCalls().lastUses(packageNames, System.currentTimeMillis())
    }

    @Synchronized
    override fun hide(packageNames: Array<String>): IntArray = answers("hide", packageNames) { apps ->
        val protectedApps = roles.protectedApps()
        apps.associateWith { app ->
            attempt("hide ${app.packageName}") {
                if (protectedApps.reasonFor(roles.factsOf(app)) != null) {
                    FreezeResult.PROTECTED
                } else {
                    system.forceStop(app.packageName)
                    setHidden(app, true)
                }
            }
        }
    }

    @Synchronized
    override fun unhide(packageNames: Array<String>): IntArray = answers("unhide", packageNames, system::hiddenAppInfo) { apps ->
        apps.associateWith { app -> attempt("unhide ${app.packageName}") { setHidden(app, false) } }
    }

    private fun setHidden(app: ApplicationInfo, hidden: Boolean): FreezeResult {
        system.setHidden(app.packageName, hidden)
        return doneWhen(system.isHidden(app.packageName) == hidden)
    }

    override fun switchState(id: String): Int = answering { switches.state(id) }

    /** Without a turn, because they return at the same time, and do not depend on each other. */
    override fun setSwitch(id: String, on: Boolean, limitMs: Int): Int = answering { switches.set(id, on, limitMs) }.also {
        Log.i(TAG, "turn $id ${if (on) "on" else "off"}: $it")
    }

    override fun dozeExemptions(): Map<String, String> = answering { dozeApps.exemptions().mapValues { it.value.name } }

    @Synchronized
    override fun setDozeExemption(packageName: String, exempt: Boolean): Map<String, String> =
        answering { dozeApps.setExempt(packageName, exempt).mapValues { it.value.name } }

    override fun distractions(packageNames: Array<String>): IntArray = answering { dozeApps.distractions(packageNames) }

    @Synchronized
    override fun hideNotifications(packageNames: Array<String>): IntArray = answering {
        val now = packageNames.zip(dozeApps.distractions(packageNames).toList()).toMap()
        dozeApps.setDistractions(now.filterValues { it != Distractions.UNKNOWN }.mapValues { it.value or Distractions.HIDE_NOTIFICATIONS })
        dozeApps.distractions(packageNames)
    }

    @Synchronized
    override fun showNotifications(packageNames: Array<String>, before: IntArray): IntArray = answering {
        val now = packageNames.zip(dozeApps.distractions(packageNames).toList()).toMap()
        // Something else may have shown them in the meantime, and may have set another restriction.
        dozeApps.setDistractions(packageNames.zip(before.toList()).toMap().filterKeys { Distractions.hides(now.getValue(it)) })
        dozeApps.distractions(packageNames)
    }

    /** Only some exceptions reach the app. With any other, it would get an empty answer, as if everything had gone well. */
    private fun <T> answering(call: () -> T): T = try {
        call()
    } catch (e: ReflectiveOperationException) {
        throw IllegalStateException("${e.cause ?: e}", e)
    } catch (e: IOException) {
        throw IllegalStateException("$e", e)
    }

    /**
     * Restricted first, so that nothing starts the apps again, and closed last, because that takes much longer than the rest.
     * The answer comes from what Android says about each app, not from the call.
     */
    private fun suspend(apps: List<ApplicationInfo>): Map<ApplicationInfo, FreezeResult> {
        val background = mutableMapOf<ApplicationInfo, Int>()
        val restricted = apps.filter { app ->
            val result = attempt("restrict ${app.packageName}") {
                background[app] = system.backgroundMode(app)
                system.setBackgroundMode(app, RESTRICTED)
                FreezeResult.DONE
            }
            result == FreezeResult.DONE
        }
        setSuspended(restricted, true)
        val results = apps.associateWith { app ->
            attempt("suspend ${app.packageName}") {
                val frozen = isSuspended(app.packageName)
                if (!frozen) background[app]?.let { giveBackBackground(app, it) }
                doneWhen(frozen)
            }
        }
        results.filterValues { it == FreezeResult.DONE }.keys.forEach { app ->
            attempt("close ${app.packageName}") {
                system.forceStop(app.packageName)
                FreezeResult.DONE
            }
        }
        return results
    }

    /** All in one call. If Android refuses the call because of one app, the others still get their turn. */
    private fun setSuspended(apps: List<ApplicationInfo>, suspended: Boolean) {
        if (apps.isEmpty()) return
        val result = attempt("change ${apps.size} apps at once") {
            system.setSuspended(apps.map { it.packageName }.toTypedArray(), suspended)
            FreezeResult.DONE
        }
        if (result != FreezeResult.DONE && apps.size > 1) apps.forEach { setSuspended(listOf(it), suspended) }
    }

    private fun disable(app: ApplicationInfo) = attempt("disable ${app.packageName}") {
        system.forceStop(app.packageName)
        system.setEnabledState(app.packageName, DISABLED)
        doneWhen(system.enabledState(app.packageName) == DISABLED)
    }

    private fun enable(app: ApplicationInfo, state: Int) = attempt("enable ${app.packageName}") {
        if (system.enabledState(app.packageName) == DISABLED) system.setEnabledState(app.packageName, state)
        doneWhen(system.enabledState(app.packageName) != DISABLED)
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

    /** The code of each answer, in the order of [packageNames]. [action] gets the apps that [find] knows. */
    private fun answers(
        what: String,
        packageNames: Array<String>,
        find: (String) -> ApplicationInfo? = system::appInfo,
        action: (List<ApplicationInfo>) -> Map<ApplicationInfo, FreezeResult>
    ): IntArray {
        val apps = packageNames.distinct().filter(PackageNames::isValid).mapNotNull(find)
        val results = mutableMapOf<String, FreezeResult>()
        attempt("$what ${apps.size} apps") {
            action(apps).forEach { (app, result) -> results[app.packageName] = result }
            FreezeResult.DONE
        }
        val names = apps.map { it.packageName }.toSet()
        return packageNames.map { name ->
            val result = results[name] ?: if (name in names) FreezeResult.REFUSED else FreezeResult.NOT_INSTALLED
            Log.i(TAG, "$what $name: $result")
            result.code
        }.toIntArray()
    }

    /** Android answers with an exception when it does not allow something. */
    private fun attempt(what: String, action: () -> FreezeResult): FreezeResult = try {
        action()
    } catch (e: ReflectiveOperationException) {
        Log.w(TAG, "Could not $what", e)
        FreezeResult.REFUSED
    } catch (e: RuntimeException) {
        Log.w(TAG, "Could not $what", e)
        FreezeResult.REFUSED
    }

    companion object {
        const val TAG = "FrostnapPrivileged"
        private const val RESTRICTED = AppOpsManager.MODE_IGNORED

        /** The only way to be disabled that the ADB user may choose. */
        private const val DISABLED = PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
    }
}
