package io.github.apollodaniel.frostnap.freeze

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
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.RemoteException
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.apollodaniel.frostnap.FrostnapApp
import io.github.apollodaniel.frostnap.MainActivity
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.freeze.LastUse
import io.github.apollodaniel.frostnap.core.screen.SkipReason
import io.github.apollodaniel.frostnap.screen.UseReader
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lives while an app is open only for now, and freezes it again after the person leaves it. The apps are on the disk, so this
 * service can start again at any moment and go on from there.
 */
class OpenedService : Service() {
    private val app get() = application as FrostnapApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val phone by lazy { UseReader(this) }
    private val uses = LastUse(LEFT_MS)

    /** With the screen off, the phone would sleep and the seconds would not pass. */
    private val awake by lazy { power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "frostnap:opened").apply { setReferenceCounted(false) } }

    /** Goes up each time the screen turns on or off. */
    private val screens = MutableStateFlow(0)
    private var watching = false
    private var lastStart = 0

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            app.access.refresh()
            screens.update { it + 1 }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_opened), NotificationManager.IMPORTANCE_LOW)
        )
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION, notification(), type)
        } catch (e: ForegroundServiceStartNotAllowedException) {
            // The apps stay on the disk, and the service starts when Frostnap is opened.
            Log.w(TAG, "Android did not let the service start again", e)
            return stopSelf()
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(this, screen, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        watching = true
        app.access.refresh()
        scope.launch {
            combine(app.freezer.opened, app.access.service, screens) { opened, service, _ -> opened to (service != null) }
                .collectLatest { (opened, access) ->
                    when {
                        // Another app may be on its way, and then this does not stop.
                        opened.isEmpty() -> stopSelf(lastStart)

                        access -> watch(opened)
                    }
                    if (awake.isHeld) awake.release()
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStart = startId
        if (intent?.action == ACTION_FREEZE) scope.launch { close(app.freezer.opened.first()) }
        return START_STICKY
    }

    override fun onDestroy() {
        if (watching) unregisterReceiver(screen)
        scope.cancel()
        if (awake.isHeld) awake.release()
        super.onDestroy()
    }

    /** Until something changes: the apps, the access or the screen. */
    private suspend fun watch(opened: Set<String>) {
        var failures = 0
        while (failures < FAILURES) {
            val off = !power.isInteractive
            if (off) awake.acquire(LOOK_MS + STEPS_MS)
            val left = inUse(opened, off)?.let { uses.left(opened, it, SystemClock.elapsedRealtime()) }.orEmpty()
            if (left.isNotEmpty() && !close(left)) failures++
            delay(LOOK_MS)
        }
    }

    /**
     * With the screen off, only the ones that play audio. Null when nobody knows which one is open, as for a device owner without
     * the usage access. Then the apps wait for the screen to turn off.
     */
    private suspend fun inUse(opened: Set<String>, off: Boolean): Set<String>? {
        val answer = withContext(Dispatchers.IO) {
            try {
                app.access.service.value?.inUse()
            } catch (e: RemoteException) {
                Log.w(TAG, "No answer about the apps in use", e)
                null
            } catch (e: RuntimeException) {
                Log.w(TAG, "The service failed to find the apps in use", e)
                null
            }
        }
        val use = phone.read(charging = false)
        return when {
            answer != null -> if (off) answer.filterValues { it == SkipReason.PLAYING.name }.keys else answer.keys

            // It may be one of them.
            use.playing || use.inCall -> opened

            off -> emptySet()

            else -> null
        }
    }

    /** False when it has to be tried again. From here on, nothing stops it in the middle. */
    private suspend fun close(names: Set<String>): Boolean = withContext(NonCancellable) {
        try {
            val results = app.freezer.closeOpened(names)
            Log.i(TAG, if (results == null) "No answer to freeze $names again" else "Frozen again: $results")
            results != null && FreezeResult.REFUSED !in results.values
        } catch (e: IOException) {
            Log.e(TAG, "The apps could not be frozen again", e)
            false
        }
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val freeze = PendingIntent.getForegroundService(this, 0, intent(this).setAction(ACTION_FREEZE), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_ac_unit)
            .setContentTitle(getString(R.string.opened_title))
            .setContentText(getString(R.string.opened_text_notice))
            .setStyle(Notification.BigTextStyle().bigText(getString(R.string.opened_text_notice)))
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, getString(R.string.freeze_now), freeze).build())
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val TAG = "FrostnapOpened"
        private const val CHANNEL = "opened"
        private const val NOTIFICATION = 4
        private const val ACTION_FREEZE = "io.github.apollodaniel.frostnap.FREEZE_OPENED"

        /** Enough to copy something from another app and come back. */
        private const val LEFT_MS = 30_000L
        private const val LOOK_MS = 5_000L
        private const val STEPS_MS = 10_000L
        private const val FAILURES = 3

        private fun intent(context: Context) = Intent(context, OpenedService::class.java)

        fun start(context: Context) {
            try {
                context.startForegroundService(intent(context))
            } catch (e: ForegroundServiceStartNotAllowedException) {
                Log.w(TAG, "The service has to wait until Frostnap is opened", e)
            }
        }
    }
}
