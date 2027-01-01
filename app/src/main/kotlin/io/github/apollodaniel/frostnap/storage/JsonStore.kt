package io.github.apollodaniel.frostnap.storage

import android.util.Log
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import io.github.apollodaniel.frostnap.core.storage.CorruptFileException
import io.github.apollodaniel.frostnap.core.storage.JsonFile
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.KSerializer

/** Keeps one value in [file]. A damaged file is copied, and then starts again from [empty]. */
fun <T> jsonStore(file: File, empty: T, serializer: KSerializer<T>): DataStore<T> = DataStoreFactory.create(
    serializer = JsonSerializer(empty, JsonFile(serializer)),
    corruptionHandler = ReplaceFileCorruptionHandler {
        keepDamaged(file)
        Log.e("FrostnapStorage", "${file.name} was not readable and starts empty", it)
        empty
    },
    produceFile = { file }
)

private class JsonSerializer<T>(override val defaultValue: T, private val json: JsonFile<T>) : Serializer<T> {
    override suspend fun readFrom(input: InputStream): T = try {
        json.decode(input.readBytes().decodeToString())
    } catch (e: CorruptFileException) {
        throw CorruptionException("Cannot read the file", e)
    }

    override suspend fun writeTo(t: T, output: OutputStream) = output.write(json.encode(t).encodeToByteArray())
}
