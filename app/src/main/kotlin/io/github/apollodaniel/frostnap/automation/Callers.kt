package io.github.apollodaniel.frostnap.automation

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Process
import android.os.UserHandle
import io.github.apollodaniel.frostnap.core.automation.Caller
import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.AppState
import java.security.MessageDigest

/** Who an app is, as Android tells it. Nothing that the app says about itself is used. */
class Callers(private val context: Context) {
    private val packages = context.packageManager

    /** Null for the shell and the parts of Android, which share their access with too many others, and for other people on the phone. */
    fun of(uid: Int): Caller? {
        if (uid < Process.FIRST_APPLICATION_UID || UserHandle.getUserHandleForUid(uid) != Process.myUserHandle()) return null
        val names = packages.getPackagesForUid(uid)?.toSet().orEmpty()
        val name = names.firstOrNull() ?: return null
        return try {
            // Apps can only share an identifier when they have the same signature.
            val signing = packages.getPackageInfo(name, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo ?: return null
            if (signing.hasMultipleSigners()) {
                Caller(names, signing.apkContentsSigners.hashes())
            } else {
                // From the oldest to the one of today.
                val history = signing.signingCertificateHistory.orEmpty()
                Caller(names, history.takeLast(1).toTypedArray().hashes(), history.dropLast(1).toTypedArray().hashes())
            }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    fun of(name: String): Caller? = try {
        of(packages.getPackageUid(name, 0))
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    fun labelOf(name: String): String = try {
        packages.getApplicationLabel(packages.getApplicationInfo(name, 0)).toString().ifBlank { name }
    } catch (_: PackageManager.NameNotFoundException) {
        name
    }

    /** The apps that can be allowed. Whether one is frozen does not matter here. It takes a moment, so not on the main thread. */
    fun candidates(): List<AppItem> = packages.getInstalledApplications(0)
        .filter { it.uid >= Process.FIRST_APPLICATION_UID && it.uid != Process.myUid() }
        .filter { it.flags and ApplicationInfo.FLAG_HAS_CODE != 0 }
        .map {
            val system = it.flags and ApplicationInfo.FLAG_SYSTEM != 0
            AppItem(it.packageName, it.loadLabel(packages).toString().ifBlank { it.packageName }, system, AppState.Free)
        }

    private fun Array<Signature>.hashes(): Set<String> = map { signature ->
        MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) }
    }.toSet()
}
