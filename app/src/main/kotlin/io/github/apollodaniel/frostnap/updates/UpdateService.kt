package io.github.apollodaniel.frostnap.updates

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
import android.content.pm.PackageInstaller
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.RemoteException
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.apollodaniel.frostnap.FrostnapApp
import io.github.apollodaniel.frostnap.MainActivity
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.screen.SkipReason
import io.github.apollodaniel.frostnap.core.updates.Quiet
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lives while the update window is open, and closes it when the installations end. The window itself is on the disk, so
 * this service can start again at any moment and go on from there.
 */
class UpdateService : Service() {
    private val app get() = application as FrostnapApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val installer by lazy { packageManager.packageInstaller }

    /** With the screen off, the phone would sleep and the minutes would not pass. It is never held for long after the last installation. */
    private val awake by lazy { power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "frostnap:updates").apply { setReferenceCounted(false) } }

    private var watching = false
    private var last = SystemClock.elapsedRealtime()
    private var waiting: Job? = null

    /** The person asked for it, and there was no access yet. */
    private var asked = false

    /** How many times in a row it could not be closed. */
    private var failures = 0

    private val sessions = object : PackageInstaller.SessionCallback() {
        override fun onCreated(id: Int) = moved()

        override fun onBadgingChanged(id: Int) = moved()

        override fun onActiveChanged(id: Int, active: Boolean) = moved()

        override fun onProgressChanged(id: Int, progress: Float) = moved()

        override fun onFinished(id: Int, success: Boolean) = moved()
    }

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            app.access.refresh()
            moved()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_window), NotificationManager.IMPORTANCE_LOW)
        )
        // Also for the case where Android refuses this start, or closes the app later and does not bring it back.
        app.reminder.watchWindow()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION, notification(), type)
        } catch (e: ForegroundServiceStartNotAllowedException) {
            // The window stays on the disk, and the service starts when the app is opened.
            Log.w(TAG, "Android did not let the service start again", e)
            return stopSelf()
        }
        installer.registerSessionCallback(sessions)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(this, screen, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        watching = true
        app.access.refresh()

        scope.launch {
            combine(app.freezer.windowOpen, opening) { open, opening -> open || opening > 0 }.first { !it }
            app.reminder.stopWatching()
            stopSelf()
        }
        // Without Shizuku nothing can be frozen, and after a restart of the phone it may take long to come back.
        scope.launch { app.access.service.collect { if (asked && it != null) freezeAll() else waitForQuiet() } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_FREEZE) {
            asked = true
            if (app.access.service.value == null) Toast.makeText(this, R.string.freeze_again_no_access, Toast.LENGTH_LONG).show()
            scope.launch { freezeAll() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        if (watching) {
            installer.unregisterSessionCallback(sessions)
            unregisterReceiver(screen)
        }
        scope.cancel()
        if (awake.isHeld) awake.release()
        super.onDestroy()
    }

    private suspend fun freezeAll() = withContext(NonCancellable) { if (close { emptySet() }) asked = false }

    private fun moved() {
        failures = 0
        last = SystemClock.elapsedRealtime()
        waitForQuiet()
    }

    private fun waitForQuiet() {
        waiting?.cancel()
        if (power.isInteractive || app.access.service.value == null) {
            if (awake.isHeld) awake.release()
            return
        }
        waiting = scope.launch {
            while (true) {
                val left = Quiet.left(SystemClock.elapsedRealtime(), last, installer.allSessions.any { it.isActive })
                if (left == 0L) break
                // Never in one go: an installation can also end its activity without a notice.
                val step = left.coerceAtMost(Quiet.LIMIT)
                awake.acquire(step + STEPS_MS)
                delay(step)
            }
            // From here on, turning the screen on does not leave half of the apps free.
            val closed = withContext(NonCancellable) {
                // After some tries, a song that stops is better than apps that are free all night.
                close { playing() ?: if (failures >= FAILURES) emptySet() else null }
            }
            // Something happened while it closed, and that started another wait.
            ensureActive()
            failures = if (closed) 0 else failures + 1
            last = SystemClock.elapsedRealtime()
            waiting = null
            if (app.freezer.windowOpen.first() && failures <= FAILURES) {
                // Something still plays, or there was no answer. It gets the same time again.
                waitForQuiet()
            } else if (awake.isHeld) {
                awake.release()
            }
        }
    }

    /** Null when Android does not say which ones. Freezing would stop the music. */
    private suspend fun playing(): Set<String>? = withContext(Dispatchers.IO) {
        try {
            app.access.service.value?.inUse()?.filterValues { it == SkipReason.PLAYING.name }?.keys
        } catch (e: RemoteException) {
            Log.w(TAG, "No answer about the apps that play", e)
            null
        } catch (e: RuntimeException) {
            Log.w(TAG, "The service failed to find the apps that play", e)
            null
        }
    }

    /** False when it has to be tried again. */
    private suspend fun close(skip: suspend () -> Set<String>?): Boolean = try {
        val results = skip()?.let { app.freezer.closeWindow(it) }
        Log.i(TAG, if (results == null) "The window is still open, without an answer" else "Frozen again: $results")
        results != null
    } catch (e: IOException) {
        // Such as a full disk. The window is still open on it, so there is another try.
        Log.e(TAG, "The window could not be closed", e)
        false
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val freeze = PendingIntent.getForegroundService(this, 0, intent(this).setAction(ACTION_FREEZE), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_ac_unit)
            .setContentTitle(getString(R.string.window_title))
            .setContentText(getString(R.string.window_text))
            .setStyle(Notification.BigTextStyle().bigText(getString(R.string.window_text)))
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, getString(R.string.freeze_again), freeze).build())
            .setOngoing(true)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val TAG = "FrostnapUpdates"
        private const val CHANNEL = "window"
        private const val NOTIFICATION = 3
        private const val STEPS_MS = 60_000L
        private const val FAILURES = 3
        private const val ACTION_FREEZE = "io.github.apollodaniel.frostnap.FREEZE_AGAIN"

        private fun intent(context: Context) = Intent(context, UpdateService::class.java)

        /** How many windows are being opened. Until then the service has nothing to close, and has to stay. */
        private val opening = MutableStateFlow(0)

        fun start(context: Context) = send(context, intent(context))

        /** Runs [action], which opens the window, with the service already there. */
        suspend fun <T> whileOpening(context: Context, action: suspend () -> T): T {
            opening.update { it + 1 }
            try {
                (context.applicationContext as FrostnapApp).reminder.watchWindow()
                start(context)
                return action()
            } finally {
                opening.update { it - 1 }
            }
        }

        /** Closes the window at once. */
        fun freezeAgain(context: Context) = send(context, intent(context).setAction(ACTION_FREEZE))

        private fun send(context: Context, intent: Intent) {
            try {
                context.startForegroundService(intent)
            } catch (e: ForegroundServiceStartNotAllowedException) {
                Log.w(TAG, "The service has to wait until the app is opened", e)
            }
        }
    }
}
