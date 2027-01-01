package io.github.apollodaniel.frostnap.core.doze

import io.github.apollodaniel.frostnap.core.storage.CorruptFileException
import io.github.apollodaniel.frostnap.core.storage.JsonFile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SilenceTest {
    @Test
    fun `the restrictions are the ones of the first user`() {
        val report = """
            Packages:
              Package [com.example.chat] (1234):
                User 0: ceDataInode=1 installed=true hidden=false suspended=false distractionFlags=2 stopped=false
                User 10: ceDataInode=1 installed=true hidden=false suspended=false distractionFlags=1 stopped=false
        """.trimIndent()
        assertEquals(2, Distractions.of(report))
        assertEquals(Distractions.UNKNOWN, Distractions.of("Unable to find package: com.example.chat"))
    }

    @Test
    fun `hidden is one of the bits`() {
        assertTrue(Distractions.hides(2))
        assertTrue(Distractions.hides(3))
        assertFalse(Distractions.hides(1))
        assertFalse(Distractions.hides(Distractions.UNKNOWN))
    }

    @Test
    fun `the record keeps the first state, and only of what it has to hide`() {
        val first = SilenceRecord().with(mapOf("a" to 0, "b" to 1, "hidden" to 2, "gone" to -1))
        assertEquals(mapOf("a" to 0, "b" to 1), first.before)
        assertEquals(mapOf("a" to 0, "b" to 1, "c" to 0), first.with(mapOf("a" to 2, "b" to 0, "c" to 0)).before)
    }

    @Test
    fun `the file goes and comes back, and a damaged one is told apart`() {
        val file = JsonFile(SilenceRecord.serializer())
        val record = SilenceRecord(before = mapOf("a" to 1))
        assertEquals(record, file.decode(file.encode(record)))
        assertEquals(SilenceRecord(), file.decode("""{"later":1}"""))
        assertThrows(CorruptFileException::class.java) { file.decode("{") }
    }
}
