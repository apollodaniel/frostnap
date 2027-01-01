package io.github.apollodaniel.frostnap.e2e.support

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.test.platform.app.InstrumentationRegistry

/** The app of the tests as the owner of the device, to see what Android lets any owner do. */
object TestOwner {
    private val context = InstrumentationRegistry.getInstrumentation().context
    val policies: DevicePolicyManager = context.getSystemService(DevicePolicyManager::class.java)
    val admin = ComponentName(context, AdminReceiver::class.java)

    /** A device that stays with an owner breaks every test after it, so it always ends without one. */
    fun during(apps: List<Sleeper>, action: () -> Unit) {
        // Android can refuse it in the first seconds after another owner left.
        Device.waitUntil("the tests to own the device") {
            "Success" in Device.run("dpm set-device-owner --user 0 ${admin.flattenToString()}")
        }
        try {
            action()
        } finally {
            if (isOwner()) {
                setSuspended(apps, false)
                apps.forEach { setHidden(it, false) }
                resign()
            }
            check(owner() == null) { "The device still has an owner: ${owner()}" }
        }
    }

    /** With the scope to freeze given to Frostnap, which is what Dhizuku does for it. */
    fun sharing(apps: List<Sleeper>, action: () -> Unit) = during(apps) {
        policies.setDelegatedScopes(admin, Device.target, listOf(DevicePolicyManager.DELEGATION_PACKAGE_ACCESS))
        action()
    }

    fun isOwner(): Boolean = policies.isDeviceOwnerApp(context.packageName)

    @Suppress("DEPRECATION")
    fun resign() = policies.clearDeviceOwnerApp(context.packageName)

    /** The names that Android refused. */
    fun setSuspended(apps: List<Sleeper>, suspended: Boolean): List<String> =
        policies.setPackagesSuspended(admin, apps.map { it.name }.toTypedArray(), suspended).toList()

    fun setHidden(app: Sleeper, hidden: Boolean): Boolean = policies.setApplicationHidden(admin, app.name, hidden)

    fun isHidden(app: Sleeper): Boolean = policies.isApplicationHidden(admin, app.name)

    /** What the owner gets when it does what the ADB user does to disable an app. */
    fun enable(app: Sleeper): Throwable? = runCatching {
        context.packageManager.setApplicationEnabledSetting(app.name, PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, 0)
    }.exceptionOrNull()

    /** The line about the owner in the report of Android, or null without one. */
    fun owner(): String? = Device.run("dumpsys device_policy").lines().map { it.trim() }.dropWhile { !it.startsWith("Device Owner") }
        .firstOrNull { it.startsWith("admin=") }
}
