package io.github.apollodaniel.frostnap.freeze

import android.util.Log
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import io.github.apollodaniel.frostnap.core.freeze.CorruptRecordException
import io.github.apollodaniel.frostnap.core.freeze.FreezeRecord
import io.github.apollodaniel.frostnap.core.freeze.FreezeRecordCodec
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.flow.Flow

private const val TAG = "FrostnapFreeze"

object RecordSerializer : Serializer<FreezeRecord> {
    override val defaultValue = FreezeRecord()

    override suspend fun readFrom(input: InputStream): FreezeRecord = try {
        FreezeRecordCodec.decode(input.readBytes().decodeToString())
    } catch (e: CorruptRecordException) {
        throw CorruptionException("Cannot read the record of frozen apps", e)
    }

    override suspend fun writeTo(t: FreezeRecord, output: OutputStream) = output.write(FreezeRecordCodec.encode(t).encodeToByteArray())
}

/** The record of what Frostnap froze, in a file of its own. [update] returns only after it is on the disk. */
class RecordStore(file: File) {
    private val store = DataStoreFactory.create(
        serializer = RecordSerializer,
        corruptionHandler = ReplaceFileCorruptionHandler {
            // The damaged file is the only trace of what was frozen, so it is kept for whoever has to look into it.
            val copy = File(file.parentFile, "${file.name}.damaged")
            try {
                file.copyTo(copy, overwrite = true)
            } catch (e: IOException) {
                Log.e(TAG, "The damaged record could not be kept", e)
            }
            Log.e(TAG, "The record of frozen apps was not readable and starts empty", it)
            FreezeRecord()
        },
        produceFile = { file }
    )

    val record: Flow<FreezeRecord> = store.data

    suspend fun update(change: (FreezeRecord) -> FreezeRecord): FreezeRecord = store.updateData { change(it) }
}
