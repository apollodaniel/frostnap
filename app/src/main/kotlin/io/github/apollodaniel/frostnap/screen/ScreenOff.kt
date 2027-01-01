package io.github.apollodaniel.frostnap.screen

import android.os.RemoteException
import android.util.Log
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.screen.DozeOutcome
import io.github.apollodaniel.frostnap.core.screen.DozeState
import io.github.apollodaniel.frostnap.core.screen.ScreenOffRun
import io.github.apollodaniel.frostnap.core.screen.SkipReason
import io.github.apollodaniel.frostnap.freeze.Freezer
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.settings.SettingsStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What can be read from the phone without special access. */
interface Phone {
    fun isScreenOn(): Boolean

    fun isCharging(): Boolean
}

/**
 * Freezes the chosen profiles, and only then enters Doze. Android holds background work in Doze, so the order matters.
 * When the screen turns on in the middle, it stops at the next step.
 *
 * One call at a time: [turnedOff], [turnedOn] and [woke] are not for several threads.
 */
class ScreenOff(
    private val settings: SettingsStore,
    private val freezer: Freezer,
    private val history: HistoryStore,
    private val service: StateFlow<IPrivilegedService?>,
    private val phone: Phone,
    private val now: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO
) {
    /** Goes up each time the screen turns on, so that a wait can end early. */
    private val timesOn = MutableStateFlow(0)

    /** Call it as soon as the screen turns on, from any thread, also in the middle of [turnedOff]. */
    fun interrupt() {
        timesOn.value++
    }

    suspend fun turnedOff() {
        val started = timesOn.value
        val settings = settings.settings.first()
        val profiles = settings.profiles.filter { it.onScreenOff }
        if (profiles.isEmpty() && !settings.doze) return
        withTimeoutOrNull(settings.screenOffDelay * 1_000L) { timesOn.first { it != started } }
        val on = { timesOn.value != started || phone.isScreenOn() }
        if (on()) return

        var run = ScreenOffRun(at = now())
        if (service.value == null) return history.save(run.copy(noAccess = true))

        // Without an answer, freezing could close the app that is playing.
        val inUse = if (profiles.isEmpty()) {
            emptyMap()
        } else {
            ask("find the apps in use") {
                it.inUse()
            }?.mapValues { (_, reason) -> reasonOf(reason) }
        }
        if (inUse == null) return history.save(run.copy(noAccess = true))
        for (profile in profiles) {
            if (on()) break
            val free = freezer.freezeProfile(profile.id, skip = inUse.keys)
            val failed = free.filterValues { it != FreezeResult.DONE && it != FreezeResult.NOT_INSTALLED }
            run = run.copy(
                frozen = run.frozen + free.filterValues { it == FreezeResult.DONE }.keys,
                skipped = run.skipped + inUse.filterKeys { it in profile.apps },
                failed = run.failed + failed.mapValues { (_, result) -> result.name }
            )
        }
        run = if (settings.doze) enterDoze(run, on) else run
        if (!run.isEmpty) history.save(run)
    }

    /** Also after Shizuku comes back, because without it Doze could not be ended. */
    suspend fun turnedOn() {
        val run = history.history.first().runs.firstOrNull { it.isOpen }
        if (run != null && ask("leave Doze") { it.leaveDoze() } != null) {
            // Asked for and never confirmed, as when the app was closed in the middle.
            val outcome = if (run.doze == DozeOutcome.ASKED) DozeOutcome.INTERRUPTED else run.doze
            history.save(run.copy(doze = outcome, dozeUntil = now()))
        }
        val record = freezer.active()
        settings.settings.first().profiles.filter {
            it.onScreenOff && it.untilScreenOn && it.id in record
        }.forEach { freezer.unfreezeProfile(it.id) }
    }

    /** Doze ended with the screen off, as when the phone is moved. A maintenance moment ends by itself. */
    suspend fun woke() {
        val run = history.history.first().runs.firstOrNull()?.takeIf { it.isOpen } ?: return
        if (phone.isScreenOn() || phone.isCharging()) return
        val state = ask("read Doze") { it.dozeState() } ?: return
        if (DozeState.of(state)?.isDeep == true) return
        ask("enter Doze again") { it.enterDoze() }
        if (phone.isScreenOn()) turnedOn() else Log.i(TAG, "Doze again after $state, since ${run.dozeSince}")
    }

    private suspend fun enterDoze(run: ScreenOffRun, on: () -> Boolean): ScreenOffRun {
        if (on()) return run.copy(doze = DozeOutcome.INTERRUPTED)
        if (phone.isCharging()) return run.copy(doze = DozeOutcome.CHARGING)
        // On the disk first: if the app is closed here, the next time it runs it knows that there is something to undo.
        history.save(run.copy(doze = DozeOutcome.ASKED))
        val answer = ask("enter Doze") { it.enterDoze() }
        return when {
            // No answer, or the screen turned on during the call. turnedOn comes next, and undoes it.
            answer == null || on() -> run.copy(doze = DozeOutcome.ASKED)

            DozeState.of(answer)?.isDeep == true -> run.copy(doze = DozeOutcome.ENTERED, dozeSince = now())

            else -> run.copy(doze = DozeOutcome.FAILED)
        }
    }

    private fun reasonOf(name: String) = SkipReason.entries.firstOrNull { it.name == name } ?: SkipReason.IN_USE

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
        const val TAG = "FrostnapScreen"
    }
}
