package io.github.apollodaniel.frostnap

import android.app.Application
import android.util.Log
import androidx.datastore.dataStoreFile
import io.github.apollodaniel.frostnap.access.ShizukuAccess
import io.github.apollodaniel.frostnap.doze.DozeParts
import io.github.apollodaniel.frostnap.freeze.FreezeActions
import io.github.apollodaniel.frostnap.freeze.Freezer
import io.github.apollodaniel.frostnap.freeze.InstalledApps
import io.github.apollodaniel.frostnap.freeze.RecordStore
import io.github.apollodaniel.frostnap.screen.AndroidPhone
import io.github.apollodaniel.frostnap.screen.HistoryStore
import io.github.apollodaniel.frostnap.screen.ScreenOff
import io.github.apollodaniel.frostnap.settings.SettingsStore
import io.github.apollodaniel.frostnap.updates.UpdateReminder
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

/** Holds the few objects that live as long as the app does. */
class FrostnapApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val access by lazy { ShizukuAccess(this, scope) }
    val settings by lazy { SettingsStore(dataStoreFile("settings.json")) }
    private val installed by lazy { InstalledApps(this) }
    val freezer by lazy {
        Freezer(RecordStore(dataStoreFile("frozen.json")), settings, access.service, installed::read).also { freezer ->
            // Many changes in a row, as when the store updates apps, ask for one more reading and not for one each.
            val changes = Channel<Unit>(Channel.CONFLATED)
            installed.watch { changes.trySend(Unit) }
            scope.launch { access.service.collect { changes.send(Unit) } }
            scope.launch { for (change in changes) freezer.refresh() }
        }
    }
    val history by lazy { HistoryStore(dataStoreFile("history.json")) }
    val doze by lazy { DozeParts(this, settings, access) }
    val screenOff by lazy { ScreenOff(settings, freezer, history, access.service, AndroidPhone(this), listOf(doze.silence)) }
    val reminder by lazy { UpdateReminder(this) }
    val freezeActions by lazy { FreezeActions(freezer, scope, installed::open) }

    override fun onCreate() {
        super.onCreate()
        scope.launch { doze.silence.watch() }
        scope.launch {
            try {
                settings.settings.distinctUntilChangedBy { it.updateReminder to it.updateTime }.collect { reminder.update(it, freezer) }
            } catch (e: IOException) {
                Log.w("FrostnapUpdates", "The settings could not be read", e)
            }
        }
    }
}
