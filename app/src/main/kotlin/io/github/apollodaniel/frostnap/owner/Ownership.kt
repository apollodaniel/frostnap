package io.github.apollodaniel.frostnap.owner

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService

/**
 * What the device owner lets Frostnap do. It is either the owner itself, or has the scope to freeze from another owner,
 * which is how Dhizuku shares it. Android keeps both after a restart.
 */
class Ownership(private val context: Context) {
    private val policies = context.getSystemService(DevicePolicyManager::class.java)
    private val admin = ComponentName(context, FrostnapAdmin::class.java)
    private val asOwner by lazy { OwnerService(context, admin) }
    private val asDelegate by lazy { OwnerService(context, null) }

    /** What a person types on a computer to make Frostnap the owner. */
    val command = "adb shell dpm set-device-owner ${admin.flattenToShortString()}"

    fun isOwner(): Boolean = policies.isDeviceOwnerApp(context.packageName)

    /** Android refuses the question to an app that has no scope at all. */
    fun isDelegate(): Boolean = try {
        DevicePolicyManager.DELEGATION_PACKAGE_ACCESS in policies.getDelegatedScopes(null, context.packageName)
    } catch (_: SecurityException) {
        false
    }

    /** Runs in this process. Null when Frostnap has neither. */
    fun service(): IPrivilegedService? = when {
        isOwner() -> asOwner
        isDelegate() -> asDelegate
        else -> null
    }

    /** Call it after the apps are free. False when Frostnap had to stay the owner. */
    fun leave(): Boolean = !isOwner() || asOwner.leave()
}
