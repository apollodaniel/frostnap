package io.github.apollodaniel.frostnap.triggers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.apollodaniel.frostnap.core.triggers.PowerReading
import java.io.IOException
import kotlinx.coroutines.channels.Channel

/** Hands each change of the charger and the battery to [PowerTriggers], one at a time. */
class PowerWatch(private val context: Context, private val triggers: PowerTriggers) {
    /** One for each reading that is not finished. Without it, the phone could sleep before the apps are frozen. */
    private val awake = context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "frostnap:power")

    /** Until it is cancelled. */
    suspend fun run() {
        val readings = Channel<PowerReading>(Channel.UNLIMITED)
        val receiver = object : BroadcastReceiver() {
            private var last: PowerReading? = null

            override fun onReceive(context: Context, intent: Intent) {
                // Android also sends it when only the temperature or the voltage changes.
                val now = readingOf(intent)?.takeIf { it != last } ?: return
                last = now
                awake.acquire(LIMIT_MS)
                readings.trySend(now)
            }
        }
        // It has the charger too, so there is no need for the notices of connected and disconnected.
        // Exported, because Android 12 and 13 do not say who sends this one, and would keep it from a receiver that is not.
        // Only Android may send it.
        ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_EXPORTED)
        try {
            for (reading in readings) handle(reading)
        } finally {
            context.unregisterReceiver(receiver)
        }
    }

    private suspend fun handle(reading: PowerReading) {
        try {
            triggers.read(reading)
        } catch (e: IOException) {
            // Such as a full disk. The next change has to find the service alive.
            Log.e("FrostnapPower", "Could not handle $reading", e)
        } finally {
            awake.release()
        }
    }

    private fun readingOf(intent: Intent): PowerReading? {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 0)
        if (level < 0 || scale <= 0) return null
        return PowerReading(charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0, level = level * 100 / scale)
    }

    private companion object {
        const val LIMIT_MS = 60_000L
    }
}
