package io.github.apollodaniel.frostnap.core.doze

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DozeExemptionsTest {
    @Test
    fun `each app has who added it, and the system comes first`() {
        val report = """
            system-excidle,com.android.providers.downloads,10030
            system-excidle,com.android.shell,2000
            system,com.android.shell,2000
            user,com.example.chat,10123
            user,com.android.shell,2000
        """.trimIndent()
        assertEquals(mapOf("com.example.chat" to Exemption.USER, "com.android.shell" to Exemption.SYSTEM), DozeExemptions.of(report))
    }

    @Test
    fun `anything else is not an app`() {
        assertEquals(
            emptyMap<String, Exemption>(),
            DozeExemptions.of("Can't find service: deviceidle\nuser,not a name,1\nuser,com.example")
        )
    }
}
