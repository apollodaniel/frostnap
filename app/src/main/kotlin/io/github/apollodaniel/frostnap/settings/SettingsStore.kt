package io.github.apollodaniel.frostnap.settings

import android.content.Context
import android.util.Log
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import io.github.apollodaniel.frostnap.core.settings.CorruptSettingsException
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.core.settings.SettingsCodec
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.flow.Flow

object SettingsSerializer : Serializer<Settings> {
    override val defaultValue = Settings()

    override suspend fun readFrom(input: InputStream): Settings = try {
        SettingsCodec.decode(input.readBytes().decodeToString())
    } catch (e: CorruptSettingsException) {
        throw CorruptionException("Cannot read the settings", e)
    }

    override suspend fun writeTo(t: Settings, output: OutputStream) = output.write(SettingsCodec.encode(t).encodeToByteArray())
}

class SettingsStore(context: Context) {
    private val store = DataStoreFactory.create(
        serializer = SettingsSerializer,
        corruptionHandler = ReplaceFileCorruptionHandler {
            Log.e("FrostnapSettings", "The settings were not readable and went back to the default", it)
            Settings()
        },
        produceFile = { context.dataStoreFile("settings.json") }
    )

    val settings: Flow<Settings> = store.data

    suspend fun update(change: (Settings) -> Settings) {
        store.updateData { change(it) }
    }
}
