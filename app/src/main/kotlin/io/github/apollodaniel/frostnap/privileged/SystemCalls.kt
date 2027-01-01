package io.github.apollodaniel.frostnap.privileged

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.TaskInfo
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import io.github.apollodaniel.frostnap.core.screen.AudioReport

/**
 * The calls to Android that only the ADB or root user can make. Many are not public, so they are found by name.
 * This process is not started by Android as an app, so it has no limit on them.
 *
 * Which call to use on each version comes from Hail. See docs/origin.md.
 */
@SuppressLint("PrivateApi", "DiscouragedPrivateApi", "SoonBlockedPrivateApi", "BlockedPrivateApi")
class SystemCalls(context: Context) {
    /** Android checks that the name belongs to the user of this process. For root it accepts any. */
    val context: Context = context.createPackageContext(SHELL, 0)
    val packages: PackageManager = this.context.packageManager
    private val appOps = this.context.getSystemService(AppOpsManager::class.java)
    private val activities = this.context.getSystemService(ActivityManager::class.java)

    /**
     * Called directly, because [PackageManager] sends the name of the first context of the process, and that is not the shell.
     */
    private val packageService: Any by lazy {
        service("package", "android.content.pm.IPackageManager")
    }

    fun installedApps(): List<ApplicationInfo> = packages.getInstalledApplications(0)

    fun appInfo(packageName: String): ApplicationInfo? = try {
        packages.getApplicationInfo(packageName, 0)
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    /** The parameters changed in Android 15, but not what each type of them means. Frostnap only works for the first user, which is 0. */
    fun setSuspended(packageNames: Array<String>, suspended: Boolean) {
        val method = packageService.javaClass.methods.first { it.name == "setPackagesSuspendedAsUser" }
        val arguments = method.parameterTypes.map { type ->
            when (type) {
                Array<String>::class.java -> packageNames

                Boolean::class.javaPrimitiveType -> suspended

                // The flags and the users.
                Int::class.javaPrimitiveType -> 0

                String::class.java -> SHELL

                // What to show when someone opens the app. Android has a text of its own.
                else -> null
            }
        }
        method.invoke(packageService, *arguments.toTypedArray())
    }

    fun enabledState(packageName: String): Int = packages.getApplicationEnabledSetting(packageName)

    fun setEnabledState(packageName: String, state: Int) {
        val int = Int::class.javaPrimitiveType
        packageService.javaClass
            .getMethod("setApplicationEnabledSetting", String::class.java, int, int, int, String::class.java)
            .invoke(packageService, packageName, state, 0, 0, SHELL)
    }

    /** A hidden app is as good as gone for every other call. Null when it is not installed at all. */
    fun hiddenAppInfo(packageName: String): ApplicationInfo? = try {
        packages.getApplicationInfo(packageName, PackageManager.MATCH_UNINSTALLED_PACKAGES)
            .takeIf { it.flags and ApplicationInfo.FLAG_INSTALLED != 0 }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    fun isHidden(packageName: String): Boolean = packageService.javaClass
        .getMethod("getApplicationHiddenSettingAsUser", String::class.java, Int::class.javaPrimitiveType)
        .invoke(packageService, packageName, 0) as Boolean

    fun setHidden(packageName: String, hidden: Boolean) {
        packageService.javaClass
            .getMethod(
                "setApplicationHiddenSettingAsUser",
                String::class.java,
                Boolean::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            )
            .invoke(packageService, packageName, hidden, 0)
    }

    fun forceStop(packageName: String) {
        ActivityManager::class.java.getMethod("forceStopPackage", String::class.java).invoke(activities, packageName)
    }

    fun backgroundMode(app: ApplicationInfo): Int = modeOf(BACKGROUND, app)

    fun setBackgroundMode(app: ApplicationInfo, mode: Int) = setMode(BACKGROUND, app, mode)

    /** Android 14 brought this mark. */
    fun isExempt(app: ApplicationInfo): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        modeOf(EXEMPTION, app) == AppOpsManager.MODE_ALLOWED

    fun clearExemption(app: ApplicationInfo) = setMode(EXEMPTION, app, AppOpsManager.MODE_DEFAULT)

    /** The app of the first task, which stays first when the screen turns off, and of any other that can be seen. */
    fun openApps(): Set<String> {
        val tasks = service("activity_task", "android.app.IActivityTaskManager")
        val method = tasks.javaClass.methods.filter { it.name == "getTasks" }.maxBy { it.parameterCount }
        // How many, and then no filter. Android 14 added the display, where -1 is any.
        val arguments = method.parameterTypes.mapIndexed<Class<*>, Any> { index, type ->
            when {
                index == 0 -> TASKS
                type == Boolean::class.javaPrimitiveType -> false
                else -> -1
            }
        }
        val isVisible = TaskInfo::class.java.getField("isVisible")
        return (method.invoke(tasks, *arguments.toTypedArray()) as List<*>).filterIsInstance<TaskInfo>()
            .filterIndexed { index, task -> index == 0 || isVisible.getBoolean(task) }
            .flatMap { listOfNotNull(it.topActivity, it.baseActivity) }.map { it.packageName }.toSet()
    }

    /** For an app, Android hides who is playing. On Android 12 it also does for the shell user, but not in the report. */
    fun playingApps(): Set<String> {
        val uids = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) playersFromService() else playersFromReport()
        return uids.flatMap { packages.getPackagesForUid(it).orEmpty().toList() }.toSet()
    }

    private fun playersFromReport(): Set<Int> = checkNotNull(AudioReport.playing(report("audio"))) { "The audio report has no players" }

    private fun playersFromService(): Set<Int> {
        val audio = service("audio", "android.media.IAudioService")
        val players = audio.javaClass.getMethod("getActivePlaybackConfigurations").invoke(audio) as List<*>
        return players.filterNotNull()
            .filter { it.javaClass.getMethod("getPlayerState").invoke(it) == PLAYING }
            .map { it.javaClass.getMethod("getClientUid").invoke(it) as Int }.toSet()
    }

    /** `PackageManager.RESTRICTION_*`. Android keeps one number for each app, whoever sets it. */
    fun setDistractions(packageNames: Array<String>, flags: Int) {
        val int = Int::class.javaPrimitiveType
        packageService.javaClass.getMethod("setDistractingPackageRestrictionsAsUser", Array<String>::class.java, int, int)
            .invoke(packageService, packageNames, flags, 0)
    }

    fun service(name: String, type: String): Any {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, name)
        return Class.forName("$type\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    /** As it was set, without what Android makes of it at the moment. The call that replaces this one is not in older versions. */
    @Suppress("DEPRECATION")
    private fun modeOf(operation: String, app: ApplicationInfo): Int = appOps.unsafeCheckOpRawNoThrow(operation, app.uid, app.packageName)

    private fun setMode(operation: String, app: ApplicationInfo, mode: Int) {
        val int = Int::class.javaPrimitiveType
        AppOpsManager::class.java
            .getMethod("setMode", String::class.java, int, String::class.java, int)
            .invoke(appOps, operation, app.uid, app.packageName, mode)
    }

    private companion object {
        const val SHELL = "com.android.shell"
        const val BACKGROUND = "android:run_any_in_background"
        const val TASKS = 5

        /** `AudioPlaybackConfiguration.PLAYER_STATE_STARTED`. */
        const val PLAYING = 2
        const val EXEMPTION = "android:system_exempt_from_suspension"
    }
}
