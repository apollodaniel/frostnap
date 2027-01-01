package io.github.apollodaniel.frostnap.doze

import io.github.apollodaniel.frostnap.core.doze.SilenceRecord
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.storage.JsonFile
import io.github.apollodaniel.frostnap.freeze.CHAT
import io.github.apollodaniel.frostnap.freeze.FakePhone
import io.github.apollodaniel.frostnap.freeze.GAME
import io.github.apollodaniel.frostnap.freeze.MAIL
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.settings.SettingsStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class SilenceTest {
    @TempDir
    lateinit var folder: File

    private val phone = FakePhone()
    private val service = MutableStateFlow<IPrivilegedService?>(phone)
    private var screenOn = false
    private val settings by lazy { SettingsStore(File(folder, "settings.json")) }
    private val file by lazy { File(folder, "silence.json") }
    private val silence by lazy { Silence(file, settings, service, { screenOn }, Dispatchers.Unconfined) }
    private val before = phone.distractions.toMap()

    private suspend fun choose(vararg names: String) = settings.update { it.copy(silentInDoze = names.toSet()) }

    private fun record() = JsonFile(SilenceRecord.serializer()).decode(file.readText()).before

    @Test
    fun `only the chosen apps are hidden, and get back what they had`() = runBlocking {
        choose(GAME, CHAT)
        phone.onHide = { assertEquals(mapOf(GAME to 0, CHAT to 1), record()) }
        silence.start()
        assertEquals(mapOf(GAME to 2, CHAT to 3, MAIL to 0), phone.distractions)
        // Doze can start again without having ended, and what is on the disk stays the first state.
        silence.start()
        silence.end()
        assertEquals(before, phone.distractions)
        assertEquals(emptyMap<String, Int>(), record())
    }

    @Test
    fun `without a choice android is not asked`() = runBlocking {
        silence.start()
        silence.end()
        assertEquals(emptyList<String>(), phone.events)
    }

    @Test
    fun `what something else hid stays hidden, and what was refused is forgotten`() = runBlocking {
        phone.distractions[GAME] = 2
        phone.refusals[CHAT] = FreezeResult.PROTECTED
        choose(GAME, CHAT, "com.example.gone")
        silence.start()
        assertEquals(emptyMap<String, Int>(), record())
        silence.end()
        assertEquals(2, phone.distractions[GAME])
    }

    @Test
    fun `an app that could not be shown is tried again`() = runBlocking {
        choose(GAME, CHAT)
        silence.start()
        phone.stuck += GAME
        silence.end()
        assertEquals(mapOf(GAME to 0), record())
        phone.stuck.clear()
        silence.end()
        assertEquals(before, phone.distractions)
    }

    @Test
    fun `an app that was removed is forgotten`() = runBlocking {
        choose(GAME)
        silence.start()
        phone.distractions -= GAME
        silence.end()
        assertEquals(emptyMap<String, Int>(), record())
    }

    @Test
    fun `the screen turning on before android is asked hides nothing`() = runBlocking {
        choose(GAME)
        screenOn = true
        silence.start()
        assertFalse("hide" in phone.events)
        silence.end()
        assertEquals(before, phone.distractions)
    }

    @Test
    fun `it is given back when access returns with the screen on`() = runBlocking {
        choose(GAME, CHAT)
        silence.start()
        service.value = null
        silence.end()
        assertEquals(mapOf(GAME to 0, CHAT to 1), record())
        val watch = launch { silence.watch() }
        screenOn = true
        service.value = phone
        withTimeout(5_000) { while (phone.distractions != before) yield() }
        watch.cancel()
    }
}
