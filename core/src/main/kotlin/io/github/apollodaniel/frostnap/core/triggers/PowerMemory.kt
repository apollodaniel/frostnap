package io.github.apollodaniel.frostnap.core.triggers

import io.github.apollodaniel.frostnap.core.profiles.Profile
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** What the phone says about its power. The [level] is a percentage. */
@Serializable
data class PowerReading(val charging: Boolean, val level: Int)

/**
 * The last reading, kept on the disk. Android repeats what it knows each time someone begins to listen, and only this
 * tells a repeated reading from a change.
 */
@Serializable
data class PowerMemory(
    val version: Int = CURRENT_VERSION,
    /** Null while nobody was listening: the next reading is where it starts, and not a change. */
    val last: PowerReading? = null,
    /** The profiles that had the battery below their limit and not above it since then, each with that limit. */
    val low: Map<String, Int> = emptyMap()
) {
    fun next(now: PowerReading, profiles: List<Profile>): PowerChange {
        val limits = profiles.mapNotNull { profile -> profile.belowBattery?.let { profile.id to it } }.toMap()
        // Right at the limit it is neither below nor above, so a battery that goes back and forth there fires only once.
        val nowLow = limits.filter { (id, limit) -> now.level < limit || (now.level == limit && low[id] == limit) }
        val fired = if (last == null) {
            emptyList()
        } else {
            profiles.filter { profile ->
                val limit = profile.belowBattery
                (profile.onChargerConnected && now.charging && !last.charging) ||
                    (profile.onChargerDisconnected && !now.charging && last.charging) ||
                    (limit != null && now.level < limit && last.level >= limit && low[profile.id] != limit)
            }
        }
        return PowerChange(copy(last = now, low = nowLow), fired)
    }

    companion object {
        const val CURRENT_VERSION = 1
    }
}

/** What to remember, and the profiles that start now. */
data class PowerChange(val memory: PowerMemory, val fired: List<Profile>)

/** The file could not be read as the last reading. */
class CorruptPowerException(cause: Throwable) : Exception("The last reading of the power is not valid", cause)

object PowerMemoryCodec {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(memory: PowerMemory): String = json.encodeToString(memory)

    fun decode(text: String): PowerMemory = try {
        json.decodeFromString<PowerMemory>(text)
    } catch (e: SerializationException) {
        throw CorruptPowerException(e)
    }
}
