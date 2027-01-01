package io.github.apollodaniel.frostnap.e2e.doze

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.AsShell
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Output
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** How the ADB user finds the app that is open, and the one that plays audio, also after the screen turns off. */
class InUseProbeTest : E2eTest() {
    private val app = Sleeper(1)

    @Before
    fun prepare() {
        Doze.reset()
        app.reset()
    }

    @After
    fun reset() {
        Doze.reset()
        app.reset()
    }

    @Test
    fun openApp() {
        app.wake()
        look("open")
        assertTrue("Not found", "task visible=true top=${app.name}/" in AsShell.inUse())

        Doze.screenOff()
        Device.waitUntil("the screen to turn off") { Doze.read("screen") == "false" }
        SystemClock.sleep(2_000)
        look("open, screen off")
        Doze.screenOn()
        SystemClock.sleep(1_000)

        Device.ui.pressHome()
        SystemClock.sleep(2_000)
        look("home")
    }

    @Test
    fun audio() {
        val attributes = AudioAttributes.Builder().setUsage(
            AudioAttributes.USAGE_MEDIA
        ).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        val track = AudioTrack(attributes, format, RATE * 2, AudioTrack.MODE_STATIC, 0)
        track.write(ShortArray(RATE) { (it % 64 * 100).toShort() }, 0, RATE)
        track.setLoopPoints(0, RATE, -1)
        try {
            players("before it plays")
            track.play()
            SystemClock.sleep(1_000)
            players("playing")
            assertTrue("Not found", isPlaying())
            Doze.screenOff()
            SystemClock.sleep(2_000)
            players("playing, screen off")
            assertTrue("Not found with the screen off", isPlaying())
            track.pause()
            SystemClock.sleep(1_000)
            players("paused")
            assertFalse("Still playing", isPlaying())
        } finally {
            track.release()
        }
    }

    /** The report has the app on every version. The call hides it from the ADB user on Android 12 and 12L. */
    private fun isPlaying() = Device.run("dumpsys audio").lines()
        .any { "AudioPlaybackConfiguration" in it && "u/pid:${Process.myUid()}/${Process.myPid()} state:started" in it }

    private fun look(state: String) {
        val report = Device.run("dumpsys activity activities").lines().map {
            it.trim()
        }.filter { line -> RESUMED.any { it in line } }.distinct()
        note("$state, calls:\n${AsShell.inUse()}\n$state, dumpsys activity activities:\n${report.joinToString("\n")}")
    }

    private fun players(state: String) {
        val report = Device.run("dumpsys audio").lines().map { it.trim() }.filter { "AudioPlaybackConfiguration" in it }
        val sessions = Device.run("dumpsys media_session").lines().map { it.trim() }.filter {
            "state=PlaybackState" in it ||
                "Audio playback" in it
        }
        note(
            "$state, uid ${Process.myUid()}, calls:\n${AsShell.inUse()}\n$state, dumpsys audio:\n${report.joinToString(
                "\n"
            )}\nmedia_session: $sessions"
        )
    }

    private fun note(text: String) = Output.note("in-use.txt", "[${Build.VERSION.SDK_INT}] $text")

    private companion object {
        const val RATE = 8_000
        val RESUMED = listOf("ResumedActivity", "mFocusedApp", "mLastPausedActivity", "topRunningActivity")
    }
}
