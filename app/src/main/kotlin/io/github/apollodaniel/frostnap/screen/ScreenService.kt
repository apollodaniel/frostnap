package io.github.apollodaniel.frostnap.screen

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.apollodaniel.frostnap.FrostnapApp
import io.github.apollodaniel.frostnap.MainActivity
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.access.AccessState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Watches the screen and runs [ScreenOff]. A scheduled job would wait for Doze to end, and Android only tells about the
 * screen to an app that is already running, so this has to be a foreground service.
 */
class ScreenService : Service() {
    private enum class Event { OFF, ON, WOKE }

    private val app get() = application as FrostnapApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val events = Channel<Event>(Channel.UNLIMITED)
    private val power by lazy { getSystemService(PowerManager::class.java) }

    /** Without it, the phone could sleep between two steps. In Doze it has no effect, and by then the work is done. */
    private val awake by lazy { power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "frostnap:screen") }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> send(Event.OFF)

                Intent.ACTION_SCREEN_ON -> {
                    app.screenOff.interrupt()
                    send(Event.ON)
                }

                PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED -> if (!power.isDeviceIdleMode && !power.isInteractive) send(Event.WOKE)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_screen), NotificationManager.IMPORTANCE_LOW)
        )
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION, notification(app.access.state.value), type)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        scope.launch { for (event in events) run(event) }
        // The connection may come back after the screen turned on, and there may be a Doze to end.
        scope.launch { app.access.service.collect { if (it != null && power.isInteractive) send(Event.ON) } }
        scope.launch {
            app.access.state.collect { getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(it)) }
        }
        scope.launch {
            app.settings.settings.map { it.watchesScreen }.distinctUntilChanged().first { !it }
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        unregisterReceiver(receiver)
        scope.cancel()
        if (awake.isHeld) awake.release()
        super.onDestroy()
    }

    private fun send(event: Event) {
        events.trySend(event)
    }

    private suspend fun run(event: Event) {
        val limit = app.settings.settings.first().screenOffDelay * 1_000L + STEPS_MS
        awake.acquire(limit)
        try {
            when (event) {
                Event.OFF -> app.screenOff.turnedOff()

                Event.ON -> if (power.isInteractive) app.screenOff.turnedOn()

                Event.WOKE -> {
                    // A phone that is being carried would go in and out all the time.
                    delay(STILL_MS)
                    app.screenOff.woke()
                }
            }
        } finally {
            if (awake.isHeld) awake.release()
        }
    }

    private fun notification(state: AccessState): Notification {
        val ready = state is AccessState.Ready || state == AccessState.Connecting
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_ac_unit)
            .setContentTitle(getString(if (ready) R.string.screen_waiting_title else R.string.screen_no_access_title))
            .setContentText(getString(if (ready) R.string.screen_waiting_text else R.string.screen_no_access_text))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    companion object {
        private const val TAG = "FrostnapScreen"
        private const val CHANNEL = "screen"
        private const val NOTIFICATION = 1
        private const val STEPS_MS = 60_000L
        private const val STILL_MS = 20_000L

        /** Android only lets it start from the screen of the app, or right after a restart or an update. */
        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, ScreenService::class.java))
            } catch (e: ForegroundServiceStartNotAllowedException) {
                Log.w(TAG, "The service has to wait until the app is opened", e)
            }
        }
    }
}

/** What Android tells about the phone. */
class AndroidPhone(private val context: Context) : Phone {
    override fun isScreenOn(): Boolean = context.getSystemService(PowerManager::class.java).isInteractive

    override fun isCharging(): Boolean {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        return battery != null && battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    }
}
