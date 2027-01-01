package io.github.apollodaniel.frostnap.core.screen

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * What can be turned off with the screen, in the order it is done. They return in the opposite order.
 * The [id] is what goes to the disk, and to the privileged service. [asleep] is how it is while the phone rests.
 */
enum class Switch(
    val id: String,
    /** How it is while the phone rests. */
    val asleep: Boolean = false
) {
    WIFI("wifi"),
    MOBILE_DATA("mobile_data"),
    BLUETOOTH("bluetooth"),
    LOCATION("location"),
    SENSORS("sensors"),

    /** The other way around: it is turned on, and off again with the screen. */
    BATTERY_SAVER("battery_saver", asleep = true);

    companion object {
        /** In their order. What a newer version wrote is left out. */
        fun of(ids: Collection<String>): List<Switch> = entries.filter { it.id in ids }
    }
}

/** What Frostnap changed and did not give back yet, in the order it was done. Each one is here before it is changed. */
@Serializable
data class SwitchRecord(val version: Int = CURRENT_VERSION, val changed: List<String> = emptyList()) {
    /** The last one changed comes first. */
    val toGiveBack: List<Switch> get() = changed.asReversed().mapNotNull { id -> Switch.entries.firstOrNull { it.id == id } }

    fun with(switch: Switch): SwitchRecord = if (switch.id in changed) this else copy(changed = changed + switch.id)

    fun without(switch: Switch): SwitchRecord = copy(changed = changed - switch.id)

    companion object {
        const val CURRENT_VERSION = 1
    }
}

/** The file could not be read as a record of switches. */
class CorruptSwitchesException(cause: Throwable) : Exception("The record of switches is not valid", cause)

object SwitchRecordCodec {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(record: SwitchRecord): String = json.encodeToString(record)

    fun decode(text: String): SwitchRecord = try {
        json.decodeFromString<SwitchRecord>(text)
    } catch (e: SerializationException) {
        throw CorruptSwitchesException(e)
    }
}
