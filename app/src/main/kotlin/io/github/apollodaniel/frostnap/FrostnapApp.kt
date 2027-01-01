package io.github.apollodaniel.frostnap

import android.app.Application
import android.util.Log
import androidx.datastore.dataStoreFile
import io.github.apollodaniel.frostnap.access.Access
import io.github.apollodaniel.frostnap.access.AccessActions
import io.github.apollodaniel.frostnap.access.ChosenAccess
import io.github.apollodaniel.frostnap.access.RootAccess
import io.github.apollodaniel.frostnap.access.ShizukuAccess
import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.freeze.FreezeActions
import io.github.apollodaniel.frostnap.freeze.Freezer
import io.github.apollodaniel.frostnap.freeze.InstalledApps
import io.github.apollodaniel.frostnap.freeze.RecordStore
import io.github.apollodaniel.frostnap.owner.DhizukuAccess
import io.github.apollodaniel.frostnap.owner.OwnerAccess
import io.github.apollodaniel.frostnap.owner.OwnerActions
import io.github.apollodaniel.frostnap.owner.Ownership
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
    val settings by lazy { SettingsStore(dataStoreFile("settings.json")) }
    val access by lazy { ChosenAccess(settings, scope, ::accessOf) }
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
    val screenOff by lazy { ScreenOff(settings, freezer, history, access.service, AndroidPhone(this)) }
    val reminder by lazy { UpdateReminder(this) }
    val accessActions by lazy { AccessActions(freezer, scope) }
    val freezeActions by lazy { FreezeActions(freezer, scope, installed::open) }

    val ownership by lazy { Ownership(this) }
    val ownerActions by lazy { OwnerActions(freezer, settings.settings, ownership::leave, scope) }

    private fun accessOf(kind: AccessKind): Access = when (kind) {
        AccessKind.SHIZUKU -> ShizukuAccess(this, scope)
        AccessKind.ROOT -> RootAccess(this, scope)
        AccessKind.DHIZUKU -> DhizukuAccess(this, scope, ownership)
        AccessKind.OWNER -> OwnerAccess(ownership)
    }

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            try {
                settings.settings.distinctUntilChangedBy { it.updateReminder to it.updateTime }.collect { reminder.update(it, freezer) }
            } catch (e: IOException) {
                Log.w("FrostnapUpdates", "The settings could not be read", e)
            }
        }
    }
}
