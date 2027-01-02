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
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.apollodaniel.frostnap.FrostnapApp
import io.github.apollodaniel.frostnap.MainActivity
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.access.titleOf
import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.screen.PhoneUse
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.triggers.PowerWatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Watches the screen and runs [ScreenOff], and the charger and the battery for the profiles that wait for them. A scheduled
 * job would wait for Doze to end, and Android only tells about them to an app that is already running, so this has to be a
 * foreground service.
 */
class ScreenService : Service() {
    private enum class Event { OFF, ON, WOKE, STILL }

    private val app get() = application as FrostnapApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val events = Channel<Event>(Channel.UNLIMITED)
    private val power by lazy { getSystemService(PowerManager::class.java) }

    /** Without it, the phone could sleep between two steps. In Doze it has no effect, and by then the work is done. */
    private val awake by lazy { power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "frostnap:screen").apply { setReferenceCounted(false) } }

    private var watching = false
    private val stats by lazy { app.doze.watcher(this, scope) }

    /** The events that are not finished. All of this runs on the main thread. */
    private var pending = 0

    /** How many times Doze was asked for again since the screen turned off, and the wait for the next one. */
    private var tries = 0
    private var waiting: Job? = null

    /** When the connection was last lost, since the phone started. Null while there is one, and when there never was. */
    private var lostAt: Long? = null

    /** What the exceptions wait for. */
    private var uses: AutoCloseable? = null
    private var goingOn: Job? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    app.access.refresh()
                    send(Event.OFF)
                }

                Intent.ACTION_SCREEN_ON -> {
                    app.access.refresh()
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
            NotificationChannel(CHANNEL, getString(R.string.channel_service), NotificationManager.IMPORTANCE_LOW)
        )
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION, notification(app.access.state.value, null), type)
        } catch (e: ForegroundServiceStartNotAllowedException) {
            // Android closed the app, started the service again and now refuses it. It starts when the app is opened.
            Log.w(TAG, "Android did not let the service start again", e)
            return stopSelf()
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        watching = true
        uses = UseReader(this).watch(::onUseChanged)
        stats.start()
        app.access.refresh()

        scope.launch { for (event in events) run(event) }
        // What the screen did before the connection was not handled yet.
        scope.launch {
            var connected = false
            app.access.service.collect {
                if (it != null) {
                    lostAt = null
                    send(if (power.isInteractive) Event.ON else Event.OFF)
                } else if (connected) {
                    lostAt = SystemClock.elapsedRealtime()
                    if (pending == 0) stayAwakeForAccess()
                }
                connected = it != null
            }
        }
        // While the apps were being updated, nothing was done about the screen.
        scope.launch {
            app.freezer.windowOpen.drop(1).collect { open ->
                if (open || power.isInteractive) return@collect
                awake.acquire(STEPS_MS)
                // The screen may be turning off right now, and until all of Android knows it, Doze does not last.
                delay(SETTLE_MS)
                if (!power.isInteractive) send(Event.OFF)
            }
        }
        scope.launch {
            combine(app.access.state, app.settings.settings, ::notification).collect {
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION, it)
            }
        }
        scope.launch {
            app.settings.settings.map { it.watchesPower }.distinctUntilChanged().collectLatest { watches ->
                if (watches) PowerWatch(app, app.powerTriggers).run() else app.powerTriggers.forget()
            }
        }
        scope.launch {
            // Also until everything that was turned off is back, if the access in use can do it.
            combine(app.settings.settings, app.switches.pending) { settings, pending ->
                settings.needsService || (pending && settings.changesSystem)
            }.first { !it }
            // Here too, because stopping ends the other one.
            app.powerTriggers.forget()
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        if (watching) {
            unregisterReceiver(receiver)
            stats.stop()
        }
        uses?.close()
        scope.cancel()
        if (awake.isHeld) awake.release()
        super.onDestroy()
    }

    /** Between two songs, or from the ringing to the call, there is a moment of nothing. That is not the end. */
    private fun onUseChanged() {
        goingOn?.cancel()
        if (!app.screenOff.isHeld) return
        goingOn = scope.launch {
            awake.acquire(STEPS_MS)
            if (!app.screenOff.canGoOn()) {
                // Android says that the charger is gone a moment before the battery does.
                delay(SETTLE_MS)
                if (!app.screenOff.canGoOn()) {
                    rest()
                    return@launch
                }
            }
            delay(PAUSE_MS)
            if (app.screenOff.isHeld) send(Event.OFF)
        }
    }

    private fun send(event: Event) {
        // From here on, so that the phone does not sleep before the event is handled.
        awake.acquire(STEPS_MS)
        if (event != Event.WOKE) waiting?.cancel()
        pending++
        events.trySend(event)
    }

    private suspend fun run(event: Event) {
        try {
            when (event) {
                Event.OFF -> {
                    awake.acquire(app.settings.settings.first().screenOffDelay * 1_000L + STEPS_MS)
                    if (app.screenOff.turnedOff()) tryLater()
                }

                Event.ON -> {
                    tries = 0
                    if (power.isInteractive) app.screenOff.turnedOn()
                }

                Event.WOKE -> if (app.screenOff.woke()) tryLater()

                Event.STILL -> if (app.screenOff.again()) tryLater()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Such as a full disk. The next event has to find the service alive.
            Log.e(TAG, "Could not finish $event", e)
        } finally {
            pending--
            rest()
        }
    }

    /**
     * Lets the phone sleep, unless the access was lost a moment ago with something left to do. Shizuku may be starting again by
     * itself, and it cannot while the phone sleeps. Where it is not running at all, there is nothing to wait for.
     */
    private fun rest() {
        if (pending == 0 && !stayAwakeForAccess() && awake.isHeld) awake.release()
    }

    private fun stayAwakeForAccess(): Boolean {
        val left = lostAt?.let { it + ACCESS_MS - SystemClock.elapsedRealtime() } ?: 0
        val stays = left > 0 && app.screenOff.waitsForAccess
        if (stays) awake.acquire(left)
        return stays
    }

    /**
     * A phone that is being carried leaves Doze all the time, so each wait is longer, and there is a last one. Nothing
     * keeps the phone awake during the wait, and while it sleeps the wait does not go on: there is no hurry.
     */
    private fun tryLater() {
        val minutes = WAITS_MINUTES.getOrNull(tries++) ?: return
        waiting?.cancel()
        waiting = scope.launch {
            delay(minutes * 60_000L)
            waiting = null
            send(Event.STILL)
        }
    }

    /** The [settings] are null until they are read. */
    private fun notification(state: AccessState, settings: Settings?): Notification {
        val ready = state is AccessState.Ready || state == AccessState.Connecting
        val waiting = when {
            settings == null -> R.string.waiting_title
            !settings.watchesPower -> R.string.waiting_screen_title
            !settings.watchesScreen -> R.string.waiting_power_title
            else -> R.string.waiting_both_title
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_ac_unit)
            .setContentTitle(getString(if (ready) waiting else titleOf(settings?.access ?: AccessKind.SHIZUKU, state)))
            .setContentText(getString(if (ready) R.string.waiting_text else R.string.waiting_no_access_text))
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
        private const val SETTLE_MS = 2_000L
        private const val ACCESS_MS = 35_000L
        private const val PAUSE_MS = 10_000L
        private val WAITS_MINUTES = listOf(1, 5, 15, 30, 30)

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
    private val uses = UseReader(context)

    override fun isScreenOn(): Boolean = context.getSystemService(PowerManager::class.java).isInteractive

    override fun isCharging(): Boolean {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        return battery != null && battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    }

    override fun use(): PhoneUse = uses.read(isCharging())
}
