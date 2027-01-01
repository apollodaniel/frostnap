package io.github.apollodaniel.frostnap.core.screen

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AudioReportTest {
    /** What Android 12 and 12L answered while only one app played. */
    @Test
    fun `only the app that is playing counts`() {
        val playing = mapOf(31 to 10145, 32 to 10149)
        for ((version, user) in playing) {
            val report = javaClass.getResource("/audio/android-$version.txt")!!.readText()
            assertEquals(setOf(user), AudioReport.playing(report), "Android $version")
        }
    }

    @Test
    fun `a report that was cut does not mean that nobody plays`() {
        assertNull(AudioReport.playing(""))
        assertNull(AudioReport.playing("*** SERVICE 'audio' DUMP TIMEOUT (5000ms) EXPIRED ***"))
        assertEquals(emptySet<Int>(), AudioReport.playing("PlaybackActivityMonitor dump time: 10:35:48 PM\n\n  players:\n"))
    }
}
