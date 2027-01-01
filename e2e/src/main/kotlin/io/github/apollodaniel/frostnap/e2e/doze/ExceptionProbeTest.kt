package io.github.apollodaniel.frostnap.e2e.doze

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import io.github.apollodaniel.frostnap.e2e.support.Calls
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Hotspot
import io.github.apollodaniel.frostnap.e2e.support.Output
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Before
import org.junit.Test

/** What a normal app, without any permission, hears about calls, audio and the hotspot, with the screen off. */
class ExceptionProbeTest : E2eTest() {
    private val context = InstrumentationRegistry.getInstrumentation().context
    private val audio = context.getSystemService(AudioManager::class.java)
    private val app = Sleeper(1)
    private val notices = CopyOnWriteArrayList<String>()

    @Before
    fun prepare() {
        Doze.reset()
        Calls.end()
        app.reset()
    }

    @After
    fun reset() {
        Calls.end()
        Doze.reset()
        app.reset()
    }

    @Test
    fun call() {
        val listener = AudioManager.OnModeChangedListener { notices += "mode $it" }
        audio.addOnModeChangedListener(context.mainExecutor, listener)
        try {
            Calls.start()
            screenOff()
            note("in a call, mode ${audio.mode}, screen on ${Doze.read("screen")}, told $notices")
            waitForNotice("mode ${AudioManager.MODE_IN_CALL}")
            Calls.end()
            waitForNotice("mode ${AudioManager.MODE_NORMAL}")
            note("after the call, mode ${audio.mode}, screen on ${Doze.read("screen")}, told $notices")
        } finally {
            audio.removeOnModeChangedListener(listener)
        }
    }

    @Test
    fun audio() {
        val callback = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
                notices += "usages ${usages(configs)}"
            }
        }
        audio.registerAudioPlaybackCallback(callback, Handler(Looper.getMainLooper()))
        try {
            note("before it plays ${usages(audio.activePlaybackConfigurations)}")
            app.play()
            screenOff()
            note("playing ${audio.activePlaybackConfigurations}, told $notices")
            waitForNotice("usages [1]")
            app.forceStop()
            waitForNotice("usages []")
            note("after it ${usages(audio.activePlaybackConfigurations)}, told $notices")
        } finally {
            audio.unregisterAudioPlaybackCallback(callback)
        }
    }

    @Test
    fun hotspot() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                notices += "shared ${intent.getStringArrayListExtra("tetherArray").orEmpty().size}"
            }
        }
        // The notice does not come from the main process of Android, and a receiver that is not exported never hears it.
        val first = context.registerReceiver(receiver, IntentFilter("android.net.conn.TETHER_STATE_CHANGED"), Context.RECEIVER_EXPORTED)
        try {
            note(
                "before the hotspot, kept notice: ${first?.extras?.let {
                    it.size()
                    "$it"
                }}"
            )
            Hotspot.start()
            screenOff()
            val kept = context.registerReceiver(null, IntentFilter("android.net.conn.TETHER_STATE_CHANGED"))
            note(
                "hotspot on, kept notice: ${kept?.extras?.let {
                    it.size()
                    "$it"
                }}, told $notices"
            )
            waitForNotice("shared 1")
            Hotspot.stop()
            waitForNotice("shared 0")
            note("hotspot off, told $notices")
        } finally {
            context.unregisterReceiver(receiver)
            Hotspot.stop()
        }
    }

    private fun screenOff() {
        Doze.screenOff()
        Device.waitUntil("the screen to turn off") { Doze.read("screen") == "false" }
        SystemClock.sleep(1_000)
    }

    /** The last one, because the same notice can come before. */
    private fun waitForNotice(text: String) = Device.waitUntil("the notice $text, and not $notices") { notices.lastOrNull() == text }

    private fun usages(configs: List<AudioPlaybackConfiguration>) = configs.map { it.audioAttributes.usage }

    private fun note(text: String) = Output.note("exceptions.txt", "[${Build.VERSION.SDK_INT}] $text")
}
