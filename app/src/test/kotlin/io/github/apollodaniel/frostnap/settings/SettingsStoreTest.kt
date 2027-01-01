package io.github.apollodaniel.frostnap.settings

import io.github.apollodaniel.frostnap.core.profiles.Profile
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** Who sees the first use. */
class SettingsStoreTest {
    @TempDir
    lateinit var folder: File
    private val file get() = File(folder, "settings.json")

    private suspend fun SettingsStore.showsFirstUse() = settings.first().showsFirstUse

    @Test
    fun `a phone without settings starts with the first use, until it ends`() = runTest {
        val store = SettingsStore(file)
        assertTrue(store.showsFirstUse())
        store.update { it.copy(dynamicColor = false) }
        assertTrue(store.showsFirstUse())
        store.update { it.copy(firstUse = false) }
        assertFalse(store.showsFirstUse())
    }

    @Test
    fun `a settings file from before does not bring it up`() = runTest {
        file.writeText("""{"version":1,"theme":"dark","dynamicColor":false}""")
        assertFalse(SettingsStore(file).showsFirstUse())
    }

    @Test
    fun `whoever froze an app without changing a setting does not see it`() = runTest {
        assertFalse(SettingsStore(file, usedBefore = true).showsFirstUse())
    }

    @Test
    fun `a damaged file does not bring it up`() = runTest {
        file.writeText("not json")
        assertFalse(SettingsStore(file).showsFirstUse())
    }

    @Test
    fun `a profile is enough to end it`() = runTest {
        val store = SettingsStore(file)
        store.update { it.copy(profiles = listOf(Profile("1", "Games"))) }
        assertFalse(store.showsFirstUse())
    }
}
