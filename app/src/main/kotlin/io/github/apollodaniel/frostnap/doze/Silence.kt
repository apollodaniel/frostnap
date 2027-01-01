package io.github.apollodaniel.frostnap.doze

import android.os.RemoteException
import android.util.Log
import androidx.datastore.core.DataStore
import io.github.apollodaniel.frostnap.core.doze.Distractions
import io.github.apollodaniel.frostnap.core.doze.SilenceRecord
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.screen.DozeWork
import io.github.apollodaniel.frostnap.settings.SettingsStore
import io.github.apollodaniel.frostnap.storage.jsonStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Hides the notifications of the chosen apps while the phone is in Doze. Android keeps them, and shows them when it ends.
 *
 * What each app had is on the disk before Android is asked, and leaves it only when Android says that it was given back.
 */
class Silence(
    file: File,
    private val settings: SettingsStore,
    private val service: StateFlow<IPrivilegedService?>,
    private val isScreenOn: () -> Boolean,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : DozeWork {
    private val turn = Mutex()
    private val store: DataStore<SilenceRecord> = jsonStore(file, SilenceRecord(), SilenceRecord.serializer())

    override suspend fun start() = turn.withLock {
        val chosen = settings.settings.first().silentInDoze.toTypedArray()
        if (chosen.isEmpty()) return@withLock
        val now = ask("read the restrictions") { it.distractions(chosen) } ?: return@withLock
        val record = store.updateData { it.with(chosen.zip(now.toList()).toMap()) }
        val names = record.before.keys.toTypedArray()
        if (names.isEmpty()) return@withLock
        // The screen may have turned on in the meantime, and then nobody would show them again before the next time.
        val after = if (isScreenOn()) null else ask("hide the notifications") { it.hideNotifications(names) }
        // Of an app that Android refused to hide, there is nothing to give back.
        if (after !=
            null
        ) {
            forget(names.filterIndexed { index, _ -> after[index] != Distractions.UNKNOWN && !Distractions.hides(after[index]) })
        }
    }

    override suspend fun end() = turn.withLock { giveBack() }

    /** With the screen on nothing may be hidden. It ends what was left by a restart, or when Shizuku stopped in the middle. */
    suspend fun watch(): Unit = try {
        combine(service, store.data) { service, record -> service.takeIf { record.before.isNotEmpty() } }.distinctUntilChanged()
            .collect { if (it != null && isScreenOn()) end() }
    } catch (e: IOException) {
        Log.w(TAG, "The record of the notifications could not be read", e)
        Unit
    }

    private suspend fun giveBack() {
        val before = store.data.first().before
        if (before.isEmpty()) return
        val names = before.keys.toTypedArray()
        val after = ask("show the notifications") { it.showNotifications(names, before.values.toIntArray()) } ?: return
        // An app that is not installed anymore has nothing to get back.
        forget(names.filterIndexed { index, _ -> !Distractions.hides(after[index]) })
    }

    private suspend fun forget(names: List<String>) {
        if (names.isNotEmpty()) store.updateData { it.copy(before = it.before - names.toSet()) }
    }

    private suspend fun <T : Any> ask(what: String, call: (IPrivilegedService) -> T?): T? = withContext(io) {
        try {
            service.value?.let(call)
        } catch (e: RemoteException) {
            Log.w(TAG, "No answer to: $what", e)
            null
        } catch (e: RuntimeException) {
            Log.w(TAG, "The service failed to $what", e)
            null
        }
    }

    private companion object {
        const val TAG = "FrostnapDoze"
    }
}
