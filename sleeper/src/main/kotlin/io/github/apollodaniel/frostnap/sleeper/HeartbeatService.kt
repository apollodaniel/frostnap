package io.github.apollodaniel.frostnap.sleeper

import android.app.Service
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log

/** Says every second that it is alive. Android starts it again when only its process is killed. */
class HeartbeatService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var track: AudioTrack? = null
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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY.also {
        if (intent?.getBooleanExtra("play", false) == true && track == null) track = hum()
    }

    override fun onDestroy() {
        handler.removeCallbacks(beat)
        track?.release()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** One second of a quiet tone, over and over, as an app that plays music. */
    private fun hum(): AudioTrack {
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        return AudioTrack(attributes, format, RATE * 2, AudioTrack.MODE_STATIC, AudioManager.AUDIO_SESSION_ID_GENERATE).apply {
            write(ShortArray(RATE) { (it % 64 * 10).toShort() }, 0, RATE)
            setLoopPoints(0, RATE, -1)
            play()
        }
    }

    private companion object {
        const val RATE = 8_000
    }
}
