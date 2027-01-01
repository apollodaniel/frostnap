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
                val settings = app.settings.settings.first()
                val open = app.freezer.windowOpen.first()
                if (action == ACTION_REMIND && settings.updateReminder && !open) app.reminder.show()
                // For the next day, or because the clock changed.
                app.reminder.schedule(settings)
                if (open) UpdateService.start(app)
            } catch (e: IOException) {
                Log.w("FrostnapUpdates", "The settings could not be read", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REMIND = "io.github.apollodaniel.frostnap.REMIND"
        private val ACTIONS = setOf(
            ACTION_REMIND,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        )
    }
}
