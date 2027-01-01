package io.github.apollodaniel.frostnap.core.freeze

import io.github.apollodaniel.frostnap.core.profiles.Profile
import kotlinx.serialization.Serializable

/** How an app was frozen before the window opened. */
@Serializable
data class PausedApp(val mode: FreezeMode, val byHand: Boolean)

/** While the person updates the apps, everything Frostnap froze is free. These are the [apps] that freeze again after it. */
@Serializable
data class UpdateWindow(val apps: Map<String, PausedApp> = emptyMap())

private fun FrozenApp.paused() = PausedApp(mode, byHand)

/** With everything that is frozen now, or only open for a while. Opening it a second time keeps what the first one freed. */
fun FreezeRecord.withWindow(): FreezeRecord =
    copy(window = UpdateWindow(window?.apps.orEmpty() + opened + apps.mapValues { it.value.paused() }), opened = emptyMap())

/** The app is about to be free until the person leaves it. Nothing changes when it is not frozen. */
fun FreezeRecord.withOpened(name: String): FreezeRecord = apps[name]?.let { copy(opened = opened + (name to it.paused())) } ?: this

/** Apps that have to be frozen, but only after the window that is open now. */
fun FreezeRecord.withPaused(apps: Map<String, PausedApp>): FreezeRecord = copy(window = window?.let { UpdateWindow(apps + it.apps) })

/**
 * What of [paused] has to be frozen again. An app that only a profile had frozen stays free when that profile was turned off or
 * deleted in the meantime.
 */
fun FreezeRecord.toFreezeAgain(profiles: List<Profile>, paused: Map<String, PausedApp> = window?.apps.orEmpty()): Map<String, PausedApp> =
    buildMap {
        for ((name, app) in paused) {
            val owner = profiles.firstOrNull { it.id in active && name in it.apps }
            when {
                app.byHand -> put(name, app)
                owner != null -> put(name, app.copy(mode = owner.mode))
            }
        }
    }
