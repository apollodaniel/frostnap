package io.github.apollodaniel.frostnap.freeze

import android.os.RemoteException
import android.util.Log
import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.core.access.cannotUndo
import io.github.apollodaniel.frostnap.core.access.with
import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.Before
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.freeze.FreezeRecord
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.freeze.FrozenApp
import io.github.apollodaniel.frostnap.core.freeze.PausedApp
import io.github.apollodaniel.frostnap.core.freeze.Protection
import io.github.apollodaniel.frostnap.core.freeze.SystemState
import io.github.apollodaniel.frostnap.core.freeze.UpdateWindow
import io.github.apollodaniel.frostnap.core.freeze.reconcile
import io.github.apollodaniel.frostnap.core.freeze.stateOf
import io.github.apollodaniel.frostnap.core.freeze.toFreezeAgain
import io.github.apollodaniel.frostnap.core.freeze.withOpened
import io.github.apollodaniel.frostnap.core.freeze.withPaused
import io.github.apollodaniel.frostnap.core.freeze.withWindow
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.profiles.ProfileItem
import io.github.apollodaniel.frostnap.core.profiles.heldOnlyBy
import io.github.apollodaniel.frostnap.core.profiles.items
import io.github.apollodaniel.frostnap.core.profiles.with
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.settings.SettingsStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How each app answered. An app that needed no change is not here. */
typealias Results = Map<String, FreezeResult>

/** What happened to the apps when a profile was saved: [stuck] should have been unfrozen, and [frozen] should be frozen now. */
data class Saved(val stuck: Results, val frozen: Results = emptyMap())

/**
 * What happened when another profile was chosen: the ones it [left], what should be free now and is [stuck], and the answers of
 * what had to be [frozen].
 */
data class Chosen(val left: List<Profile> = emptyList(), val stuck: Results = emptyMap(), val frozen: Results = emptyMap())

/** An app that is not installed anymore has nothing left to give back. */
private val FreezeResult.isFree get() = this == FreezeResult.DONE || this == FreezeResult.NOT_INSTALLED

/**
 * Freezes and unfreezes apps, one change at a time, and keeps the record of it. A profile is one change.
 *
 * The record is written before an app is frozen. If Frostnap is closed in the middle, [refresh] finds out
 * what happened and gives back what is missing.
 */
class Freezer(
    private val store: RecordStore,
    private val settings: SettingsStore,
    private val service: StateFlow<IPrivilegedService?>,
    private val readApps: () -> List<InstalledApp>,
    private val labelOf: (InstalledApp) -> String = { it.name },
    private val now: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO
) {
    private val turn = Mutex()
    private val installed = MutableStateFlow<List<InstalledApp>?>(null)

    /** What Android said about each app in this [turn]. Null after a change, and then the next one to ask reads it again. */
    private var seen: Map<String, SystemState>? = null
    private val protections = MutableStateFlow<Map<String, Protection>?>(null)
    private val mutableProblems = MutableStateFlow(emptyMap<String, FreezeResult>())

    /** Why the last try to freeze an app failed. One marked as exempt can be suspended after [clearExemption]. */
    val problems: StateFlow<Results> = mutableProblems

    /** Null until everything that decides the state of an app is known. */
    val apps: Flow<List<AppItem>?> = combine(installed, protections, store.record) { installed, protections, record ->
        if (installed == null || protections == null) return@combine null
        installed.map { AppItem(it.name, labelOf(it), it.system, stateOf(it.state, record.apps[it.name], protections[it.name])) }
    }.flowOn(io)

    val profiles: Flow<List<ProfileItem>?> = combine(settings.settings, store.record, apps) { settings, record, apps ->
        apps?.let { settings.profiles.items(record, it) }
    }

    /** While it is open, the apps are free to be updated. */
    val windowOpen: Flow<Boolean> = store.record.map { it.window != null }.distinctUntilChanged()

    /** What Frostnap froze, also when it is only free for the updates. */
    val own: Flow<Set<String>> = store.record.map { it.apps.keys + it.window?.apps?.keys.orEmpty() + it.opened.keys }.distinctUntilChanged()

    /** Free only until the person leaves them. */
    val opened: Flow<Set<String>> = store.record.map { it.opened.keys }.distinctUntilChanged()

    /**
     * Unfreezes everything in the record, and returns what could not be. The profiles stay active. Null without access, and
     * when it was lost in the middle the window is open all the same, because some apps may already be free.
     */
    suspend fun openWindow(): Results? = inTurn {
        if (service.value == null) return@inTurn null
        val stuck = giveBack(store.update { it.withWindow() }.apps).filterValues { !it.isFree }
        stuck.takeIf { ask("open the window") { it.protectedApps() } != null }
    }

    /** While the window is open, the profile is only chosen, and its apps freeze when it closes. False when it is closed. */
    suspend fun holdForWindow(id: String): Boolean = inTurn {
        if (store.record.first().window == null) return@inTurn false
        profiles().firstOrNull { it.id == id }?.let { profile ->
            pause(profile)
            store.update { it.copy(active = it.byScreen + id, byScreen = it.byScreen - id) }
        }
        true
    }

    /** Freezes the same apps again. The window stays open for the ones in [skip], and, without access, for all: then it is null. */
    suspend fun closeWindow(skip: Set<String> = emptySet()): Results? = inTurn {
        val record = store.record.first()
        val window = record.window ?: return@inTurn emptyMap()
        // Another profile may have been chosen while one of these could not be unfrozen.
        giveBack(record.toRelease(next = null, stay = profiles().filter { it.id in record.active }))
        val system = system()
        val again = record.toFreezeAgain(profiles()).filterKeys { system[it]?.frozen == false }
        val results = freezeAgain(again.filterKeys { it !in skip }) ?: return@inTurn null
        val left = window.apps.filterKeys { it in skip && it in again }
        store.update { it.copy(window = if (left.isEmpty()) null else UpdateWindow(left)) }
        results
    }

    /** Unfreezes the app until [closeOpened]. Only what is in the record, as in [unfreeze]. */
    suspend fun open(name: String): FreezeResult = inTurn {
        val frozen = store.record.first().apps[name] ?: return@inTurn FreezeResult.REFUSED
        // On the disk first, so that it freezes again also if Frostnap is closed here.
        store.update { it.withOpened(name) }
        giveBack(mapOf(name to frozen)).getValue(name).also { result ->
            // Without an answer it may be free all the same, and then it still has to freeze again.
            if (result != FreezeResult.DONE && system()[name]?.frozen == true) forgetOpened(setOf(name))
        }
    }

    /** By Frostnap, as far as the record knows. */
    suspend fun froze(name: String): Boolean = name in store.record.first().apps

    /** It is not frozen again by itself anymore. If that happened just before this, it is undone. */
    suspend fun keepOpen(name: String): FreezeResult = inTurn {
        val frozen = forgetOpened(setOf(name)).apps[name] ?: return@inTurn FreezeResult.DONE
        giveBack(mapOf(name to frozen)).getValue(name)
    }

    /** Freezes again what the person left. Null without access. What Android refused stays open, and both have to be tried again. */
    suspend fun closeOpened(names: Set<String>): Results? = inTurn {
        val record = store.record.first()
        val system = system()
        val again = record.toFreezeAgain(profiles(), record.opened.filterKeys { it in names }).filterKeys { system[it]?.frozen == false }
        val results = freezeAgain(again) ?: return@inTurn null
        forgetOpened(names - results.filterValues { it == FreezeResult.REFUSED }.keys)
        results
    }

    /** Reads the system again, and brings the record in line with it. */
    suspend fun refresh() {
        // It takes a while and changes nothing, so a tap does not wait for it.
        val found = withContext(io) { ask("list the protected apps") { it.protectedApps() } }
        inTurn {
            if (found == null) return@inTurn
            protections.value = found.mapValues { (_, reason) -> protectionNamed(reason) }
            reconcile()
        }
    }

    /** Without a [mode], it is the one of the active profile that has the app, or to suspend. */
    suspend fun freeze(name: String, mode: FreezeMode? = null): FreezeResult = inTurn { freezeOne(name, mode) }

    /** Only what is in the record. Anything else was not frozen by Frostnap. */
    suspend fun unfreeze(name: String): FreezeResult = inTurn {
        val frozen = store.record.first().apps[name] ?: return@inTurn FreezeResult.REFUSED
        giveBack(mapOf(name to frozen)).getValue(name).also { if (it.isFree) forgetOpened(setOf(name)) }
    }

    /** Clears the mark that protects the app from being suspended, and suspends it. */
    suspend fun clearExemption(name: String): FreezeResult = inTurn {
        val cleared = ask("clear the exemption of $name") { it.clearExemption(name) }?.let(FreezeResult::of) ?: FreezeResult.REFUSED
        if (cleared == FreezeResult.DONE) freezeOne(name, FreezeMode.SUSPEND) else cleared
    }

    /** The identifiers of the profiles that are active. */
    val activeProfiles: Flow<Set<String>> = store.record.map { it.active }

    suspend fun active(): Set<String> = activeProfiles.first()

    /** The ones that are only active until the screen turns on. */
    suspend fun byScreen(): Set<String> = store.record.first().byScreen

    /** The apps on the screen and the ones that play audio, or null when the system does not say. */
    suspend fun inUse(): Set<String>? = withContext(io) { ask("find the apps in use") { it.inUse() }?.keys }

    /**
     * Makes this the only profile, or none when [id] is null, and changes only what is different: it unfreezes what the one
     * before froze and this one does not ask for, and freezes what is missing. An app that both freeze in the same way is not
     * touched, and neither is one that was frozen by hand. Leaves out the apps in [skip].
     *
     * With [keepScreen], the profiles that are there until the screen turns on stay until then.
     */
    suspend fun choose(id: String?, skip: Set<String> = emptySet(), keepScreen: Boolean = false): Chosen = inTurn {
        val all = profiles()
        val next = all.firstOrNull { it.id == id }
        if (id != null && next == null) return@inTurn Chosen()
        val record = store.record.first()
        val stay = if (keepScreen) record.byScreen else emptySet()
        val left = all.filter { it.id in record.active && it.id != id && it.id !in stay }
        if (next != null && service.value == null) {
            return@inTurn Chosen(left, frozen = next.apps.associateWith { FreezeResult.REFUSED })
        }

        val stuck = giveBack(record.toRelease(next, all.filter { it.id in stay })).filterValues { !it.isFree }
        // While something is still frozen because of it, a profile can be asked to unfreeze again.
        val gone = left.filter { profile -> profile.apps.none { it in stuck && it !in next?.apps.orEmpty() } }.map { it.id }.toSet()
        store.update { now ->
            val rest = now.without(gone + setOfNotNull(next?.id))
            if (next == null) rest else rest.copy(active = rest.active + next.id)
        }
        Chosen(left, stuck, next?.let { freezeAppsOf(it.copy(apps = it.apps - skip)) }.orEmpty())
    }

    /** What a profile froze and neither [next] nor the ones in [stay] ask for, and what [next] asks to freeze in another way. */
    private suspend fun FreezeRecord.toRelease(next: Profile?, stay: List<Profile>): Map<String, FrozenApp> {
        val mode = next?.mode?.with(settings.settings.first().access.abilities)
        return apps.filter { (name, app) ->
            when {
                app.byHand -> false
                next != null && name in next.apps -> app.mode != mode
                else -> stay.none { name in it.apps }
            }
        }
    }

    /**
     * Freezes the profile next to the one that the person chose, and also what is still free in one that is already active. With
     * [untilScreenOn], it is only there until the screen turns on. Leaves out the apps in [skip]. It may have to wait for its
     * turn, so it asks [stop] again right before it changes anything.
     */
    suspend fun freezeProfile(
        id: String,
        skip: Set<String> = emptySet(),
        untilScreenOn: Boolean = false,
        stop: () -> Boolean = { false }
    ): Results = inTurn {
        val profile = profiles().firstOrNull { it.id == id } ?: return@inTurn emptyMap()
        if (stop()) return@inTurn emptyMap()
        if (service.value == null) return@inTurn profile.apps.associateWith { FreezeResult.REFUSED }
        val wasActive = id in store.record.first().active
        store.update { it.copy(active = it.active + id, byScreen = if (untilScreenOn && !wasActive) it.byScreen + id else it.byScreen) }
        freezeAppsOf(profile.copy(apps = profile.apps - skip), stop).also { results ->
            if (!wasActive && results.isEmpty() && stop()) store.update { it.without(setOf(id)) }
        }
    }

    /** What another active profile also asks for, or was frozen by hand, stays frozen. */
    suspend fun unfreezeProfile(id: String): Results = inTurn {
        val profile = profiles().firstOrNull { it.id == id } ?: return@inTurn emptyMap()
        release(profile, profile.apps).also { results ->
            // While something is still frozen because of it, the profile can be asked to unfreeze again.
            if (results.values.all { it.isFree }) store.update { it.without(setOf(id)) }
        }
    }

    /** What is frozen out of [names], no matter by whom, as of the last change or look at the system. */
    fun frozenOf(names: Set<String>): Set<String> =
        installed.value.orEmpty().filter { it.name in names && it.state.frozen }.map { it.name }.toSet()

    /**
     * Creates the profile, or changes the one with the same identifier. What leaves an active profile is unfrozen, and what
     * comes in is frozen. An app that could not be unfrozen stays in the profile, which then also keeps its mode.
     */
    suspend fun saveProfile(profile: Profile): Saved = inTurn {
        val old = profiles().firstOrNull { it.id == profile.id }
        val active = profile.id in store.record.first().active
        val released = when {
            old == null -> emptyMap()

            // To change the mode, the apps have to be frozen again.
            active && old.mode != profile.mode -> release(old, old.apps)

            else -> release(old, old.apps - profile.apps)
        }
        val stuck = released.filterValues { !it.isFree }
        val mode = if (old == null || stuck.isEmpty()) profile.mode else old.mode
        val saved = profile.copy(apps = profile.apps + stuck.keys, mode = mode)
        settings.update { it.copy(profiles = it.profiles.with(saved)) }
        when {
            !active -> Saved(stuck, emptyMap())

            store.record.first().window == null -> Saved(stuck, freezeAppsOf(saved))

            // Not in the middle of the updates.
            else -> {
                pause(saved)
                Saved(stuck, emptyMap())
            }
        }
    }

    /** A profile goes away only after its apps are free. */
    suspend fun deleteProfile(id: String): Results = inTurn {
        val profile = profiles().firstOrNull { it.id == id } ?: return@inTurn emptyMap()
        release(profile, profile.apps).also { results ->
            if (results.values.all { it.isFree }) {
                settings.update { settings -> settings.copy(profiles = settings.profiles.filter { it.id != id }) }
                store.update { it.without(setOf(id)) }
            }
        }
    }

    /** Changes the settings with no change to the apps in the middle, and says which profiles are active. Freezes nothing. */
    suspend fun changeSettings(change: (Settings, Set<String>) -> Settings) = inTurn {
        val active = store.record.first().active
        settings.update { change(it, active) }
    }

    /**
     * Chooses another access, after unfreezing what the new one could not. Returns what stayed frozen, and then the access
     * is the same as before, unless it is [anyway]: the record keeps those apps for when the old access is back.
     */
    suspend fun changeAccess(to: AccessKind, anyway: Boolean = false): Results = inTurn {
        val stays = cannotUndo(settings.settings.first().access, to)
        val stuck = giveBack(store.record.first().apps.filterValues { it.mode in stays }).filterValues { !it.isFree }
        if (stuck.isEmpty() || anyway) settings.update { it.copy(access = to) }
        stuck
    }

    /** The system is read before the [action], and again after it changed something. Each reading takes a while. */
    private suspend fun <T> inTurn(action: suspend () -> T): T = turn.withLock {
        withContext(io) {
            look()
            action().also { system() }
        }
    }

    private suspend fun profiles(): List<Profile> = settings.settings.first().profiles

    private suspend fun freezeOne(name: String, mode: FreezeMode?): FreezeResult {
        val active = store.record.first().active
        // An app that came out of an active profile and is frozen again goes back to it.
        val owner = profiles().firstOrNull { it.id in active && name in it.apps }
        return freezeNow(setOf(name), mode ?: owner?.mode ?: FreezeMode.SUSPEND, byHand = owner == null).getValue(name)
    }

    /** What is already frozen, by Frostnap or not, needs nothing. What is not installed may come back some day. */
    private suspend fun freezeAppsOf(profile: Profile, stop: () -> Boolean = { false }): Results {
        val system = system()
        return freezeNow(profile.apps.filter { system[it]?.frozen == false }.toSet(), profile.mode, byHand = false, stop)
    }

    /** Each one as it was. Null when Shizuku stopped in the middle, and then no app was really refused. */
    private suspend fun freezeAgain(apps: Map<String, PausedApp>): Results? {
        val results = apps.entries.groupBy({ it.value }, { it.key }).flatMap { (app, names) ->
            freezeNow(names.toSet(), app.mode, app.byHand).toList()
        }.toMap()
        return results.takeIf { ask("freeze the apps again") { it.protectedApps() } != null }
    }

    /** They freeze when the window closes. */
    private suspend fun pause(profile: Profile) {
        val system = system()
        val free = profile.apps.filter { system[it]?.frozen == false }
        store.update { it.withPaused(free.associateWith { PausedApp(profile.mode, byHand = false) }) }
    }

    private suspend fun release(profile: Profile, names: Set<String>): Results {
        val record = store.record.first()
        val held = record.heldOnlyBy(profile, profiles(), names)
        return giveBack(record.apps.filterKeys { it in held })
    }

    private suspend fun freezeNow(names: Set<String>, asked: FreezeMode, byHand: Boolean, stop: () -> Boolean = { false }): Results {
        val mode = asked.with(settings.settings.first().access.abilities)
        val system = system()
        // Already frozen, by Frostnap or not. Freezing again would lose what it was like before, or take what is not ours.
        val refused = names.filter { system[it]?.frozen != false }
            .associateWith { if (it in system) FreezeResult.REFUSED else FreezeResult.NOT_INSTALLED }
        // Something left from before: the app was unfrozen outside, and what it had was not given back yet.
        val left = store.record.first().apps.filterKeys { it in names && it !in refused }
        val stuck = giveBack(left).filterValues { it != FreezeResult.DONE }

        val results = refused + stuck + freezeFree((names - refused.keys - stuck.keys).toList(), mode, byHand, stop)
        mutableProblems.update { it - names + results.filterValues { result -> result != FreezeResult.DONE } }
        return results
    }

    private suspend fun freezeFree(names: List<String>, mode: FreezeMode, byHand: Boolean, stop: () -> Boolean): Results {
        if (names.isEmpty()) return emptyMap()
        val refused = names.associateWith { FreezeResult.REFUSED }
        val before = ask("read ${names.size} apps") { it.before(names.toTypedArray()) } ?: return refused
        val since = now()
        store.update { record ->
            record + names.withIndex().associate { (index, name) ->
                // An app that was frozen by hand and is open for now does not become one of the profile.
                val own = byHand || record.opened[name]?.byHand == true
                name to FrozenApp(mode, since, Before(background = before[index * 2], enabled = before[index * 2 + 1]), own)
            }
        }
        if (stop()) {
            store.update { it - names.toSet() }
            return emptyMap()
        }
        // Without an answer, the apps may be frozen. The entries stay until refresh compares them with the system.
        val results = resultsOf("freeze", names) { it.freeze(names.toTypedArray(), mode) } ?: return refused
        val (done, failed) = names.partition { results[it] == FreezeResult.DONE }
        if (failed.isNotEmpty()) store.update { it - failed.toSet() }
        // Only now, so that one that is open for now is not forgotten when something stops in the middle.
        forgetOpened(done.toSet())
        return results
    }

    private suspend fun forgetOpened(names: Set<String>): FreezeRecord = store.update { it.copy(opened = it.opened - names) }

    private suspend fun giveBack(apps: Map<String, FrozenApp>): Results {
        val results = apps.entries.groupBy { it.value.mode }.flatMap { (mode, entries) ->
            val names = entries.map { it.key }
            val before = entries.flatMap { listOf(it.value.before.background, it.value.before.enabled) }.toIntArray()
            val answer = resultsOf("unfreeze", names) { it.unfreeze(names.toTypedArray(), mode, before) }
            (answer ?: names.associateWith { FreezeResult.REFUSED }).toList()
        }.toMap()
        val free = results.filterValues { it.isFree }.keys
        if (free.isNotEmpty()) store.update { it - free }
        return results
    }

    private suspend fun reconcile() {
        val record = store.record.first()
        val found = record.reconcile(system())
        val active = record.active intersect profiles().map { it.id }.toSet()
        if (found.gone.isNotEmpty() || active != record.active) store.update { (it - found.gone).copy(active = active) }
        giveBack(record.apps.filterKeys { it in found.released })
        // It is frozen already, as when Frostnap was closed before it could write that down.
        val system = system()
        val settled = record.opened.keys.filter { system[it]?.frozen == true }.toSet()
        if (settled.isNotEmpty()) forgetOpened(settled)
    }

    private fun system(): Map<String, SystemState> = seen ?: look()

    private fun look(): Map<String, SystemState> {
        val apps = readApps()
        installed.value = apps
        return apps.associate { it.name to it.state }.also { seen = it }
    }

    /** A service that is newer than the app may give a reason the app does not know. */
    private fun protectionNamed(name: String) = Protection.entries.firstOrNull { it.name == name } ?: Protection.ESSENTIAL

    /** Without an answer something may have changed too. */
    private fun resultsOf(what: String, names: List<String>, call: (IPrivilegedService) -> IntArray?): Results? =
        ask("$what ${names.size} apps", call).also { seen = null }?.let { codes -> names.zip(codes.map(FreezeResult::of)).toMap() }

    /** Null when the service is not there or does not answer, as when Shizuku stops in the middle of a call. */
    private fun <T : Any> ask(what: String, call: (IPrivilegedService) -> T?): T? = try {
        service.value?.let(call)
    } catch (e: RemoteException) {
        Log.w(TAG, "No answer to: $what", e)
        null
    } catch (e: RuntimeException) {
        Log.w(TAG, "The service failed to $what", e)
        null
    }

    private fun IPrivilegedService.freeze(names: Array<String>, mode: FreezeMode): IntArray? =
        if (mode == FreezeMode.HIDE) hide(names) else freeze(names, mode == FreezeMode.DISABLE)

    private fun IPrivilegedService.unfreeze(names: Array<String>, mode: FreezeMode, before: IntArray): IntArray? =
        if (mode == FreezeMode.HIDE) unhide(names) else unfreeze(names, mode == FreezeMode.DISABLE, before)

    private companion object {
        const val TAG = "FrostnapFreeze"
    }
}
