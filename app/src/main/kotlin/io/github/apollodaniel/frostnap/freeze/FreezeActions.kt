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
     * [failed] is empty when all went well. There is something to undo only when the tap [activated] it, and then [previous] is
     * the one that was chosen before, or null for none. [kept] are the apps that were not for this profile to unfreeze, because
     * something else froze them.
     */
    data class OfProfile(
        val profile: Profile,
        val froze: Boolean,
        val failed: Results,
        val activated: Boolean = false,
        val kept: Int = 0,
        val previous: Profile? = null
    ) : Notice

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

    /**
     * The only profile from now on, or none when it is null. Only what is different changes, so the one that is already chosen
     * freezes again what was opened or failed before.
     */
    fun choose(profile: Profile?) = run(profile?.id ?: NO_PROFILE) { change(profile) }

    private suspend fun change(profile: Profile?, skip: Set<String> = emptySet(), keepScreen: Boolean = false): Notice.OfProfile? {
        val activated = profile != null && profile.id !in freezer.active()
        val (left, stuck, frozen) = freezer.choose(profile?.id, skip, keepScreen)
        val kept = failuresOf(stuck)
        // What the new one also has is told as its own, because it is not frozen as it asks.
        val shared = kept.filterKeys { it in profile?.apps.orEmpty() }
        val stays = left.firstOrNull { old -> old.apps.any { it in kept && it !in shared } }
        if (stays != null) return Notice.OfProfile(stays, froze = false, kept)
        return profile?.let { Notice.OfProfile(it, froze = true, failuresOf(frozen) + shared, activated, previous = left.firstOrNull()) }
    }

    /**
     * For a tap outside of the app, which has to tell by itself how it ended. Chooses the profile, or none if it is already the
     * chosen one. Null when another change of it is on its way.
     */
    suspend fun switchProfile(profile: Profile): Notice.OfProfile? = start(profile.id) {
        if (profile.id !in freezer.active()) return@start change(profile)
        val failed = failuresOf(freezer.unfreezeProfile(profile.id))
        Notice.OfProfile(profile, froze = false, failed, kept = (freezer.frozenOf(profile.apps) - failed.keys).size)
    }?.await()

    /** For another app, which says what it wants and leaves the apps in [skip] alone. Null as in [switchProfile]. */
    suspend fun changeProfile(profile: Profile, freeze: Boolean, skip: Set<String>): Notice.OfProfile? = start(profile.id) {
        // The screen may be off.
        if (freeze) return@start change(profile, skip, keepScreen = true)
        Notice.OfProfile(profile, froze = false, failuresOf(freezer.unfreezeProfile(profile.id)))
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

    companion object {
        /** Where [busy] has the identifier of a profile, while none is being chosen. */
        const val NO_PROFILE = ""
    }
}
