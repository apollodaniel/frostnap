package io.github.apollodaniel.frostnap.core.freeze

import io.github.apollodaniel.frostnap.core.profiles.Profile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class OpenedTest {
    private val frozen = FrozenApp(FreezeMode.DISABLE, since = 1, before = Before(0, 0))
    private val record = FreezeRecord(apps = mapOf("game" to frozen, "chat" to frozen.copy(byHand = false)), active = setOf("1"))
    private val social = Profile("1", "Social", apps = setOf("chat"), mode = FreezeMode.SUSPEND)

    @Test
    fun `an app counts as left only after the whole time without use`() {
        val uses = LastUse(limit = 30)
        val game = setOf("game")
        assertEquals(emptySet<String>(), uses.left(game, emptySet(), now = 100))
        assertEquals(emptySet<String>(), uses.left(game, game, now = 125))
        assertEquals(emptySet<String>(), uses.left(game, emptySet(), now = 154))
        // Back just in time.
        assertEquals(emptySet<String>(), uses.left(game, game, now = 154))
        assertEquals(game, uses.left(game + "chat", emptySet(), now = 184))
        // Frozen and opened again, it begins again.
        uses.left(emptySet(), emptySet(), now = 185)
        assertEquals(emptySet<String>(), uses.left(game, emptySet(), now = 300))
    }

    @Test
    fun `an opened app freezes as it was, unless its profile is gone`() {
        val open = record.withOpened("game").withOpened("chat").withOpened("other")
        assertEquals(setOf("game", "chat"), open.opened.keys)
        assertEquals(open, FreezeRecordCodec.decode(FreezeRecordCodec.encode(open)))
        val again = open.toFreezeAgain(listOf(social), open.opened)
        assertEquals(mapOf("game" to PausedApp(FreezeMode.DISABLE, true), "chat" to PausedApp(FreezeMode.SUSPEND, false)), again)
        assertEquals(setOf("game"), open.copy(active = emptySet()).toFreezeAgain(listOf(social), open.opened).keys)
    }

    @Test
    fun `what waits for the updates is not waited for`() {
        val open = (record - setOf("game")).copy(opened = mapOf("game" to PausedApp(FreezeMode.DISABLE, true)))
        val window = open.withWindow()
        assertEquals(emptyMap<String, PausedApp>(), window.opened)
        assertEquals(setOf("game", "chat"), window.window?.apps?.keys)
    }
}
