package io.github.apollodaniel.frostnap.core.screen

import io.github.apollodaniel.frostnap.core.settings.Settings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ExceptionsTest {
    private val everything = PhoneUse(inCall = true, playing = true, sharing = true, charging = true)
    private val all = Settings(waitForMusic = true, waitForSharing = true, waitForCharger = true)

    @Test
    fun `a call always holds, and nothing else does until it is chosen`() {
        assertEquals(HoldReason.CALL, Settings().holdFor(everything))
        assertNull(Settings().holdFor(everything.copy(inCall = false)))
        assertNull(all.holdFor(PhoneUse()))
    }

    @Test
    fun `each choice waits for its own reason, one at a time`() {
        assertEquals(HoldReason.CALL, all.holdFor(everything))
        assertEquals(HoldReason.PLAYING, all.holdFor(everything.copy(inCall = false)))
        assertEquals(HoldReason.SHARING, all.holdFor(PhoneUse(sharing = true, charging = true)))
        assertEquals(HoldReason.CHARGING, all.holdFor(PhoneUse(charging = true)))
        assertNull(all.copy(waitForMusic = false).holdFor(PhoneUse(playing = true)))
        assertNull(all.copy(waitForSharing = false).holdFor(PhoneUse(sharing = true)))
        assertNull(all.copy(waitForCharger = false).holdFor(PhoneUse(charging = true)))
    }

    @Test
    fun `a shared connection and music keep mobile data, wifi and bluetooth`() {
        val connection = setOf("wifi", "mobile_data", "bluetooth")
        assertEquals(connection, PhoneUse(sharing = true).switchesToKeep())
        assertEquals(connection, PhoneUse(playing = true).switchesToKeep())
        assertEquals(emptySet<String>(), PhoneUse(inCall = true, charging = true).switchesToKeep())
    }

    @Test
    fun `the open app is a choice, and the one that plays is not`() {
        val inUse = mapOf("open" to SkipReason.IN_USE, "music" to SkipReason.PLAYING)
        assertEquals(inUse, Settings().leftAlone(inUse))
        assertEquals(setOf("music"), Settings(keepOpenApp = false).leftAlone(inUse).keys)
    }

    @Test
    fun `a time that only waited is worth telling, and an old history has none`() {
        assertFalse(ScreenOffRun(1, held = setOf(HoldReason.CALL)).isEmpty)
        val history = History(runs = listOf(ScreenOffRun(1, held = HoldReason.entries.toSet())))
        assertEquals(history, HistoryCodec.decode(HistoryCodec.encode(history)))
        assertEquals(emptySet<HoldReason>(), HistoryCodec.decode("""{"runs":[{"at":1}]}""").runs.single().held)
    }
}
