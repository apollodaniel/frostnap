package io.github.apollodaniel.frostnap.updates

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.core.updates.nextReminder
import java.time.ZonedDateTime

/** The notification of every day. Each alarm is for one day only, and the next one is set when it arrives. */
class UpdateReminder(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    /** Again with the same values changes nothing. */
    fun schedule(settings: Settings) {
        val alarm = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, UpdateReceiver::class.java).setAction(UpdateReceiver.ACTION_REMIND),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        if (!settings.updateReminder) {
            alarms.cancel(alarm)
            notifications.cancel(NOTIFICATION)
            return
        }
        val at = nextReminder(ZonedDateTime.now(), settings.updateTime).toInstant().toEpochMilli()
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
        } else {
            // On Android 12 the person can take the permission back. It may then come up to an hour late.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
        }
    }

    fun show() {
        val stores = Store.installed(context)
        val first = stores.firstOrNull() ?: return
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
    }

    /** A tap on a button leaves the notification where it is. */
    fun hide() = notifications.cancel(NOTIFICATION)

    private companion object {
        const val CHANNEL = "reminder"
        const val NOTIFICATION = 2
    }
}
