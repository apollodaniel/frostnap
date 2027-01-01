package io.github.apollodaniel.frostnap.e2e.support

import android.annotation.SuppressLint
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.AppOpsManager
import android.os.IBinder
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.system.measureNanoTime

/**
 * The calls that the privileged service of Frostnap makes, without Frostnap. The shell starts [main] in a process of its own,
 * so it has the access of the ADB user, and tells more than the commands of the shell do.
 */
@SuppressLint("PrivateApi", "BlockedPrivateApi", "DiscouragedPrivateApi")
object AsShell {
    /** What the system answered, and how long it took inside that process. */
    data class Answer(val refused: Set<String>, val error: String?, val ms: Map<String, Double>)

    fun suspend(names: List<String>): Answer = ask("suspend", names)

    fun unsuspend(names: List<String>): Answer = ask("unsuspend", names)

    /** Restricts and closes each one, and then suspends all of them in one call. */
    fun freeze(names: List<String>): Answer = ask("freeze", names)

    /** Restricts and suspends all of them, and then closes only the ones that run. Closing is what takes long. */
    fun freezeThenClose(names: List<String>): Answer = ask("freezeThenClose", names)

    private fun ask(what: String, names: List<String>): Answer {
        val apk = InstrumentationRegistry.getInstrumentation().context.applicationInfo.sourceDir
        val text = Device.run("app_process -Djava.class.path=$apk / ${AsShell::class.java.name} $what ${names.joinToString(" ")}")
        val lines = text.lines().filter { "=" in it }.associate { it.substringBefore("=") to it.substringAfter("=") }
        check("done" in lines) { "The process ended without an answer: $text" }
        return Answer(
            refused = lines["refused"].orEmpty().split(",").filter { it.isNotEmpty() }.toSet(),
            error = lines["error"],
            ms = lines.filterKeys { it.startsWith("ms.") }.map { (key, value) -> key.removePrefix("ms.") to value.toDouble() }.toMap()
        )
    }

    @JvmStatic
    fun main(arguments: Array<String>) {
        val names = arguments.drop(1)
        val packages = service("package", "android.content.pm.IPackageManager")
        try {
            val activities = service("activity", "android.app.IActivityManager")
            val freezes = arguments[0].startsWith("freeze")
            if (freezes) timed("restrict") { names.forEach { restrict(packages, it) } }
            if (arguments[0] == "freeze") timed("close") { names.forEach { call(activities, "forceStopPackage", it, 0) } }
            timed("suspend") { println("refused=" + setSuspended(packages, names, arguments[0] != "unsuspend").joinToString(",")) }
            if (arguments[0] == "freezeThenClose") {
                timed("close") {
                    val running = (call(activities, "getRunningAppProcesses") as List<*>).flatMap {
                        (it as RunningAppProcessInfo).pkgList.toList()
                    }
                    names.filter { it in running }.forEach { call(activities, "forceStopPackage", it, 0) }
                }
            }
        } catch (e: ReflectiveOperationException) {
            println("error=${e.cause ?: e}")
        }
        println("done=1")
    }

    private fun timed(name: String, action: () -> Unit) = println("ms.$name=${measureNanoTime(action) / 1e6}")

    private fun service(name: String, type: String): Any {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, name)
        return Class.forName("$type\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    private fun call(service: Any, method: String, vararg arguments: Any): Any? =
        service.javaClass.methods.first { it.name == method && it.parameterCount == arguments.size }.invoke(service, *arguments)

    private fun restrict(packages: Any, name: String) {
        val method = packages.javaClass.methods.first { it.name == "getPackageUid" }
        // The flags are a long since Android 13.
        val flags: Any = if (method.parameterTypes[1] == Long::class.javaPrimitiveType) 0L else Integer.valueOf(0)
        val uid = method.invoke(packages, name, flags, 0)
        val operation = AppOpsManager::class.java.getMethod("strOpToOp", String::class.java).invoke(null, "android:run_any_in_background")!!
        call(service("appops", "com.android.internal.app.IAppOpsService"), "setMode", operation, uid!!, name, AppOpsManager.MODE_IGNORED)
    }

    /** The same way Frostnap fills the parameters. The answer has the names that were refused. */
    private fun setSuspended(packages: Any, names: List<String>, suspended: Boolean): List<String> {
        val method = packages.javaClass.methods.first { it.name == "setPackagesSuspendedAsUser" }
        val arguments = method.parameterTypes.map { type ->
            when (type) {
                Array<String>::class.java -> names.toTypedArray()
                Boolean::class.javaPrimitiveType -> suspended
                Int::class.javaPrimitiveType -> 0
                String::class.java -> "com.android.shell"
                else -> null
            }
        }
        return (method.invoke(packages, *arguments.toTypedArray()) as Array<*>).map { it.toString() }
    }
}
