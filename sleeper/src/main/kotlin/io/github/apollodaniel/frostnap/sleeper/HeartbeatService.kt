package io.github.apollodaniel.frostnap.sleeper

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log

/** Says every second that it is alive. Android starts it again when only its process is killed. */
class HeartbeatService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val beat = object : Runnable {
        override fun run() {
            Log.i("Sleeper", "alive $packageName")
            handler.postDelayed(this, 1_000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        handler.post(beat)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() = handler.removeCallbacks(beat)

    override fun onBind(intent: Intent?): IBinder? = null
}
