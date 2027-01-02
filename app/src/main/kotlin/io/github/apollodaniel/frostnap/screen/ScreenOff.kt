package io.github.apollodaniel.frostnap.screen

import android.os.RemoteException
import android.util.Log
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.screen.DozeOutcome
import io.github.apollodaniel.frostnap.core.screen.DozeState
import io.github.apollodaniel.frostnap.core.screen.HoldReason
import io.github.apollodaniel.frostnap.core.screen.PhoneUse
import io.github.apollodaniel.frostnap.core.screen.ScreenOffRun
import io.github.apollodaniel.frostnap.core.screen.SkipReason
import io.github.apollodaniel.frostnap.core.screen.Switch
import io.github.apollodaniel.frostnap.core.screen.holdFor
import io.github.apollodaniel.frostnap.core.screen.leftAlone
import io.github.apollodaniel.frostnap.core.settings.Settings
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

    fun use(): PhoneUse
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
    private val inDoze: List<DozeWork> = emptyList(),
    private val now: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO
) {
    /** Goes up each time the screen turns on, so that a wait can end early. */
    private val timesOn = MutableStateFlow(0)

    /** The value of [timesOn] when it last did its work. Until the screen turns on again, there is nothing else to do. */
    private var done: Int? = null

    /** The run that this process saw begin. Of any other, nobody knows what happened while Frostnap was closed. */
    private var seen: Long? = null

    /** The value of [timesOn] when a call, or another exception, stopped the work in the middle. */
    private var held: Int? = null

    /** The value of [timesOn] when the access was lost before the work was done. */
    private var cut: Int? = null

    /** How many times it was lost since the screen turned off. The work itself may be what ends it, as when Shizuku needs the Wi-Fi. */
    private var losses = 0
    private var counted = 0
    private val gaveUp: Boolean get() = losses > MOST_LOSSES

    /** The access was lost with something left to do. When it is back, call [turnedOff] again. */
    val waitsForAccess: Boolean get() = cut == timesOn.value

    /** The work waits for something to end. When it does, call [turnedOff] again. */
    val isHeld: Boolean get() = held == timesOn.value

    /** Nothing holds the work anymore, and it can go on. */
    suspend fun canGoOn(): Boolean = isHeld && settings.settings.first().holdFor(phone.use()) == null

    /** Call it as soon as the screen turns on, from any thread, also in the middle of [turnedOff]. */
    fun interrupt() {
        timesOn.value++
    }

    /** The first call after the screen turned on and off again. */
    private fun countFrom(started: Int) {
        if (counted != started) losses = 0
        counted = started
    }

    /** Also when Shizuku comes back with the screen off. True when it is worth to try Doze [again] later. */
    suspend fun turnedOff(): Boolean {
        val started = timesOn.value
        countFrom(started)
        // All that can be missing is Doze, which Android refused or ended.
        if (done == started) return !gaveUp && again()
        val settings = settings.settings.first()
        val profiles = settings.profiles.filter { it.onScreenOff }
        val toTurnOff = Switch.of(settings.turnsOff)
        if (profiles.isEmpty() && !settings.forcesDoze && toTurnOff.isEmpty()) return false
        // Doze would stop the downloads. When the window closes, this is called again.
        if (freezer.windowOpen.first()) return false
        val goingOn = isHeld || waitsForAccess
        if (!goingOn) withTimeoutOrNull(settings.screenOffDelay * 1_000L) { timesOn.first { it != started } }
        val on = { timesOn.value != started || phone.isScreenOn() }
        if (on()) return false

        // The screen turned on without an answer from the service. What was left to undo is now up to this run.
        val (same, open) = openRuns().partition { goingOn && it.at == seen }
        var run = same.firstOrNull() ?: ScreenOffRun(at = now())
        run = run.copy(activated = run.activated + open.flatMap { it.activated })
        seen = run.at
        if (!run.isEmpty) history.save(run)
        open.forEach { history.save(it.endUnseen(run.at)) }
        hold(settings, started)?.let {
            history.save(run.copy(held = run.held + it))
            return false
        }
        val used = service.value ?: return cutOff(run, started)

        done = started
        cut = null
        if (run.noAccess) {
            run = run.copy(noAccess = false, useUnknown = false, held = run.held + HoldReason.ACCESS)
            history.save(run)
        }
        // It had already finished, and only waited to look at Doze, or to enter it, once more.
        if (run.doze == DozeOutcome.ENTERED || run.doze == DozeOutcome.FAILED) return if (run.dozeSince == null) again() else woke()
        if (profiles.isNotEmpty()) run = freeze(settings, profiles, run, on)
        if (!on() && isLost(used)) return cutOff(run, started)
        // It may have begun while the apps were being frozen.
        hold(settings, started)?.let {
            history.save(run.copy(held = run.held + it))
            return false
        }
        if (toTurnOff.isNotEmpty()) run = turnOff(toTurnOff, run, on)
        if (!on() && isLost(used)) return cutOff(run, started)
        if (settings.forcesDoze) run = enterDoze(run, on)
        // Android may have entered Doze without an answer, and then there is something to undo.
        if (run.doze == DozeOutcome.FAILED && !on() && isLost(used)) return cutOff(run.copy(doze = DozeOutcome.ASKED), started)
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
            val used = service.value ?: return
            // Only its own Doze. Another app may have asked for one too.
            if (open.any { it.askedForDoze } && ask("leave Doze") { it.leaveDoze() } == null) return
            val profiles = settings.settings.first().profiles.filter { it.untilScreenOn }.map { it.id }
            // The person may have chosen one of them since.
            val until = freezer.byScreen()
            open.flatMap { it.activated }.distinct().filter { it in profiles && it in until }.forEach { freezer.unfreezeProfile(it) }
            // The runs stay open, so that the rest is unfrozen when the access is back.
            if (isLost(used)) return
        }
        inDoze.forEach { it.end() }
        open.forEach { history.save(if (it.at == seen) it.end(now()) else it.endUnseen(now())) }
        if (settings.settings.first().changesSystem) switches.confirm(stop = { !phone.isScreenOn() })
    }

    /** Android says that Doze ended, with the screen off. True when it is worth to try [again] later. */
    suspend fun woke(): Boolean {
        val started = timesOn.value
        val run = current()?.takeIf { it.dozeSince != null } ?: return false
        if (phone.isScreenOn()) return false
        // A maintenance moment ends by itself.
        val used = service.value
        val state = ask("read Doze") { it.dozeState() }?.let { DozeState.of(it) }
        if (state == null) {
            if (isLost(used)) waitForAccess(started)
            return false
        }
        if (state.isDeep) return false
        history.save(run.awake(now()))
        inDoze.forEach { it.end() }
        // Then it is the end of the call that brings Doze back, and not the time.
        if (holdDoze(started)) return false
        return !phone.isCharging()
    }

    /** Enters Doze once more, after the phone was moved. True when it has to be tried later. */
    suspend fun again(): Boolean {
        val started = timesOn.value
        val run = current()?.takeIf { it.dozeSince == null } ?: return false
        if (phone.isScreenOn() || holdDoze(started) || phone.isCharging()) return false
        val used = service.value
        val deep = sleep("enter Doze again")
        if (deep) history.save(run.copy(doze = DozeOutcome.ENTERED, dozeSince = now()))
        if (deep || !isLost(used)) return !deep
        // Android may have entered Doze without an answer, and then there is something to undo.
        if (run.doze == DozeOutcome.FAILED && run.dozeTime == 0L) history.save(run.copy(doze = DozeOutcome.ASKED))
        waitForAccess(started)
        return false
    }

    /**
     * True when the service that did the work is not there anymore, although another one may already be. The notice that it
     * ended can come later than the first call without an answer, so it is also asked.
     */
    private suspend fun isLost(used: IPrivilegedService?): Boolean =
        used == null || service.value !== used || ask("say that it is there") { it.uid() } == null

    private fun waitForAccess(started: Int) {
        losses++
        cut = if (gaveUp) null else started
        done = if (gaveUp) started else null
    }

    /** Keeps what was done until now. The rest goes on in the same line of the history. */
    private suspend fun cutOff(run: ScreenOffRun, started: Int): Boolean {
        waitForAccess(started)
        history.save(run.copy(noAccess = true, useUnknown = false))
        return false
    }

    /** With nothing between reading and keeping it, so that the end of a call cannot be missed. */
    private fun hold(settings: Settings, started: Int): HoldReason? {
        val reason = settings.holdFor(phone.use())
        held = if (reason == null) null else started
        if (reason != null) done = null
        return reason
    }

    private suspend fun holdDoze(started: Int): Boolean {
        val reason = hold(settings.settings.first(), started) ?: return false
        current()?.let { history.save(it.copy(held = it.held + reason)) }
        return true
    }

    private suspend fun openRuns() = history.history.first().runs.filter { it.isOpen }

    private suspend fun current() =
        openRuns().firstOrNull { it.at == seen && (it.doze == DozeOutcome.ENTERED || it.doze == DozeOutcome.FAILED) }

    private suspend fun freeze(settings: Settings, profiles: List<Profile>, before: ScreenOffRun, on: () -> Boolean): ScreenOffRun {
        // Of these, some may be frozen all the same: the access was lost before the answer.
        val unsure = before.failed.keys
        var run = before.copy(failed = emptyMap())
        // Without an answer, freezing could close the app that is playing.
        val inUse = ask("find the apps in use") { it.inUse() }?.mapValues { (_, reason) -> reasonOf(reason) }?.let(settings::leftAlone)
            ?: return before.copy(useUnknown = true)
        for (profile in profiles) {
            if (on()) break
            if (profile.untilScreenOn && profile.id !in freezer.active()) {
                // On the disk first. One that was already active was frozen by hand, and stays.
                run = run.copy(activated = run.activated + profile.id)
                history.save(run)
            }
            val results = freezer.freezeProfile(profile.id, skip = inUse.keys, untilScreenOn = profile.untilScreenOn, stop = on)
            val failed = results.filterValues { it != FreezeResult.DONE && it != FreezeResult.NOT_INSTALLED }
            val frozen = results.filterValues { it == FreezeResult.DONE }.keys + freezer.frozenOf(profile.apps intersect unsure)
            run = run.copy(
                frozen = run.frozen + frozen,
                skipped = run.skipped + inUse.filterKeys { it in profile.apps },
                failed = run.failed + failed.mapValues { (_, result) -> result.name }
            )
        }
        return run
    }

    private suspend fun turnOff(chosen: List<Switch>, run: ScreenOffRun, on: () -> Boolean): ScreenOffRun {
        // With the charger connected, Android refuses the battery saver.
        val saver = if (phone.isCharging()) setOf(Switch.BATTERY_SAVER) else emptySet()
        val leaveAlone = saver + Switch.of(phone.use().switchesToKeep())
        val result = switches.turnOff(chosen, leaveAlone, stop = on)
        return run.copy(turnedOff = run.turnedOff + result.turnedOff.map { it.id }, notTurnedOff = result.refused.map { it.id }.toSet())
    }

    private suspend fun enterDoze(run: ScreenOffRun, on: () -> Boolean): ScreenOffRun {
        // One that was asked for before the access was lost still has to be undone.
        if (on()) return if (run.doze == DozeOutcome.ASKED) run else run.copy(doze = DozeOutcome.INTERRUPTED)
        if (phone.isCharging()) return run.copy(doze = DozeOutcome.CHARGING)
        // On the disk first: if the app is closed here, the next time it runs it knows that there is something to undo.
        val asked = run.copy(doze = DozeOutcome.ASKED)
        history.save(asked)
        val deep = sleep("enter Doze")
        return when {
            // The screen turned on during the call. turnedOn comes next, and undoes it.
            on() -> asked

            deep -> run.copy(doze = DozeOutcome.ENTERED, dozeSince = now())

            else -> run.copy(doze = DozeOutcome.FAILED)
        }
    }

    /** True when the phone is in deep Doze after it. */
    private suspend fun sleep(what: String): Boolean {
        inDoze.forEach { it.start() }
        val deep = ask(what) { it.enterDoze() }?.let { DozeState.of(it) }?.isDeep == true
        if (!deep) inDoze.forEach { it.end() }
        return deep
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
        const val MOST_LOSSES = 3
    }
}
