package io.github.apollodaniel.frostnap.e2e.profiles

import android.content.pm.ApplicationInfo
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Output
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A profile with many apps, timed from the tap until Android says that the last one is frozen. */
class CrowdTest : E2eTest() {
    override val limitMinutes get() = 15L

    private val packages = InstrumentationRegistry.getInstrumentation().context.packageManager

    @Test
    fun thirtyApps_freezeInTwoSeconds() {
        val times = freezeAndUnfreeze(30, rounds = 5).sorted()
        assertTrue("The median of $times ms is too long", times[times.size / 2] <= 2_000)
    }

    @Test
    fun twoHundredApps_freezeAtOnce() {
        freezeAndUnfreeze(200, rounds = 1)
    }

    /** How long each round took to freeze all of them. */
    private fun freezeAndUnfreeze(size: Int, rounds: Int): List<Long> {
        val apps = Sleeper.crowd(size)
        Sleeper.installAll(apps)
        Frostnap.clearData()
        Frostnap.openConnected()
        create(apps)
        return List(rounds) {
            val start = SystemClock.elapsedRealtime()
            Frostnap.tap("freezeProfile_$NAME")
            Device.waitUntil("$size apps to be frozen") { frozen(apps) == size }
            val time = SystemClock.elapsedRealtime() - start
            Output.note("crowd.txt", "$size apps frozen in $time ms")
            Frostnap.tap("unfreezeProfile_$NAME")
            Frostnap.find("freezeProfile_$NAME")
            assertEquals("Still frozen", 0, frozen(apps))
            time
        }
    }

    private fun create(apps: List<Sleeper>) {
        Frostnap.tap("newProfile")
        Frostnap.type("profileName", NAME)
        Frostnap.search("Sleeper")
        apps.forEach { Frostnap.tap("choose_${it.name}") }
        Frostnap.tap("saveProfile")
        Device.waitUntil("${apps.size} apps in the profile") { Frostnap.textOf("profileState_$NAME") == "${apps.size} apps" }
    }

    private fun frozen(apps: List<Sleeper>): Int =
        apps.count { packages.getApplicationInfo(it.name, 0).flags and ApplicationInfo.FLAG_SUSPENDED != 0 }

    companion object {
        private const val NAME = "Crowd"

        /** Other tests look for "Sleeper 1", and would find these too. */
        @AfterClass
        @JvmStatic
        fun remove() = Sleeper.removeCrowd()
    }
}
