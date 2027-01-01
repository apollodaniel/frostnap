package io.github.apollodaniel.frostnap.updates

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.content.edit
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.core.updates.nextReminder
import io.github.apollodaniel.frostnap.freeze.Freezer
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first

/** The notification of every day. Each alarm is for one day only, and the next one is set when it arrives. */
class UpdateReminder(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    /** When the next one is due. An alarm does not survive a restart, and this tells that it was missed. */
    private val memory = context.getSharedPreferences("reminder", Context.MODE_PRIVATE)

    /** Shows the one that is due, if any, and sets the alarm for the next. Again with the same values changes nothing. */
    suspend fun update(settings: Settings, freezer: Freezer) {
        val now = ZonedDateTime.now()
        val due = memory.getLong(NEXT, Long.MAX_VALUE) <= now.toInstant().toEpochMilli()
        if (!settings.updateReminder) {
            alarms.cancel(alarm(EXACT))
            alarms.cancel(alarm(BACKUP))
            // Without a next one, it was already off, and what is there was asked for by an automation app.
            if (memory.contains(NEXT)) notifications.cancel(NOTIFICATION)
            memory.edit { remove(NEXT) }
            return
        }
        val next = nextReminder(now, settings.updateTime).toInstant().toEpochMilli()
        memory.edit { putLong(NEXT, next) }
        if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm(EXACT))
        // Before Android 13 the person can take the permission back, and that erases the exact one. This one may come late.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm(BACKUP))
        }
        if (due && !freezer.windowOpen.first()) show(freezer.own.first())
    }

    private fun alarm(request: Int) = PendingIntent.getBroadcast(
        context,
        request,
        Intent(context, UpdateReceiver::class.java).setAction(UpdateReceiver.ACTION_CHECK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** Starts the service again if Android closed it with the window open. An exact alarm is allowed to, and a closed app is not. */
    fun watchWindow() {
        val at = SystemClock.elapsedRealtime() + WATCH_MS
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, alarm(WINDOW))
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, alarm(WINDOW))
        }
    }

    fun stopWatching() = alarms.cancel(alarm(WINDOW))

    /**
     * False without a store, or when the person does not let Frostnap show it. [own] are the apps that Frostnap itself froze.
     *
     * Also for the automation apps: Android does not let an app in the background open a store, so a tap is needed.
     */
    fun show(own: Set<String>): Boolean {
        val stores = Store.installed(context, own)
        val first = stores.firstOrNull() ?: return false
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.channel_reminder), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_ac_unit)
            .setContentTitle(context.getString(R.string.reminder_title))
            .setContentText(context.getString(R.string.reminder_text, context.getString(first.title)))
            .setContentIntent(UpdateActivity.pending(context, first))
            .setAutoCancel(true)
        for (store in stores.drop(1)) {
            val action = Notification.Action.Builder(null, context.getString(store.title), UpdateActivity.pending(context, store))
            notification.addAction(action.build())
        }
        notifications.notify(NOTIFICATION, notification.build())
        return notifications.areNotificationsEnabled() &&
            notifications.getNotificationChannel(CHANNEL).importance != NotificationManager.IMPORTANCE_NONE
    }

    /** A tap on a button leaves the notification where it is. */
    fun hide() = notifications.cancel(NOTIFICATION)

    private companion object {
        const val CHANNEL = "reminder"
        const val NOTIFICATION = 2
        const val NEXT = "next"
        const val EXACT = 0
        const val BACKUP = 1
        const val WINDOW = 2
        const val WATCH_MS = 15 * 60_000L
    }
}
