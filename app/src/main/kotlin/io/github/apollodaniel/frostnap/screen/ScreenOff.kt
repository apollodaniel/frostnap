package io.github.apollodaniel.frostnap.screen

import android.os.RemoteException
import android.util.Log
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.screen.DozeOutcome
import io.github.apollodaniel.frostnap.core.screen.DozeState
import io.github.apollodaniel.frostnap.core.screen.ScreenOffRun
import io.github.apollodaniel.frostnap.core.screen.SkipReason
import io.github.apollodaniel.frostnap.core.screen.Switch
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
 * One call at a time: everything but [interrupt] is not for several threads.
 */
class ScreenOff(
    private val settings: SettingsStore,
    private val freezer: Freezer,
    private val history: HistoryStore,
    private val service: StateFlow<IPrivilegedService?>,
    private val phone: Phone,
    private val switches: Switches,
    private val now: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO
) {
    /** Goes up each time the screen turns on, so that a wait can end early. */
    private val timesOn = MutableStateFlow(0)

    /** The value of [timesOn] when it last did its work. Until the screen turns on again, there is nothing else to do. */
    private var done: Int? = null

    /** The run that this process saw begin. Of any other, nobody knows what happened while Frostnap was closed. */
    private var seen: Long? = null

    /** Call it as soon as the screen turns on, from any thread, also in the middle of [turnedOff]. */
    fun interrupt() {
        timesOn.value++
    }

    /** Also when Shizuku comes back with the screen off. True when it is worth to try Doze [again] later. */
    suspend fun turnedOff(): Boolean {
        val started = timesOn.value
        if (done == started) return false
        val settings = settings.settings.first()
        val profiles = settings.profiles.filter { it.onScreenOff }
        val toTurnOff = Switch.of(settings.turnOff)
        if (profiles.isEmpty() && !settings.doze && toTurnOff.isEmpty()) return false
        // Doze would stop the downloads. When the window closes, this is called again.
        if (freezer.windowOpen.first()) return false
        withTimeoutOrNull(settings.screenOffDelay * 1_000L) { timesOn.first { it != started } }
        val on = { timesOn.value != started || phone.isScreenOn() }
        if (on()) return false

        // The screen turned on without an answer from the service. What was left to undo is now up to this run.
        val open = openRuns()
        var run = ScreenOffRun(at = now(), activated = open.flatMap { it.activated }.toSet())
        seen = run.at
        if (!run.isEmpty) history.save(run)
        open.forEach { history.save(it.endUnseen(run.at)) }
        if (service.value == null) {
            history.save(run.copy(noAccess = true))
            return false
        }

        done = started
        if (profiles.isNotEmpty()) run = freeze(profiles, run, on)
        if (toTurnOff.isNotEmpty()) run = turnOff(toTurnOff, run, on)
        if (settings.doze) run = enterDoze(run, on)
        if (!run.isEmpty) history.save(run)
        // The phone may have been moved in that very moment, as when it goes into a pocket.
        return run.doze == DozeOutcome.FAILED
    }

    /** Also when Shizuku comes back with the screen on, because without it nothing could be undone. */
    suspend fun turnedOn() {
        // First, because this is what a person notices.
        switches.giveBack()
        val open = openRuns()
        if (open.any { it.hasToUndo }) {
            if (service.value == null) return
            // Only its own Doze. Another app may have asked for one too.
            if (open.any { it.askedForDoze } && ask("leave Doze") { it.leaveDoze() } == null) return
            val profiles = settings.settings.first().profiles.filter { it.untilScreenOn }.map { it.id }
            open.flatMap { it.activated }.distinct().filter { it in profiles }.forEach { freezer.unfreezeProfile(it) }
        }
        open.forEach { history.save(if (it.at == seen) it.end(now()) else it.endUnseen(now())) }
        switches.confirm(stop = { !phone.isScreenOn() })
    }

    /** Android says that Doze ended, with the screen off. True when it is worth to try [again] later. */
    suspend fun woke(): Boolean {
        val run = current()?.takeIf { it.dozeSince != null } ?: return false
        if (phone.isScreenOn()) return false
        // A maintenance moment ends by itself.
        val state = ask("read Doze") { it.dozeState() }?.let { DozeState.of(it) } ?: return false
        if (state.isDeep) return false
        history.save(run.awake(now()))
        return !phone.isCharging()
    }

    /** Enters Doze once more, after the phone was moved. True when it has to be tried later. */
    suspend fun again(): Boolean {
        val run = current()?.takeIf { it.dozeSince == null } ?: return false
        if (phone.isScreenOn() || phone.isCharging()) return false
        val deep = ask("enter Doze again") { it.enterDoze() }?.let { DozeState.of(it) }?.isDeep == true
        if (deep) history.save(run.copy(doze = DozeOutcome.ENTERED, dozeSince = now()))
        return !deep
    }

    private suspend fun openRuns() = history.history.first().runs.filter { it.isOpen }

    private suspend fun current() =
        openRuns().firstOrNull { it.at == seen && (it.doze == DozeOutcome.ENTERED || it.doze == DozeOutcome.FAILED) }

    private suspend fun freeze(profiles: List<Profile>, before: ScreenOffRun, on: () -> Boolean): ScreenOffRun {
        var run = before
        // Without an answer, freezing could close the app that is playing.
        val inUse = ask("find the apps in use") { it.inUse() }?.mapValues { (_, reason) -> reasonOf(reason) }
            ?: return if (service.value == null) run.copy(noAccess = true) else run.copy(useUnknown = true)
        for (profile in profiles) {
            if (on()) break
            if (profile.untilScreenOn && profile.id !in freezer.active()) {
                // On the disk first. One that was already active was frozen by hand, and stays.
                run = run.copy(activated = run.activated + profile.id)
                history.save(run)
            }
            val results = freezer.freezeProfile(profile.id, skip = inUse.keys, stop = on)
            val failed = results.filterValues { it != FreezeResult.DONE && it != FreezeResult.NOT_INSTALLED }
            run = run.copy(
                frozen = run.frozen + results.filterValues { it == FreezeResult.DONE }.keys,
                skipped = run.skipped + inUse.filterKeys { it in profile.apps },
                failed = run.failed + failed.mapValues { (_, result) -> result.name }
            )
        }
        return run
    }

    private suspend fun turnOff(chosen: List<Switch>, run: ScreenOffRun, on: () -> Boolean): ScreenOffRun {
        // With the charger connected, Android refuses the battery saver.
        val leaveAlone = if (phone.isCharging()) setOf(Switch.BATTERY_SAVER) else emptySet()
        val result = switches.turnOff(chosen, leaveAlone, stop = on)
        return run.copy(turnedOff = result.turnedOff.map { it.id }.toSet(), notTurnedOff = result.refused.map { it.id }.toSet())
    }

    private suspend fun enterDoze(run: ScreenOffRun, on: () -> Boolean): ScreenOffRun {
        if (on()) return run.copy(doze = DozeOutcome.INTERRUPTED)
        if (phone.isCharging()) return run.copy(doze = DozeOutcome.CHARGING)
        // On the disk first: if the app is closed here, the next time it runs it knows that there is something to undo.
        val asked = run.copy(doze = DozeOutcome.ASKED)
        history.save(asked)
        val deep = ask("enter Doze") { it.enterDoze() }?.let { DozeState.of(it) }?.isDeep == true
        return when {
            // The screen turned on during the call. turnedOn comes next, and undoes it.
            on() -> asked

            deep -> run.copy(doze = DozeOutcome.ENTERED, dozeSince = now())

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
