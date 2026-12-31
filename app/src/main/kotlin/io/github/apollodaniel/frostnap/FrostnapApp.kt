package io.github.apollodaniel.frostnap

import android.app.Application
import io.github.apollodaniel.frostnap.access.ShizukuAccess
import io.github.apollodaniel.frostnap.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Holds the few objects that live as long as the app does. */
class FrostnapApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val access by lazy { ShizukuAccess(this, scope) }
    val settings by lazy { SettingsStore(this) }
}
