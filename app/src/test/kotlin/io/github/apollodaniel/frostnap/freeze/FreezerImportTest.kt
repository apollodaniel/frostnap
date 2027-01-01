package io.github.apollodaniel.frostnap.freeze

import io.github.apollodaniel.frostnap.core.backup.BackupReader
import io.github.apollodaniel.frostnap.core.backup.backupOf
import io.github.apollodaniel.frostnap.core.backup.plan
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.settings.SettingsStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** What an import does to the apps: nothing. */
class FreezerImportTest {
    @TempDir
    lateinit var folder: File

    private val phone = FakePhone()
    private val store by lazy { RecordStore(File(folder, "frozen.json")) }
    private val settings by lazy { SettingsStore(File(folder, "settings.json")) }
    private val freezer by lazy {
        Freezer(store, settings, MutableStateFlow<IPrivilegedService?>(phone), phone::read, now = { 7 }, io = Dispatchers.Unconfined)
    }

    private suspend fun import(text: String) {
        val backup = BackupReader.read(listOf(text)) { "new" }
        freezer.changeSettings { now, active -> backup.plan(now, active, emptySet()).settings }
    }

    @Test
    fun `a new profile comes in without freezing anything`() = runBlocking {
        freezer.refresh()
        import("""["$GAME","$CHAT"]""")
        assertEquals(setOf(GAME, CHAT), settings.settings.first().profiles.single().apps)
        assertEquals(0, phone.freezes)
        assertEquals(emptySet<String>(), freezer.active())
    }

    @Test
    fun `an active profile keeps its apps, and can still give them back`() = runBlocking {
        freezer.refresh()
        val profile = Profile("1", "Games", apps = setOf(GAME))
        freezer.saveProfile(profile)
        freezer.freezeProfile("1")
        import(backupOf(Settings(doze = true, profiles = listOf(profile.copy(apps = setOf(CHAT))))))
        assertEquals(Settings(doze = true, profiles = listOf(profile)), settings.settings.first())
        assertEquals(setOf(GAME), phone.frozen())
        assertEquals(1, phone.freezes)
        freezer.unfreezeProfile("1")
        assertEquals(emptySet<String>(), phone.frozen())
    }
}
