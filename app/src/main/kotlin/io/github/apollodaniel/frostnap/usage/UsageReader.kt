package io.github.apollodaniel.frostnap.usage

import android.content.Context
import android.os.RemoteException
import android.util.Log
import io.github.apollodaniel.frostnap.core.usage.LastUse
import io.github.apollodaniel.frostnap.core.usage.lastUseOf
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** When each app was last used. It is read when a screen asks, and nothing of it is kept. */
class UsageReader(context: Context) {
    private val packages = context.packageManager

    /** Empty when Android does not tell. */
    suspend fun read(service: IPrivilegedService): Map<String, LastUse> = withContext(Dispatchers.IO) {
        val installed = packages.getInstalledPackages(0).associate { it.packageName to it.firstInstallTime }
        val names = installed.keys.toTypedArray()
        val times = try {
            service.lastUses(names)
        } catch (e: RemoteException) {
            Log.w(TAG, "The service stopped before it answered", e)
            return@withContext emptyMap()
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Android did not say when the apps were used", e)
            return@withContext emptyMap()
        }
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        names.withIndex().associate { (index, name) -> name to lastUseOf(installed.getValue(name), times[index + 1], times[0], now, zone) }
    }

    private companion object {
        const val TAG = "FrostnapUsage"
    }
}
