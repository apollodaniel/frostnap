package io.github.apollodaniel.frostnap.core.freeze

import io.github.apollodaniel.frostnap.core.profiles.Profile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class UpdateWindowTest {
    private val before = Before(0, 0)
    private val games = Profile("1", "Games", mode = FreezeMode.DISABLE, apps = setOf("game", "chat"))
    private val record = FreezeRecord(
        apps = mapOf(
            "game" to FrozenApp(FreezeMode.SUSPEND, 1, before, byHand = false),
            "mail" to FrozenApp(FreezeMode.SUSPEND, 1, before)
        ),
        active = setOf("1")
    )

    @Test
    fun `the window remembers what was frozen, and how`() {
        val open = record.withWindow()
        assertEquals(setOf("game", "mail"), open.window?.apps?.keys)
        assertEquals(open, FreezeRecordCodec.decode(FreezeRecordCodec.encode(open)))
    }

    @Test
    fun `opening it again keeps what was already free`() {
        val open = record.withWindow().copy(apps = mapOf("chat" to FrozenApp(FreezeMode.SUSPEND, 2, before)))
        assertEquals(setOf("game", "mail", "chat"), open.withWindow().window?.apps?.keys)
    }

    @Test
    fun `an app of a profile follows the profile, and one frozen by hand does not`() {
        val open = record.withWindow()
        val mail = PausedApp(FreezeMode.SUSPEND, byHand = true)
        assertEquals(mapOf("game" to PausedApp(FreezeMode.DISABLE, byHand = false), "mail" to mail), open.toFreezeAgain(listOf(games)))
        assertEquals(mapOf("mail" to mail), open.copy(active = emptySet()).toFreezeAgain(listOf(games)))
        assertEquals(mapOf("mail" to mail), open.toFreezeAgain(listOf(games.copy(apps = setOf("chat")))))
        assertEquals(emptyMap<String, PausedApp>(), record.toFreezeAgain(listOf(games)))
    }
}
