package io.github.apollodaniel.frostnap.privileged

import android.annotation.SuppressLint
import android.content.AttributionSource
import android.content.Context
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.util.Log
import io.github.apollodaniel.frostnap.BuildConfig
import io.github.apollodaniel.frostnap.access.RootProvider
import kotlin.system.exitProcess

/**
 * Where the process that root starts begins, in the place of what Shizuku does: it makes a [PrivilegedService], gives it to
 * the app, and ends when the app does. [main] is called by `app_process`.
 */
object RootMain {
    @JvmStatic
    fun main(arguments: Array<String>) {
        try {
            check(Process.myUid() == Process.ROOT_UID) { "Started by the user ${Process.myUid()}, and not by root" }
            @Suppress("DEPRECATION")
            Looper.prepareMainLooper()
            val service = PrivilegedService(systemContext())
            val life = checkNotNull(handOver(service)) { "The app does not want the service" }
            life.linkToDeath({ exitProcess(0) }, 0)
            Log.i(PrivilegedService.TAG, "Started by root")
            Looper.loop()
        } catch (e: ReflectiveOperationException) {
            Log.e(PrivilegedService.TAG, "The service could not start", e)
        } catch (e: RuntimeException) {
            Log.e(PrivilegedService.TAG, "The service could not start", e)
        }
        exitProcess(1)
    }

    /** As in the service of Shizuku. */
    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun systemContext(): Context {
        val type = Class.forName("android.app.ActivityThread")
        return type.getMethod("getSystemContext").invoke(type.getMethod("systemMain").invoke(null)) as Context
    }

    /**
     * A process that Android did not start cannot use a provider in the normal way, so it asks for it as the `content`
     * command does. Returns what lives as long as the app.
     */
    @SuppressLint("PrivateApi", "DiscouragedPrivateApi", "BlockedPrivateApi", "SoonBlockedPrivateApi")
    private fun handOver(service: IBinder): IBinder? {
        val authority = RootProvider.authorityOf(BuildConfig.APPLICATION_ID)
        val activities = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)!!
        val int = Int::class.javaPrimitiveType
        val token = Binder()
        val holder = Class.forName("android.app.IActivityManager")
            .getMethod("getContentProviderExternal", String::class.java, int, IBinder::class.java, String::class.java)
            .invoke(activities, authority, 0, token, "frostnap")
        checkNotNull(holder) { "The app is not there" }
        val provider = holder.javaClass.getField("provider").get(holder)
        val answer = Class.forName("android.content.IContentProvider")
            .getMethod(
                "call",
                AttributionSource::class.java,
                String::class.java,
                String::class.java,
                String::class.java,
                Bundle::class.java
            )
            .invoke(
                provider,
                AttributionSource.Builder(Process.myUid()).build(),
                authority,
                RootProvider.HAND_OVER,
                null,
                Bundle().apply { putBinder(RootProvider.SERVICE, service) }
            ) as Bundle?
        return answer?.getBinder(RootProvider.LIFE)
    }
}
