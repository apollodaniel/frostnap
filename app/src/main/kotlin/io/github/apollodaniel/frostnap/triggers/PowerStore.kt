package io.github.apollodaniel.frostnap.triggers

import android.util.Log
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.triggers.CorruptPowerException
import io.github.apollodaniel.frostnap.core.triggers.PowerMemory
import io.github.apollodaniel.frostnap.core.triggers.PowerMemoryCodec
import io.github.apollodaniel.frostnap.core.triggers.PowerReading
import java.io.File
import java.io.InputStream
import java.io.OutputStream

object PowerSerializer : Serializer<PowerMemory> {
    override val defaultValue = PowerMemory()

    override suspend fun readFrom(input: InputStream): PowerMemory = try {
        PowerMemoryCodec.decode(input.readBytes().decodeToString())
    } catch (e: CorruptPowerException) {
        throw CorruptionException("Cannot read the last reading of the power", e)
    }

    override suspend fun writeTo(t: PowerMemory, output: OutputStream) = output.write(PowerMemoryCodec.encode(t).encodeToByteArray())
}

/** The last reading of the charger and the battery. */
class PowerStore(file: File) {
    private val store = DataStoreFactory.create(
        serializer = PowerSerializer,
        corruptionHandler = ReplaceFileCorruptionHandler {
            Log.e("FrostnapPower", "The last reading was not readable, so the next one is where it starts", it)
            PowerMemory()
        },
        produceFile = { file }
    )

    /** The profiles that start with this reading. By the time it answers, the reading is on the disk. */
    suspend fun next(now: PowerReading, profiles: List<Profile>): List<Profile> {
        var fired = emptyList<Profile>()
        store.updateData { memory -> memory.next(now, profiles).also { fired = it.fired }.memory }
        return fired
    }

    /** Nobody listens from here on, so what comes later is not compared with a reading that is old. */
    suspend fun forget() {
        store.updateData { PowerMemory() }
    }
}
