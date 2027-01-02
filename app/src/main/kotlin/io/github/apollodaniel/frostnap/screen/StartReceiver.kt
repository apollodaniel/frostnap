package io.github.apollodaniel.frostnap.screen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.apollodaniel.frostnap.FrostnapApp
import io.github.apollodaniel.frostnap.freeze.OpenedService
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** After a restart or an update of Frostnap, goes on watching the screen and the power without waiting for the app to be opened. */
class StartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext as FrostnapApp
        val pending = goAsync()
        app.scope.launch {
            try {
                val settings = app.settings.settings.first()
                if (settings.needsService || (settings.changesSystem && app.switches.pending.first())) ScreenService.start(app)
                if (app.freezer.opened.first().isNotEmpty()) OpenedService.start(app)
            } catch (e: IOException) {
                Log.w("FrostnapScreen", "The settings could not be read", e)
            } finally {
                pending.finish()
            }
        }
    }
}
