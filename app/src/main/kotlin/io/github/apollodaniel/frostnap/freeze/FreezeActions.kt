package io.github.apollodaniel.frostnap.freeze

import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.profiles.Profile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What to tell the person after a tap. */
sealed interface Notice {
    data class OfApp(val name: String, val froze: Boolean, val result: FreezeResult) : Notice

    /**
     * [failed] is empty when all went well. Unfreezing the profile undoes the tap only when the tap [activated] it. [kept] are
     * the apps that were not for this profile to unfreeze, because something else froze them.
     */
    data class OfProfile(val profile: Profile, val froze: Boolean, val failed: Results, val activated: Boolean = false, val kept: Int = 0) :
        Notice

    /** It was unfrozen, but there is nothing to open in it. */
    data class NoScreen(val name: String) : Notice
}

/** The taps of the person. They run in the [scope] of the app, so leaving the screen does not stop one in the middle. */
class FreezeActions(private val freezer: Freezer, private val scope: CoroutineScope, private val open: (String) -> Boolean) {
    private val mutableBusy = MutableStateFlow(emptySet<String>())
    private val mutableNotices = Channel<Notice>(Channel.BUFFERED)

    /** The apps with a change on its way, by name, and the profiles, by identifier. */
    val busy: StateFlow<Set<String>> = mutableBusy
    val notices: Flow<Notice> = mutableNotices.receiveAsFlow()

    fun freeze(app: AppItem, mode: FreezeMode? = null) = run(app.name) {
        Notice.OfApp(app.name, froze = true, freezer.freeze(app.name, mode))
    }

    /** The list already shows that the app is free again, so only a failure is told. */
    fun unfreeze(name: String) = run(name) {
        Notice.OfApp(name, froze = false, freezer.unfreeze(name)).takeIf { it.result != FreezeResult.DONE }
    }

    /** Only for now: it freezes again after the person leaves it. */
    fun openForNow(app: AppItem) = run(app.name) { openNow(app.name) }

    /** The same, for a tap outside of the app, which has to tell by itself when it failed. */
    suspend fun openFromOutside(name: String): Notice? = start(name) { openNow(name) }?.await()

    /** It was open for now, and stays free. */
    fun keepOpen(name: String) = run(name) {
        freezer.keepOpen(name).takeIf { it != FreezeResult.DONE }?.let { Notice.OfApp(name, froze = false, it) }
    }

    private suspend fun openNow(name: String): Notice? {
        val result = freezer.open(name)
        return when {
            result != FreezeResult.DONE -> Notice.OfApp(name, froze = false, result)
            open(name) -> null
            else -> Notice.NoScreen(name)
        }
    }

    fun clearExemption(app: AppItem) = run(app.name) { Notice.OfApp(app.name, froze = true, freezer.clearExemption(app.name)) }

    fun freezeProfile(profile: Profile) = run(profile.id) {
        Notice.OfProfile(profile, froze = true, failuresOf(freezer.freezeProfile(profile.id)), activated = true)
    }

    /** The apps of an active profile that are free, because they were opened or failed before. */
    fun freezeRest(profile: Profile) = run(profile.id) {
        Notice.OfProfile(profile, froze = true, failuresOf(freezer.freezeProfile(profile.id)))
    }

    fun unfreezeProfile(profile: Profile) = run(profile.id) { failure(profile, froze = false, freezer.unfreezeProfile(profile.id)) }

    /**
     * For a tap outside of the app, which has to tell by itself how it ended. Unfreezes the profile if it is active, and
     * freezes it if it is not. Null when another change of it is on its way.
     */
    suspend fun switchProfile(profile: Profile): Notice.OfProfile? = start(profile.id) {
        val froze = profile.id !in freezer.active()
        val results = if (froze) freezer.freezeProfile(profile.id) else freezer.unfreezeProfile(profile.id)
        val failed = failuresOf(results)
        val kept = if (froze) 0 else (freezer.frozenOf(profile.apps) - failed.keys).size
        Notice.OfProfile(profile, froze, failed, activated = froze, kept)
    }?.await()

    /** For another app, which says what it wants and leaves the apps in [skip] alone. Null as in [switchProfile]. */
    suspend fun changeProfile(profile: Profile, freeze: Boolean, skip: Set<String>): Notice.OfProfile? = start(profile.id) {
        val results = if (freeze) freezer.freezeProfile(profile.id, skip) else freezer.unfreezeProfile(profile.id)
        Notice.OfProfile(profile, freeze, failuresOf(results))
    }?.await()

    fun saveProfile(profile: Profile) = run(profile.id) {
        val (stuck, frozen) = freezer.saveProfile(profile)
        failure(profile, froze = false, stuck) ?: failure(profile, froze = true, frozen)
    }

    fun deleteProfile(profile: Profile) = run(profile.id) { failure(profile, froze = false, freezer.deleteProfile(profile.id)) }

    private fun failure(profile: Profile, froze: Boolean, results: Results): Notice? =
        failuresOf(results).takeIf { it.isNotEmpty() }?.let { Notice.OfProfile(profile, froze, it) }

    private fun failuresOf(results: Results): Results = results.filterValues { it != FreezeResult.DONE && it != FreezeResult.NOT_INSTALLED }

    private fun run(key: String, action: suspend () -> Notice?) {
        val change = start(key, action) ?: return
        scope.launch { change.await()?.let { mutableNotices.send(it) } }
    }

    private fun <T> start(key: String, action: suspend () -> T): Deferred<T>? {
        if (key in mutableBusy.value) return null
        mutableBusy.update { it + key }
        return scope.async {
            try {
                action()
            } finally {
                mutableBusy.update { it - key }
            }
        }
    }
}
