package io.github.apollodaniel.frostnap.core.screen

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** What `dumpsys deviceidle` answered on each version of Android: awake, in Doze, and in a maintenance moment. */
class RealDozeTest {
    @Test
    fun `every version names the states the same way`() {
        val states = mapOf("active" to DozeState.ACTIVE, "forced" to DozeState.IDLE, "maintenance" to DozeState.IDLE_MAINTENANCE)
        for (version in 31..37) {
            for ((name, state) in states) {
                val report = javaClass.getResource("/deviceidle/android-$version-$name.txt")!!.readText()
                val answer = Regex("""\bmState=(\S+)""").find(report)!!.groupValues[1]
                assertEquals(state, DozeState.of(answer), "Android $version, $name")
            }
        }
    }
}
