package io.github.apollodaniel.frostnap.access

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import android.util.Log
import java.util.concurrent.atomic.AtomicReference

/**
 * Where the process that root started leaves its connection. It is out in the open, so it takes one only from root, and
 * only while root is the chosen access. It has no data.
 */
class RootProvider : ContentProvider() {
    /** Lives as long as this process. The service watches it, and ends when it is gone. */
    private val life = Binder()

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val caller = Binder.getCallingUid()
        if (caller != Process.ROOT_UID) throw SecurityException("The user $caller may not hand over the service")
        val service = extras?.getBinder(SERVICE)
        val taker = taker.get()
        if (method != HAND_OVER || service == null || taker == null) {
            Log.w("FrostnapAccess", "Nobody waits for a service from root")
            return null
        }
        taker(service)
        return Bundle().apply { putBinder(LIFE, life) }
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, arguments: Array<String>?, order: String?): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, arguments: Array<String>?) = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, arguments: Array<String>?) = 0

    companion object {
        const val HAND_OVER = "handOver"
        const val SERVICE = "service"
        const val LIFE = "life"

        fun authorityOf(packageName: String) = "$packageName.root"

        /** Who wants the service. It is called on another thread. */
        internal val taker = AtomicReference<((IBinder) -> Unit)?>(null)
    }
}
