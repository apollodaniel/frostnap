package io.github.apollodaniel.frostnap.settings

import androidx.datastore.core.CorruptionException
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.core.settings.ThemeMode
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.Test

class SettingsSerializerTest {
    @Test
    fun `what is written is read back`() = runTest {
        val settings = Settings(theme = ThemeMode.LIGHT, dynamicColor = false)
        val file = ByteArrayOutputStream().also { SettingsSerializer.writeTo(settings, it) }.toByteArray()
        assertEquals(settings, SettingsSerializer.readFrom(file.inputStream()))
    }

    @Test
    fun `a broken file is reported to DataStore, which replaces it`() = runTest {
        try {
            SettingsSerializer.readFrom("not json".byteInputStream())
            fail("It should not accept the file")
        } catch (_: CorruptionException) {
            // Expected.
        }
    }
}
