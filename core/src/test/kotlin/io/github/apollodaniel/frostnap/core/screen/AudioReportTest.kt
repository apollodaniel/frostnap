package io.github.apollodaniel.frostnap.core.screen

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AudioReportTest {
    /** What each version of Android answered while only one app played. */
    @Test
    fun `only the app that is playing counts`() {
        val playing = mapOf(31 to 10145, 32 to 10149, 33 to 10174, 34 to 10192, 35 to 10209, 36 to 10216, 37 to 10234)
        for ((version, user) in playing) {
            val report = javaClass.getResource("/audio/android-$version.txt")!!.readText()
            assertEquals(setOf(user), AudioReport.playing(report), "Android $version")
        }
    }

    @Test
    fun `a report without players has nobody`() {
        assertEquals(emptySet<Int>(), AudioReport.playing(""))
        assertEquals(emptySet<Int>(), AudioReport.playing("Can't find service: audio"))
    }
}
