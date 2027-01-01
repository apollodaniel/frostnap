package io.github.apollodaniel.frostnap.e2e.freeze

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import io.github.apollodaniel.frostnap.e2e.support.AsShell
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Output
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What Android does with many apps in one call, without Frostnap in between. A profile relies on every answer here. */
class CrowdProbeTest : E2eTest() {
    override val limitMinutes get() = 12L

    private val packages: PackageManager = InstrumentationRegistry.getInstrumentation().context.packageManager

    @Test
    fun oneCall_30Apps() = oneCall(30)

    @Test
    fun oneCall_200Apps() = oneCall(200)

    private fun oneCall(size: Int) {
        val names = install(size)
        repeat(6) { round ->
            val frozen = if (round % 2 == 0) AsShell.freeze(names) else AsShell.freezeThenClose(names)
            check(names, frozen, suspended = true)
            val free = AsShell.unsuspend(names)
            check(names, free, suspended = false)
            note("$size apps, round $round: freeze ${frozen.ms}, unsuspend ${free.ms}")
        }
    }

    /** The call of the system continues with the others, and names the ones it refused. */
    @Test
    fun oneCall_withAppsThatCannotBeSuspended() {
        val names = install(5)
        val launcher = Device.run("cmd package resolve-activity --brief -a $MAIN -c $HOME").trim().lines().last().substringBefore("/")
        val exempt = Sleeper(1).apply { reset() }
        val hasExemption = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        if (hasExemption) exempt.setExempt(true)

        val answer = AsShell.suspend(listOf(names[0], MISSING, names[1], launcher, exempt.name, ANDROID) + names.drop(2))
        note("With $MISSING, $launcher, $ANDROID and the exempt ${exempt.name}: refused ${answer.refused}, error ${answer.error}")
        val frozen = suspended(names + exempt.name)
        exempt.reset()
        assertNull(answer.error, answer.error)
        assertEquals(setOfNotNull(MISSING, launcher, ANDROID, exempt.name.takeIf { hasExemption }), answer.refused)
        assertEquals("Suspended", names.toSet() + setOfNotNull(exempt.name.takeIf { !hasExemption }), frozen)

        val free = AsShell.unsuspend(listOf(names[0], MISSING) + names.drop(1))
        note("Unsuspend with $MISSING: refused ${free.refused}, error ${free.error}")
        assertEquals("Suspended", emptySet<String>(), suspended(names))
    }

    /** Suspending first and closing only what runs is much faster with many apps, and ends the same way. */
    @Test
    fun suspendedFirst_staysClosed() {
        val awake = (1..3).map { Sleeper(it).apply { reset() } }
        val names = install(30) + awake.map { it.name }
        try {
            awake.forEach { it.wake() }
            val answer = AsShell.freezeThenClose(names)
            note("30 apps and 3 that run: $answer")
            check(names, answer, suspended = true)
            SystemClock.sleep(5_000)
            assertEquals("Running", emptyList<String>(), awake.filter { it.isRunning() }.map { it.name })
        } finally {
            AsShell.unsuspend(names)
            awake.forEach { it.reset() }
        }
    }

    /** What the commands of the shell answer. */
    @Test
    fun shellCommand_takesSeveral() {
        val names = install(5)
        val start = SystemClock.elapsedRealtime()
        val all = Device.run("pm suspend --user 0 ${names.joinToString(" ")}")
        note("pm suspend with 5, in ${SystemClock.elapsedRealtime() - start} ms:\n$all")
        val first = suspended(names)
        note("pm unsuspend:\n" + Device.run("pm unsuspend --user 0 ${names.joinToString(" ")}"))
        val second = suspended(names)
        note("pm suspend with one that is missing:\n" + Device.run("pm suspend --user 0 ${names[0]} $MISSING ${names[1]} ${names[2]}"))
        note("Suspended after it: ${suspended(names)}")
        assertEquals(names.toSet(), first)
        assertEquals(emptySet<String>(), second)
    }

    private fun install(size: Int): List<String> {
        val start = SystemClock.elapsedRealtime()
        val crowd = Sleeper.crowd(size)
        Sleeper.installAll(crowd)
        note("$size apps installed in ${SystemClock.elapsedRealtime() - start} ms")
        return crowd.map { it.name }
    }

    private fun check(names: List<String>, answer: AsShell.Answer, suspended: Boolean) {
        assertNull(answer.error, answer.error)
        assertEquals("Refused", emptySet<String>(), answer.refused)
        assertEquals("Suspended", if (suspended) names.toSet() else emptySet(), suspended(names))
    }

    private fun suspended(names: List<String>): Set<String> =
        names.filter { packages.getApplicationInfo(it, 0).flags and ApplicationInfo.FLAG_SUSPENDED != 0 }.toSet()

    private fun note(text: String) = Output.note("crowd.txt", "[${Build.VERSION.SDK_INT}] $text")

    companion object {
        private const val MISSING = "com.example.missing"
        private const val ANDROID = "android"
        private const val MAIN = "android.intent.action.MAIN"
        private const val HOME = "android.intent.category.HOME"

        /** Other tests look for "Sleeper 1", and would find these too. */
        @AfterClass
        @JvmStatic
        fun remove() = Sleeper.removeCrowd()
    }
}
