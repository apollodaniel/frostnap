package io.github.apollodaniel.frostnap.freeze

import android.os.RemoteException
import android.util.Log
import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.Before
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.freeze.FreezeRecord
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.freeze.FrozenApp
import io.github.apollodaniel.frostnap.core.freeze.Protection
import io.github.apollodaniel.frostnap.core.freeze.reconcile
import io.github.apollodaniel.frostnap.core.freeze.stateOf
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Freezes and unfreezes apps, one at a time, and keeps the record of it.
 *
 * The record is written before an app is frozen. If Frostnap is closed in the middle, [refresh] finds out
 * what happened and gives back what is missing.
 */
class Freezer(
    private val store: RecordStore,
    private val service: StateFlow<IPrivilegedService?>,
    private val readApps: () -> List<InstalledApp>,
    private val now: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO
) {
    private val turn = Mutex()
    private val installed = MutableStateFlow<List<InstalledApp>?>(null)
    private val protections = MutableStateFlow<Map<String, Protection>?>(null)
    private val mutableExempt = MutableStateFlow(emptySet<String>())

    /** The apps Android refused to suspend because of a mark that can be cleared with [clearExemption]. */
    val exempt: StateFlow<Set<String>> = mutableExempt

    /** Null until everything that decides the state of an app is known. */
    val apps: Flow<List<AppItem>?> = combine(installed, protections, store.record) { installed, protections, record ->
        if (installed == null || protections == null) return@combine null
        installed.map { AppItem(it.name, it.label, it.system, stateOf(it.state, record.apps[it.name], protections[it.name])) }
    }

    /** Reads the system again, and brings the record in line with it. */
    suspend fun refresh() = turn.withLock {
        withContext(io) {
            readInstalled()
            val found = service.value?.let { ask("list the protected apps", it::protectedApps) } ?: return@withContext
            protections.value = found.mapValues { (_, reason) -> protectionNamed(reason) }
            reconcile()
        }
    }

    suspend fun freeze(name: String, mode: FreezeMode): FreezeResult = change { service -> freezeNow(service, name, mode) }

    /** Only what is in the record. Anything else was not frozen by Frostnap. */
    suspend fun unfreeze(name: String): FreezeResult = change { service ->
        val frozen = store.record.first().apps[name] ?: return@change FreezeResult.REFUSED
        giveBack(service, name, frozen)
    }

    /** Clears the mark that protects the app from being suspended, and suspends it. */
    suspend fun clearExemption(name: String): FreezeResult = change { service ->
        val cleared = resultOf("clear the exemption of $name") { service.clearExemption(name) } ?: FreezeResult.REFUSED
        if (cleared == FreezeResult.DONE) freezeNow(service, name, FreezeMode.SUSPEND) else cleared
    }

    private suspend fun change(action: suspend (IPrivilegedService) -> FreezeResult): FreezeResult = turn.withLock {
        withContext(io) {
            val result = service.value?.let { action(it) } ?: FreezeResult.REFUSED
            readInstalled()
            result
        }
    }

    private suspend fun freezeNow(service: IPrivilegedService, name: String, mode: FreezeMode): FreezeResult {
        val state = readInstalled().firstOrNull { it.name == name }?.state ?: return FreezeResult.NOT_INSTALLED
        // Already frozen, by Frostnap or not. Freezing again would lose what it was like before, or take what is not ours.
        if (state.frozen) return FreezeResult.REFUSED
        // Something left from before: the app was unfrozen outside, and what it had was not given back yet.
        store.record.first().apps[name]?.let { if (giveBack(service, name, it) != FreezeResult.DONE) return FreezeResult.REFUSED }

        val before = ask("read $name") { service.before(name) } ?: return FreezeResult.REFUSED
        store.update { it + (name to FrozenApp(mode, now(), Before(background = before[0], enabled = before[1]))) }
        val result = resultOf("freeze $name") { service.freeze(name, mode == FreezeMode.DISABLE) }
        when (result) {
            // Without an answer, the app may be frozen. The entry stays until refresh compares it with the system.
            null -> return FreezeResult.REFUSED

            FreezeResult.DONE -> Unit

            else -> store.update { it - name }
        }
        mutableExempt.update { if (result == FreezeResult.EXEMPT) it + name else it - name }
        return result
    }

    private suspend fun giveBack(service: IPrivilegedService, name: String, app: FrozenApp): FreezeResult {
        val result = resultOf("unfreeze $name") {
            service.unfreeze(name, app.mode == FreezeMode.DISABLE, app.before.background, app.before.enabled)
        }
        if (result == FreezeResult.DONE || result == FreezeResult.NOT_INSTALLED) store.update { it - name }
        return result ?: FreezeResult.REFUSED
    }

    private suspend fun reconcile() {
        val service = service.value ?: return
        val record: FreezeRecord = store.record.first()
        val found = record.reconcile(readInstalled().associate { it.name to it.state })
        if (found.gone.isNotEmpty()) store.update { it.copy(apps = it.apps - found.gone) }
        found.released.forEach { giveBack(service, it, record.apps.getValue(it)) }
    }

    private fun readInstalled(): List<InstalledApp> = readApps().also { installed.value = it }

    /** A service that is newer than the app may give a reason the app does not know. */
    private fun protectionNamed(name: String) = Protection.entries.firstOrNull { it.name == name } ?: Protection.ESSENTIAL

    private fun resultOf(what: String, call: () -> Int): FreezeResult? = ask(what, call)?.let(FreezeResult::of)

    /** Null when the service does not answer, as when Shizuku stops in the middle of a call. */
    private fun <T : Any> ask(what: String, call: () -> T?): T? = try {
        call()
    } catch (e: RemoteException) {
        Log.w(TAG, "No answer to: $what", e)
        null
    } catch (e: RuntimeException) {
        Log.w(TAG, "The service failed to $what", e)
        null
    }

    private companion object {
        const val TAG = "FrostnapFreeze"
    }
}
