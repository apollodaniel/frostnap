package io.github.apollodaniel.frostnap.e2e.support

import android.annotation.SuppressLint
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.ActivityManager.RunningTaskInfo
import android.app.AppOpsManager
import android.app.TaskInfo
import android.content.Context
import android.content.ContextWrapper
import android.os.IBinder
import android.os.Looper
import androidx.test.platform.app.InstrumentationRegistry
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.function.Supplier
import kotlin.system.exitProcess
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

    /** The apps on the screen and the ones that play audio, one by line, as the system tells them without a report to read. */
    fun inUse(): String = start("inUse")

    /** Shares the connection by Wi-Fi, as the settings of Android do. Returns what the system answered. */
    fun startHotspot(): String = start("startHotspot")

    fun stopHotspot(): String = start("stopHotspot")

    /** All the sensors, with the camera and the microphone. No command changes them. Answers "on" or "off" as they are after it. */
    fun sensors(on: Boolean? = null): String = start("sensors ${on ?: ""}")

    /** Sets the restrictions that Android has for apps that distract. Answers with the names it refused, or with the error. */
    fun distract(flags: Int, names: List<String>): String = start("distract $flags ${names.joinToString(" ")}")

    private fun start(arguments: String): String {
        val apk = InstrumentationRegistry.getInstrumentation().context.applicationInfo.sourceDir
        return Device.run("app_process -Djava.class.path=$apk / ${AsShell::class.java.name} $arguments").trim()
    }

    private fun ask(what: String, names: List<String>): Answer {
        val text = start("$what ${names.joinToString(" ")}")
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
        if (arguments[0] == "inUse") {
            attempt("tasks", ::printTasks)
            attempt("players", ::printPlayers)
            return
        }
        if (arguments[0].endsWith("Hotspot")) {
            attempt(arguments[0]) { changeHotspot(arguments[0] == "startHotspot") }
            // The system threads of this process would keep it open.
            exitProcess(0)
        }
        if (arguments[0] == "sensors") {
            attempt("sensors") { printSensors(arguments.getOrNull(1)?.toBoolean()) }
            return
        }
        if (arguments[0] == "distract") {
            attempt("distract") {
                val refused = call(
                    service("package", "android.content.pm.IPackageManager"),
                    "setDistractingPackageRestrictionsAsUser",
                    arguments.drop(2).toTypedArray(),
                    arguments[1].toInt(),
                    0
                )
                println("refused=" + (refused as Array<*>).joinToString(","))
            }
            return
        }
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

    /** What fails is printed, because the errors of this process are not seen anywhere else. */
    private fun attempt(name: String, action: () -> Unit) = try {
        action()
    } catch (e: ReflectiveOperationException) {
        println("$name failed: ${e.cause ?: e}")
    } catch (e: RuntimeException) {
        println("$name failed: $e")
    }

    private fun printTasks() {
        val tasks = service("activity_task", "android.app.IActivityTaskManager")
        val method = tasks.javaClass.methods.filter { it.name == "getTasks" }.maxBy { it.parameterCount }
        // How many, and then no filter. Android 14 added the display, where -1 is any.
        val arguments = method.parameterTypes.mapIndexed<Class<*>, Any> { i, type ->
            when {
                i == 0 -> 5
                type == Boolean::class.javaPrimitiveType -> false
                else -> -1
            }
        }
        for (task in method.invoke(tasks, *arguments.toTypedArray()) as List<*>) {
            val info = task as RunningTaskInfo
            val visible = TaskInfo::class.java.getField("isVisible").getBoolean(info)
            println("task visible=$visible top=${info.topActivity?.flattenToShortString()}")
        }
    }

    private fun printPlayers() {
        val audio = service("audio", "android.media.IAudioService")
        for (player in call(audio, "getActivePlaybackConfigurations") as List<*>) {
            val (uid, state) = listOf("getClientUid", "getPlayerState").map { player!!.javaClass.getMethod(it).invoke(player) }
            println("player uid=$uid state=$state $player")
        }
    }

    /** Nothing else prepares the main thread of a process that is not an app. */
    @Suppress("DEPRECATION")
    private fun changeHotspot(on: Boolean) {
        Looper.prepareMainLooper()
        val thread = Class.forName("android.app.ActivityThread").getMethod("systemMain").invoke(null)!!
        val system = call(thread, "getSystemContext") as Context
        // Android refuses the name of the first context of the process, which is not the shell.
        val shell = object : ContextWrapper(system) {
            override fun getOpPackageName() = "com.android.shell"
        }
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "tethering")
        val manager = Class.forName("android.net.TetheringManager").getConstructor(Context::class.java, Supplier::class.java)
            .newInstance(shell, Supplier { binder })
        val wifi = 0
        if (!on) {
            call(manager, "stopTethering", wifi)
            return println("asked to stop")
        }
        val answered = CountDownLatch(1)
        val type = Class.forName("android.net.TetheringManager\$StartTetheringCallback")
        val callback = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, values ->
            println("${method.name} ${values.orEmpty().joinToString()}")
            answered.countDown()
            null
        }
        manager.javaClass.getMethod("startTethering", Int::class.javaPrimitiveType, Executor::class.java, type)
            .invoke(manager, wifi, Executor { it.run() }, callback)
        if (!answered.await(20, TimeUnit.SECONDS)) println("no answer")
    }

    private fun printSensors(on: Boolean?) {
        val sensors = service("sensor_privacy", "android.hardware.ISensorPrivacyManager")
        if (on != null) call(sensors, "setSensorPrivacy", !on)
        println(if (call(sensors, "isSensorPrivacyEnabled") as Boolean) "off" else "on")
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
