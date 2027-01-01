package io.github.apollodaniel.frostnap.screen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import io.github.apollodaniel.frostnap.core.screen.PhoneUse

/** Calls, music and the shared connection, as Android tells them to any app, without a permission. */
class UseReader(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)

    fun read(charging: Boolean) = PhoneUse(
        inCall = audio.mode != AudioManager.MODE_NORMAL,
        // Only the ones that are playing are here. The sounds of the system and of notifications end by themselves.
        playing = audio.activePlaybackConfigurations.any { it.audioAttributes.usage in MUSIC },
        sharing = isSharing(),
        charging = charging
    )

    /** Calls [onChange] on the main thread, each time that the answer of [read] may be another one, until it is closed. */
    fun watch(onChange: () -> Unit): AutoCloseable {
        val mode = AudioManager.OnModeChangedListener { onChange() }
        val players = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>?) = onChange()
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = onChange()
        }
        val filter = IntentFilter(SHARING).apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        audio.addOnModeChangedListener(context.mainExecutor, mode)
        audio.registerAudioPlaybackCallback(players, Handler(Looper.getMainLooper()))
        // The one about sharing comes from another process of Android, which only reaches an exported receiver. All of them
        // are protected, so no app can send them.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        return AutoCloseable {
            audio.removeOnModeChangedListener(mode)
            audio.unregisterAudioPlaybackCallback(players)
            context.unregisterReceiver(receiver)
        }
    }

    /** Android keeps the last of these notices for whoever asks. Before the first one, nothing was shared. */
    private fun isSharing(): Boolean {
        val last = ContextCompat.registerReceiver(context, null, IntentFilter(SHARING), ContextCompat.RECEIVER_NOT_EXPORTED)
        return !last?.getStringArrayListExtra(SHARED).isNullOrEmpty()
    }

    private companion object {
        /** `TetheringManager.ACTION_TETHER_STATE_CHANGED` and `EXTRA_ACTIVE_TETHER`. The names are not public, but the notice is. */
        const val SHARING = "android.net.conn.TETHER_STATE_CHANGED"
        const val SHARED = "tetherArray"
        val MUSIC = setOf(AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_GAME)
    }
}
