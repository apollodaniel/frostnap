package io.github.apollodaniel.frostnap.updates

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.apollodaniel.frostnap.FrostnapApp
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Shows the reminder, and brings back after a restart what Android forgets: the alarm, and a window that was open. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action !in ACTIONS) return
        val app = context.applicationContext as FrostnapApp
        val pending = goAsync()
        app.scope.launch {
            try {
                app.reminder.update(app.settings.settings.first(), app.freezer)
                if (app.freezer.windowOpen.first()) {
                    app.reminder.watchWindow()
                    UpdateService.start(app)
                }
            } catch (e: IOException) {
                Log.w("FrostnapUpdates", "The settings could not be read", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_CHECK = "io.github.apollodaniel.frostnap.CHECK_UPDATES"
        private val ACTIONS = setOf(
            ACTION_CHECK,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        )
    }
}
