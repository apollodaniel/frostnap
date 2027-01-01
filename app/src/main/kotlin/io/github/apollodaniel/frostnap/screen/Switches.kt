package io.github.apollodaniel.frostnap.screen

import android.content.Context
import android.content.pm.PackageManager
import android.os.RemoteException
import android.util.Log
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import io.github.apollodaniel.frostnap.core.screen.CorruptSwitchesException
import io.github.apollodaniel.frostnap.core.screen.Switch
import io.github.apollodaniel.frostnap.core.screen.SwitchRecord
import io.github.apollodaniel.frostnap.core.screen.SwitchRecordCodec
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.storage.keepDamaged
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object SwitchRecordSerializer : Serializer<SwitchRecord> {
    override val defaultValue = SwitchRecord()

    override suspend fun readFrom(input: InputStream): SwitchRecord = try {
        SwitchRecordCodec.decode(input.readBytes().decodeToString())
    } catch (e: CorruptSwitchesException) {
        throw CorruptionException("Cannot read the record of switches", e)
    }

    override suspend fun writeTo(t: SwitchRecord, output: OutputStream) = output.write(SwitchRecordCodec.encode(t).encodeToByteArray())
}

/**
 * Turns off the radios, the sensors and the rest of [Switch], and gives back only what it changed. Each change is in a file
 * before it is made, and leaves it after the system says that it was given back.
 */
class Switches(file: File, private val service: StateFlow<IPrivilegedService?>, private val io: CoroutineDispatcher = Dispatchers.IO) {
    /** What Android did, and what it did not do. */
    data class Result(val turnedOff: Set<Switch> = emptySet(), val refused: Set<Switch> = emptySet())

    private val store = DataStoreFactory.create(
        serializer = SwitchRecordSerializer,
        corruptionHandler = ReplaceFileCorruptionHandler {
            keepDamaged(file)
            Log.e(TAG, "The record of switches was not readable and starts empty", it)
            SwitchRecord()
        },
        produceFile = { file }
    )
    private val turn = Mutex()

    /** Something still has to be given back. */
    val pending: Flow<Boolean> = store.data.map { it.toGiveBack.isNotEmpty() }.distinctUntilChanged()

    /** What is already off stays out of it. Before each one, [stop] says if the screen turned on. */
    suspend fun turnOff(chosen: Collection<Switch>, leaveAlone: Set<Switch> = emptySet(), stop: () -> Boolean = { false }): Result =
        turn.withLock {
            var result = Result()
            for (switch in Switch.entries.filter { it in chosen && it !in leaveAlone }) {
                if (stop()) break
                val on = read(switch) ?: continue
                // One that is in the file may still be on its way back, and only looks off. Asking again stops that.
                if (on == switch.asleep && switch !in store.data.first().toGiveBack) continue
                store.updateData { it.with(switch) }
                // Without an answer, it may have changed. It stays in the file, and is given back later.
                val after = set(switch, switch.asleep) ?: break
                result = if (after == switch.asleep) {
                    result.copy(turnedOff = result.turnedOff + switch)
                } else {
                    // Always asked, because a slow change may still come after this, with the file already empty.
                    if (set(switch, !switch.asleep) == !switch.asleep) store.updateData { it.without(switch) }
                    result.copy(refused = result.refused + switch)
                }
            }
            result
        }

    /**
     * Asks for all of them, the last one first, without waiting for one to ask for the next: Android can take seconds to
     * end the battery saver, and the radios cannot wait for that. [confirm] comes after it.
     */
    suspend fun giveBack() = turn.withLock {
        coroutineScope { store.data.first().toGiveBack.forEach { launch(io) { giveBack(it, limitMs = 0) } } }
    }

    /**
     * Waits for what is still on its way, and asks again. Android 12 can take some seconds with a Bluetooth that had just
     * been turned off. What does not return stays in the file, for the next time.
     */
    suspend fun confirm(stop: () -> Boolean = { false }) {
        repeat(CHECKS) {
            if (service.value == null || stop() || !pending.first()) return
            delay(CHECK_MS)
            giveBack()
        }
    }

    private suspend fun giveBack(switch: Switch, limitMs: Int = LIMIT_MS) {
        if (service.value == null) return
        // Right after a restart, Android may not know the answer yet, and then it stays in the file.
        val on = read(switch) ?: return
        // Someone may have changed it in the meantime, and then that choice stays.
        if (on == !switch.asleep || set(switch, !switch.asleep, limitMs) == !switch.asleep) store.updateData { it.without(switch) }
    }

    private suspend fun read(switch: Switch): Boolean? = ask { it.switchState(switch.id) }?.let(::known)

    private suspend fun set(switch: Switch, on: Boolean, limitMs: Int = LIMIT_MS): Boolean? =
        ask { it.setSwitch(switch.id, on, limitMs) }?.let(::known)

    private fun known(state: Int): Boolean? = if (state == UNKNOWN) null else state == 1

    private suspend fun ask(call: (IPrivilegedService) -> Int): Int? = withContext(io) {
        try {
            service.value?.let(call)
        } catch (e: RemoteException) {
            Log.w(TAG, "No answer about a switch", e)
            null
        } catch (e: RuntimeException) {
            Log.w(TAG, "The service failed with a switch", e)
            null
        }
    }

    companion object {
        private const val TAG = "FrostnapScreen"
        private const val UNKNOWN = -1
        private const val LIMIT_MS = 3_000
        private const val CHECKS = 10
        private const val CHECK_MS = 1_000L

        /** The ones this phone has. Android lets the ADB user change all of them on every version. */
        fun available(context: Context): List<Switch> = Switch.entries.filter { switch ->
            when (switch) {
                Switch.WIFI -> PackageManager.FEATURE_WIFI
                Switch.MOBILE_DATA -> PackageManager.FEATURE_TELEPHONY
                Switch.BLUETOOTH -> PackageManager.FEATURE_BLUETOOTH
                Switch.LOCATION -> PackageManager.FEATURE_LOCATION
                Switch.SENSORS, Switch.BATTERY_SAVER -> null
            }?.let(context.packageManager::hasSystemFeature) ?: true
        }
    }
}
