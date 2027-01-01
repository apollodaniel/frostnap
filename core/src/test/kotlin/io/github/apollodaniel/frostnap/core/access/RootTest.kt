package io.github.apollodaniel.frostnap.core.access

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RootTest {
    private val apk = "/data/app/~~k3J-9_w==/com.example.frost-Qw1==/base.apk"

    @Test
    fun `the command has the names in their places`() {
        val command = RootCommand.start(apk, "com.example.frost", "com.example.Main")
        assertTrue(command.startsWith("id -u; CLASSPATH=$apk /system/bin/app_process "))
        assertTrue("--nice-name=com.example.frost:privileged com.example.Main " in command)
        assertTrue(command.endsWith("&"))
    }

    @Test
    fun `nothing that a shell understands gets into the command`() {
        for (path in listOf(
            "",
            "base.apk",
            "/data/a b.apk",
            "/data/\$(id).apk",
            "/data/a;id;.apk",
            "/data/a\n.apk",
            "/data/a'.apk",
            "/data/a"
        )) {
            assertThrows(IllegalArgumentException::class.java, { RootCommand.start(path, "com.example", "com.Main") }, path)
        }
        for (name in listOf("", "one", "com.example;id", "com.example id", "com.\$x")) {
            assertThrows(IllegalArgumentException::class.java, { RootCommand.start(apk, name, "com.Main") }, name)
            assertThrows(IllegalArgumentException::class.java, { RootCommand.start(apk, "com.example", name) }, name)
        }
    }

    @Test
    fun `only a shell that runs as root counts as allowed`() {
        assertEquals(SuAnswer.ALLOWED, RootCommand.answer("0\n"))
        assertEquals(SuAnswer.ALLOWED, RootCommand.answer("a line of the manager\n0\n"))
        for (output in listOf("", "Permission denied", "10123\n", "2000\n")) assertEquals(SuAnswer.REFUSED, RootCommand.answer(output))
    }

    @Test
    fun `the state says what is missing`() {
        assertEquals(AccessState.Connecting, rootState(SuAnswer.NONE, ServiceLink.Connecting))
        assertEquals(AccessState.Connecting, rootState(SuAnswer.ALLOWED, ServiceLink.Idle))
        assertEquals(AccessState.NotInstalled, rootState(SuAnswer.MISSING, ServiceLink.Idle))
        assertEquals(AccessState.Blocked, rootState(SuAnswer.REFUSED, ServiceLink.Idle))
        assertEquals(AccessState.Failed, rootState(SuAnswer.ALLOWED, ServiceLink.Failed))
    }

    @Test
    fun `a service that answers as root is ready, whatever was said before`() {
        assertEquals(AccessState.Ready(Privilege.ROOT), rootState(SuAnswer.REFUSED, ServiceLink.Connected(0)))
        assertEquals(AccessState.Failed, rootState(SuAnswer.ALLOWED, ServiceLink.Connected(2000)))
    }
}
