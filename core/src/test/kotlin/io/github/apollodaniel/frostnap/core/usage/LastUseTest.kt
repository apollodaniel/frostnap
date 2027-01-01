package io.github.apollodaniel.frostnap.core.usage

import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.AppState
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.freeze.Protection
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LastUseTest {
    private val zone = ZoneId.of("America/Sao_Paulo")

    private fun time(month: Int, day: Int, hour: Int = 12) =
        LocalDateTime.of(2026, month, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private val now = time(month = 6, day = 30, hour = 1)

    private fun lastUse(installed: Long, used: Long = 0, since: Long = time(1, 1)) = lastUseOf(installed, used, since, now, zone)

    @Test
    fun `the days are those of the calendar`() {
        assertEquals(LastUse.Ago(0), lastUse(time(1, 1), used = time(6, 30, hour = 0)))
        assertEquals(LastUse.Ago(1), lastUse(time(1, 1), used = time(6, 29, hour = 23)))
        assertEquals(LastUse.Ago(30), lastUse(time(1, 1), used = time(5, 31)))
    }

    @Test
    fun `an app that was never used counts from its installation`() {
        assertEquals(LastUse.Never(20), lastUse(installed = time(6, 10)))
    }

    @Test
    fun `an app older than what Android remembers counts from there`() {
        assertEquals(LastUse.Before(5), lastUse(installed = time(1, 1), since = time(6, 25)))
    }

    @Test
    fun `a clock that went back does not give days below zero`() {
        assertEquals(LastUse.Ago(0), lastUse(time(1, 1), used = time(7, 20)))
    }

    private fun app(name: String, state: AppState = AppState.Free, system: Boolean = false) = AppItem(name, name.uppercase(), system, state)

    @Test
    fun `suggests what was not used for 30 days, the longest first`() {
        val apps = listOf("a", "b", "c", "d", "e").map { app(it) }
        val uses = mapOf("a" to LastUse.Ago(30), "b" to LastUse.Ago(29), "c" to LastUse.Never(90), "d" to LastUse.Before(90))
        assertEquals(listOf("c", "d", "a"), apps.rarelyUsed(uses).map { it.name })
    }

    @Test
    fun `never suggests an app that is protected, frozen, or of the system`() {
        val apps = Protection.entries.map { app("$it", AppState.Protected(it)) } + listOf(
            app("system", system = true),
            app("frozen", AppState.Frozen(FreezeMode.SUSPEND, 0)),
            app("elsewhere", AppState.FrozenElsewhere)
        )
        assertEquals(emptyList<AppItem>(), apps.rarelyUsed(apps.associate { it.name to LastUse.Never(400) }))
    }

    @Test
    fun `a phone with little history suggests nothing`() {
        val apps = listOf(app("a"), app("b"))
        assertEquals(emptyList<AppItem>(), apps.rarelyUsed(mapOf("a" to LastUse.Before(3), "b" to LastUse.Never(3))))
    }

    @Test
    fun `the suggestions are few`() {
        val apps = (1..50).map { app("app$it") }
        assertEquals(10, apps.rarelyUsed(apps.associate { it.name to LastUse.Ago(100) }).size)
    }
}
