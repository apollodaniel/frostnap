package io.github.apollodaniel.frostnap.access

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import rikka.shizuku.Shizuku

/**
 * Asks the Shizuku app for its connection, the way the terminal tool of Shizuku does.
 *
 * Shizuku normally sends it by itself. On Android 17, Shizuku 13.6.0 only does so when the process of an app
 * starts, so an app that was already open never learns that Shizuku started.
 * See https://github.com/RikkaApps/Shizuku/issues/1988
 */
internal class ConnectionRequest(private val context: Context) {
    private val receiver = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code != ANSWER) return super.onTransact(code, data, reply, flags)
            // Empty when Shizuku is not running.
            data.readStrongBinder()?.let(::accept)
            return true
        }
    }

    fun send() {
        val request = Intent("rikka.shizuku.intent.action.REQUEST_BINDER")
            .setPackage(ShizukuAccess.MANAGER_PACKAGE)
            .putExtra("data", Bundle().apply { putBinder("binder", receiver) })
        context.sendBroadcast(request)
    }

    /** The same call that the provider of the Shizuku library makes when the connection arrives. */
    @SuppressLint("RestrictedApi")
    private fun accept(server: IBinder) {
        if (!Shizuku.pingBinder()) Shizuku.onBinderReceived(server, context.packageName)
    }

    private companion object {
        const val ANSWER = 1
    }
}
