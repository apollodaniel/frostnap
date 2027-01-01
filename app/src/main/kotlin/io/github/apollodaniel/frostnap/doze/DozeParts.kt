package io.github.apollodaniel.frostnap.doze

import android.content.Context
import androidx.datastore.dataStoreFile
import io.github.apollodaniel.frostnap.access.ShizukuAccess
import io.github.apollodaniel.frostnap.screen.AndroidPhone
import io.github.apollodaniel.frostnap.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope

/** What Frostnap has around Doze. One of each, for as long as the app lives. */
class DozeParts(context: Context, settings: SettingsStore, private val access: ShizukuAccess) {
    val exemptions = Exemptions(access.service)
    val stats = StatsStore(context.dataStoreFile("doze-stats.json"))
    val silence = Silence(context.dataStoreFile("silence.json"), settings, access.service, AndroidPhone(context)::isScreenOn)

    fun watcher(context: Context, scope: CoroutineScope) = StatsWatcher(context, scope, stats, access.service)
}
