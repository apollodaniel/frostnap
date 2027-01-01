package io.github.apollodaniel.frostnap.owner

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.media.AudioManager
import android.os.Process

/**
 * The open app, with what an app may know. The person has to allow it in the settings of Android.
 * When it is not allowed, or something plays, which Android does not say from which app, there is no answer, and nothing is frozen.
 */
class AppsInUse(private val context: Context) {
    fun read(): Set<String> {
        check(isAllowed(context)) { "Frostnap has no usage access" }
        val audio = context.getSystemService(AudioManager::class.java)
        check(audio.activePlaybackConfigurations.isEmpty()) { "Something plays, and an app may not know which one" }
        return setOfNotNull(lastOpened())
    }

    private fun lastOpened(): String? {
        val now = System.currentTimeMillis()
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(now - LOOK_BACK_MS, now)
        val event = UsageEvents.Event()
        var last: String? = null
        while (events.getNextEvent(event)) {
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) last = event.packageName
        }
        return last
    }

    companion object {
        /** Longer than a film. */
        private const val LOOK_BACK_MS = 6 * 60 * 60_000L

        /** The call that replaces this one is not in older versions. */
        @Suppress("DEPRECATION")
        fun isAllowed(context: Context): Boolean = context.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    }
}
