package io.github.apollodaniel.frostnap.screen

import android.util.Log
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import io.github.apollodaniel.frostnap.core.screen.CorruptHistoryException
import io.github.apollodaniel.frostnap.core.screen.History
import io.github.apollodaniel.frostnap.core.screen.HistoryCodec
import io.github.apollodaniel.frostnap.core.screen.ScreenOffRun
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.flow.Flow

object HistorySerializer : Serializer<History> {
    override val defaultValue = History()

    override suspend fun readFrom(input: InputStream): History = try {
        HistoryCodec.decode(input.readBytes().decodeToString())
    } catch (e: CorruptHistoryException) {
        throw CorruptionException("Cannot read the history", e)
    }

    override suspend fun writeTo(t: History, output: OutputStream) = output.write(HistoryCodec.encode(t).encodeToByteArray())
}

/** What happened each time the screen turned off. */
class HistoryStore(file: File) {
    private val store = DataStoreFactory.create(
        serializer = HistorySerializer,
        corruptionHandler = ReplaceFileCorruptionHandler {
            Log.e("FrostnapScreen", "The history was not readable and starts empty", it)
            History()
        },
        produceFile = { file }
    )

    val history: Flow<History> = store.data

    suspend fun save(run: ScreenOffRun) {
        store.updateData { it.with(run) }
    }
}
