package io.github.apollodaniel.frostnap.freeze

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.LocaleList
import androidx.core.content.ContextCompat
import io.github.apollodaniel.frostnap.core.freeze.SystemState
import java.util.concurrent.ConcurrentHashMap

/** An app that is updated moves to another [place]. */
data class InstalledApp(val name: String, val place: String?, val system: Boolean, val state: SystemState)

/** The apps on the phone and what Android says about each one. It needs no special access. */
class InstalledApps(private val context: Context) {
    private val packages = context.packageManager

    private val labels = ConcurrentHashMap<String, Label>()

    private data class Label(val text: String, val place: String?, val languages: LocaleList)

    /**
     * It takes a moment, so not on the main thread.
     *
     * Android also counts packages that only bring pictures and measures, dozens of them. They never run, so they stay out.
     */
    fun read(): List<InstalledApp> {
        val seen = packages.getInstalledApplications(0)
        val names = seen.map { it.packageName }.toSet()
        // A hidden app is only in the longer list, which also has the ones that were removed and left their data.
        val hidden = packages.getInstalledApplications(PackageManager.MATCH_UNINSTALLED_PACKAGES)
            .filter { it.packageName !in names && it.flags and ApplicationInfo.FLAG_INSTALLED != 0 }
        return describe(seen, hidden = false) + describe(hidden, hidden = true)
    }

    private fun describe(apps: List<ApplicationInfo>, hidden: Boolean) = apps.filter {
        it.flags and ApplicationInfo.FLAG_HAS_CODE != 0
    }.map {
        InstalledApp(
            name = it.packageName,
            place = it.sourceDir,
            system = it.flags and ApplicationInfo.FLAG_SYSTEM != 0,
            state = SystemState(suspended = it.flags and ApplicationInfo.FLAG_SUSPENDED != 0, disabled = !it.enabled, hidden = hidden)
        )
    }

    /**
     * The name that the person sees. Android opens the file of the app to read it, which takes much longer than all of [read],
     * so it is only for the screens, and only once for each app.
     */
    fun labelOf(app: InstalledApp): String {
        val languages = context.resources.configuration.locales
        labels[app.name]?.takeIf { it.place == app.place && it.languages == languages }?.let { return it.text }
        val text = try {
            packages.getApplicationInfo(app.name, PackageManager.MATCH_UNINSTALLED_PACKAGES).loadLabel(packages).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            // Removed after the list was made.
            return app.name
        }
        return text.ifBlank { app.name }.also { labels[app.name] = Label(it, app.place, languages) }
    }

    /** False when the app has no screen to open. */
    fun open(name: String): Boolean {
        val intent = packages.getLaunchIntentForPackage(name) ?: return false
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    /** Calls [onChange] when an app is installed, removed, or frozen by anything. */
    fun watch(onChange: () -> Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = onChange()
        }
        val packageChanges = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        val suspensions = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGES_SUSPENDED)
            addAction(Intent.ACTION_PACKAGES_UNSUSPENDED)
        }
        listOf(packageChanges, suspensions).forEach {
            ContextCompat.registerReceiver(context, receiver, it, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
    }
}
