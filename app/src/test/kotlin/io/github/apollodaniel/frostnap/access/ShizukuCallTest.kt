package io.github.apollodaniel.frostnap.access

import android.os.DeadObjectException
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ShizukuCallTest {
    @Test
    fun `a call that gets there`() = assertTrue(reachesShizuku("answer") {})

    @Test
    fun `shizuku is not there`() = assertFalse(reachesShizuku("answer") { error("binder haven't been received") })

    @Test
    fun `shizuku refuses`() = assertFalse(reachesShizuku("answer") { throw SecurityException("not allowed") })

    @Test
    fun `shizuku ends in the middle of the call`() = assertFalse(reachesShizuku("answer") { throw RuntimeException(DeadObjectException()) })
}
