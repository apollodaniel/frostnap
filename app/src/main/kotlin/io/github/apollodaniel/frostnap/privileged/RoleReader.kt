package io.github.apollodaniel.frostnap.privileged

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.net.toUri
import io.github.apollodaniel.frostnap.BuildConfig
import io.github.apollodaniel.frostnap.core.freeze.PackageFacts
import io.github.apollodaniel.frostnap.core.freeze.ProtectedApps
import io.github.apollodaniel.frostnap.core.freeze.SystemRoles
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Finds out which apps the phone cannot do without at this moment. When the answer is not clear, it protects more. */
class RoleReader(private val system: SystemCalls) {
    private val packages get() = system.packages
    private val modules: Set<String> by lazy { packages.getInstalledModules(0).mapNotNull { it.packageName }.toSet() }

    fun protectedApps(): ProtectedApps = ProtectedApps(
        SystemRoles(
            frostnap = BuildConfig.APPLICATION_ID,
            shizuku = shizuku(),
            launchers = launchers(),
            keyboards = componentsOf("ime", "list", "-s") ?: servicesFor("android.view.InputMethod"),
            phones = phones(),
            accessibility = componentsOf("settings", "get", "secure", Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                ?: servicesFor("android.accessibilityservice.AccessibilityService"),
            deviceAdmins = system.context.getSystemService(DevicePolicyManager::class.java).activeAdmins.orEmpty().packageNames(),
            essential = essential()
        )
    )

    fun factsOf(app: ApplicationInfo) = PackageFacts(
        name = app.packageName,
        appId = app.uid % USER_RANGE,
        persistent = app.flags and ApplicationInfo.FLAG_PERSISTENT != 0,
        module = app.packageName in modules || app.sourceDir.orEmpty().startsWith("/apex/")
    )

    /** The other versions of Shizuku have the same permission, whatever their name. */
    private fun shizuku(): Set<String> = setOfNotNull(
        SHIZUKU,
        try {
            packages.getPermissionInfo(SHIZUKU_PERMISSION, 0).packageName
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    )

    /** With no default launcher, Android asks each time, and any of them may be the one in use. */
    private fun launchers(): Set<String> {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val every = packages.queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.packageName }.toSet()
        return setOfNotNull(handlerOf(home)).filter { it in every }.toSet().ifEmpty { every }
    }

    private fun phones(): Set<String> {
        val dial = Intent(Intent.ACTION_DIAL, "tel:".toUri())
        val chosen = system.context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        return if (chosen != null) setOf(chosen) else packages.queryIntentActivities(dial, 0).map { it.activityInfo.packageName }.toSet()
    }

    /** Under the names they have on this phone. The ones that are the same everywhere are in [ProtectedApps]. */
    private fun essential(): Set<String> {
        val apk = "content://frostnap/app.apk".toUri()
        return listOf(
            Intent(Settings.ACTION_SETTINGS),
            Intent(Intent.ACTION_VIEW).setDataAndType(apk, "application/vnd.android.package-archive"),
            Intent(Intent.ACTION_DELETE, "package:${BuildConfig.APPLICATION_ID}".toUri()),
            Intent("android.intent.action.MANAGE_PERMISSIONS")
        ).mapNotNull(::handlerOf).toSet()
    }

    private fun handlerOf(intent: Intent): String? =
        packages.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName

    private fun servicesFor(action: String): Set<String> =
        packages.queryIntentServices(Intent(action), 0).map { it.serviceInfo.packageName }.toSet()

    /**
     * The apps in the answer of a command that lists components. The commands are fixed, and nothing from outside goes into them.
     * They answer the same on every version, and the calls behind them do not. Null when there is no answer.
     */
    private fun componentsOf(vararg command: String): Set<String>? = try {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        val text = process.inputStream.bufferedReader().use { it.readText() }
        val ended = process.waitFor(COMMAND_LIMIT_S, TimeUnit.SECONDS)
        if (ended && process.exitValue() == 0) {
            text.split(':', '\n').mapNotNull { ComponentName.unflattenFromString(it.trim()) }.packageNames()
        } else {
            null
        }
    } catch (e: IOException) {
        Log.w(PrivilegedService.TAG, "No answer from ${command.first()}", e)
        null
    }

    private fun List<ComponentName>.packageNames(): Set<String> = map { it.packageName }.toSet()

    private companion object {
        const val SHIZUKU = "moe.shizuku.privileged.api"
        const val SHIZUKU_PERMISSION = "moe.shizuku.manager.permission.API_V23"
        const val USER_RANGE = 100_000
        const val COMMAND_LIMIT_S = 5L
    }
}
