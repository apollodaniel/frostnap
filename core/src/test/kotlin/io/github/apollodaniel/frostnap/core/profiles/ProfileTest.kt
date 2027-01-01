package io.github.apollodaniel.frostnap.core.profiles

import io.github.apollodaniel.frostnap.core.backup.MAX_TEXT
import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.AppState
import io.github.apollodaniel.frostnap.core.freeze.Before
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.freeze.FreezeRecord
import io.github.apollodaniel.frostnap.core.freeze.FrozenApp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ProfileTest {
    private val work = Profile("1", "Work", ProfileColor.GREEN, FreezeMode.DISABLE, setOf("mail", "chat"))
    private val games = Profile("2", "Games", apps = setOf("chat", "game"))
    private val both = listOf(work, games)

    private fun frozen(byHand: Boolean = false) = FrozenApp(FreezeMode.SUSPEND, 0, Before(0, 0), byHand)

    @Test
    fun `a profile takes the place of the one with the same identifier`() {
        val renamed = work.copy(name = "Office")
        assertEquals(listOf(renamed, games), emptyList<Profile>().with(work).with(games).with(renamed))
    }

    @Test
    fun `a copy keeps every choice under a free name`() {
        val night = work.copy(onScreenOff = true, untilScreenOn = true, belowBattery = 20)
        assertEquals(night.copy(id = "3", name = "Work 2"), night.duplicate("3", setOf("Work", "Games")))
        assertEquals("Work 4", night.duplicate("3", setOf("Work", "Work 2", "Work 3")).name)
    }

    @Test
    fun `a copy of a copy counts on`() {
        assertEquals("Work 3", work.copy(name = "Work 2").duplicate("3", setOf("Work", "Work 2")).name)
        assertEquals("Trip 2030 2", work.copy(name = "Trip 2030").duplicate("3", setOf("Trip 2030")).name)
        assertEquals("2 2", work.copy(name = "2").duplicate("3", setOf("2")).name)
    }

    @Test
    fun `the name of a copy is never too long for a backup`() {
        val long = "a".repeat(MAX_TEXT)
        assertEquals("a".repeat(MAX_TEXT - 2) + " 2", work.copy(name = long).duplicate("3", setOf(long)).name)
    }

    @Test
    fun `an app stays frozen while another active profile asks for it`() {
        val apps = mapOf("mail" to frozen(), "chat" to frozen(), "game" to frozen())
        assertEquals(setOf("mail"), FreezeRecord(apps = apps, active = setOf("1", "2")).heldOnlyBy(work, both))
        assertEquals(setOf("mail", "chat"), FreezeRecord(apps = apps, active = setOf("1")).heldOnlyBy(work, both))
    }

    @Test
    fun `an app frozen by hand, or not frozen, is not held by a profile`() {
        val record = FreezeRecord(apps = mapOf("mail" to frozen(byHand = true)), active = setOf("1"))
        assertEquals(emptySet<String>(), record.heldOnlyBy(work, both))
    }

    @Test
    fun `only the apps that were asked for are looked at`() {
        val record = FreezeRecord(apps = mapOf("mail" to frozen(), "chat" to frozen()), active = setOf("1"))
        assertEquals(setOf("chat"), record.heldOnlyBy(work, both, setOf("chat", "game")))
    }

    @Test
    fun `the screens see the installed apps in order, and how many are frozen`() {
        val apps = listOf(
            AppItem("mail", "mail", false, AppState.Frozen(FreezeMode.SUSPEND, 0)),
            AppItem("chat", "Chat", false, AppState.FrozenElsewhere),
            AppItem("other", "Other", false, AppState.Free)
        )
        val (first, second) = both.items(FreezeRecord(active = setOf("1")), apps)
        assertEquals(listOf("chat", "mail"), first.apps.map { it.name })
        assertEquals(2, first.frozen)
        assertTrue(first.active)
        assertFalse(first.incomplete)
        assertEquals(listOf("chat"), second.apps.map { it.name })
        assertFalse(second.active)
    }

    @Test
    fun `an active profile with a free app is incomplete`() {
        val item = ProfileItem(work, active = true, listOf(AppItem("mail", "Mail", false, AppState.Free)))
        assertTrue(item.incomplete)
        assertFalse(item.copy(active = false).incomplete)
    }
}
