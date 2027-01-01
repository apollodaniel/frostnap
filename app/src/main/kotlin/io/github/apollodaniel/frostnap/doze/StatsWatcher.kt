package io.github.apollodaniel.frostnap.doze

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import android.os.RemoteException
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import io.github.apollodaniel.frostnap.core.doze.DozeStats
import io.github.apollodaniel.frostnap.core.screen.DozeState
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.storage.jsonStore
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The totals of the last days, in a file of its own. */
class StatsStore(file: File) {
    private val store: DataStore<DozeStats> = jsonStore(file, DozeStats(), DozeStats.serializer())

    val stats: Flow<DozeStats> = store.data

    suspend fun update(change: (DozeStats) -> DozeStats) {
        store.updateData { change(it) }
    }
}

/**
 * Measures Doze by what Android tells to every app, also when Frostnap did not ask for it. It lives as long as the service that
 * watches the screen. The time of each event is read when it comes, and it may be written later.
 */
class StatsWatcher(
    private val context: Context,
    private val scope: CoroutineScope,
    private val store: StatsStore,
    private val service: StateFlow<IPrivilegedService?>
) {
    private data class Event(val action: String?, val at: Long, val day: LocalDate, val level: Int?, val idle: Boolean)

    private val power = context.getSystemService(PowerManager::class.java)
    private val events = Channel<Event>(Channel.UNLIMITED)
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = send(intent.action)
    }

    fun start() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        send(if (power.isInteractive) null else Intent.ACTION_SCREEN_OFF)
        scope.launch {
            for (event in events) {
                try {
                    write(event)
                } catch (e: IOException) {
                    Log.w(TAG, "The statistics could not be written", e)
                }
            }
        }
    }

    fun stop() = context.unregisterReceiver(receiver)

    private fun send(action: String?) {
        val day = DozeStats.dayOf(System.currentTimeMillis(), ZoneId.systemDefault())
        events.trySend(Event(action, SystemClock.elapsedRealtime(), day, level(), power.isDeviceIdleMode))
    }

    private suspend fun write(event: Event) = when (event.action) {
        Intent.ACTION_SCREEN_OFF -> store.update { stats ->
            stats.turnedOff(event.at, event.level, event.day).change { if (event.idle) it.enterDoze(event.at) else it }
        }

        Intent.ACTION_SCREEN_ON -> store.update { stats ->
            stats.change { it.at(event.at, event.level).leaveDoze(event.at, toWindow = false) }.close(event.day)
        }

        Intent.ACTION_POWER_CONNECTED -> store.update { stats -> stats.change { it.at(event.at, null) } }

        PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED -> {
            // Android says the same when Doze ends and when it only makes a pause.
            val window = !event.idle && !power.isInteractive && state() == DozeState.IDLE_MAINTENANCE
            store.update { stats ->
                stats.change {
                    val now = it.at(event.at, event.level)
                    if (event.idle) now.enterDoze(event.at) else now.leaveDoze(event.at, window)
                }
            }
        }

        // The service starts with the screen on. What was open before it ended when nobody was there to see.
        else -> store.update { it.close(event.day) }
    }

    private suspend fun state(): DozeState? = withContext(Dispatchers.IO) {
        try {
            service.value?.dozeState()?.let { DozeState.of(it) }
        } catch (e: RemoteException) {
            Log.w(TAG, "No answer about the state of Doze", e)
            null
        } catch (e: RuntimeException) {
            Log.w(TAG, "The service failed to read Doze", e)
            null
        }
    }

    /** In percent. Null with the charger connected, because then it does not tell what was used. */
    private fun level(): Int? {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        return if (battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0 || level < 0 || scale <= 0) null else level * 100 / scale
    }

    private companion object {
        const val TAG = "FrostnapDoze"
    }
}
