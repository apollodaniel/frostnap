package io.github.apollodaniel.frostnap.doze

import android.os.RemoteException
import android.util.Log
import io.github.apollodaniel.frostnap.core.doze.Exemption
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The apps that escape Doze. The list is the one of Android, and nothing of it is kept here: it is read after every change. */
class Exemptions(private val service: StateFlow<IPrivilegedService?>, private val io: CoroutineDispatcher = Dispatchers.IO) {
    private val turn = Mutex()
    private val mutableApps = MutableStateFlow<Map<String, Exemption>?>(null)

    /** Null until Android answers. */
    val apps: StateFlow<Map<String, Exemption>?> = mutableApps

    suspend fun refresh() = update { it.dozeExemptions() }

    suspend fun set(name: String, exempt: Boolean) = update { it.setDozeExemption(name, exempt) }

    private suspend fun update(call: (IPrivilegedService) -> Map<String, String>?) = turn.withLock {
        val found = withContext(io) {
            try {
                service.value?.let(call)
            } catch (e: RemoteException) {
                Log.w(TAG, "No answer about the apps that escape Doze", e)
                null
            } catch (e: RuntimeException) {
                Log.w(TAG, "The service failed with the apps that escape Doze", e)
                null
            }
        }
        // One that Frostnap does not know cannot be changed here either.
        mutableApps.value = found?.mapValues { (_, name) -> Exemption.entries.firstOrNull { it.name == name } ?: Exemption.SYSTEM }
    }

    private companion object {
        const val TAG = "FrostnapDoze"
    }
}
