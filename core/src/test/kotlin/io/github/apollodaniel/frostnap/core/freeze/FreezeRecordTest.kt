package io.github.apollodaniel.frostnap.core.freeze

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class FreezeRecordTest {
    private val app = FrozenApp(FreezeMode.SUSPEND, since = 1_700_000_000_000, before = Before(background = 3, enabled = 0))

    @Test
    fun `apps come in and go out`() {
        val record = FreezeRecord() + mapOf("a.b" to app, "c.d" to app.copy(mode = FreezeMode.DISABLE))
        assertEquals(setOf("a.b", "c.d"), record.apps.keys)
        assertEquals(setOf("c.d"), (record - setOf("a.b")).apps.keys)
    }

    @Test
    fun `the format of version 1 stays readable`() {
        val file = """{"version":1,"apps":{"a.b":{"mode":"suspend","since":1700000000000,"before":{"background":3,"enabled":0}}}}"""
        // From before the profiles, when every app was frozen by hand.
        assertEquals(FreezeRecord() + mapOf("a.b" to app.copy(byHand = true)), FreezeRecordCodec.decode(file))
    }

    @Test
    fun `the file keeps the active profiles, and which apps they froze`() {
        val record = FreezeRecord(apps = mapOf("a.b" to app, "c.d" to app.copy(byHand = false)), active = setOf("1"))
        assertEquals(record, FreezeRecordCodec.decode(FreezeRecordCodec.encode(record)))
    }

    @Test
    fun `fields from a newer version are ignored`() {
        assertEquals(emptyMap<String, FrozenApp>(), FreezeRecordCodec.decode("""{"version":2,"apps":{},"profiles":[]}""").apps)
    }

    @Test
    fun `a broken file or an unknown mode is never read as an empty record`() {
        val unknown = """{"apps":{"a.b":{"mode":"melt","since":1,"before":{"background":3,"enabled":0}}}}"""
        listOf("", "{", "[]", unknown).forEach {
            assertThrows(CorruptRecordException::class.java, { FreezeRecordCodec.decode(it) }, it)
        }
    }
}
