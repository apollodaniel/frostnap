package io.github.apollodaniel.frostnap.e2e.doze

import android.os.Build
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Output
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The runner restarts the device between the two tests. */
class DozeRestartProbeTest : E2eTest() {
    @Test
    fun before_forces() {
        Doze.screenOff()
        Doze.force()
        assertEquals(Doze.IDLE, Doze.deep())
    }

    @Test
    fun after_isNotForced() {
        Output.note("doze.txt", "[${Build.VERSION.SDK_INT}] After a restart: ${Doze.summary()}")
        assertFalse("Still forced", Doze.isForced())
        assertEquals(Doze.ACTIVE, Doze.deep())
    }
}
