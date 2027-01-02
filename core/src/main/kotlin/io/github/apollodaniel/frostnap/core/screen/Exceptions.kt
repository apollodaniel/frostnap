package io.github.apollodaniel.frostnap.core.screen

import io.github.apollodaniel.frostnap.core.settings.Settings
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What goes on in the phone that turning off the screen could get in the way of. */
data class PhoneUse(
    /** Also while it rings, and calls made through the internet. */
    val inCall: Boolean = false,
    val playing: Boolean = false,
    /** The connection goes to other devices, by Wi-Fi, USB or Bluetooth. */
    val sharing: Boolean = false,
    val charging: Boolean = false
) {
    /**
     * The names of the switches that have to stay as they are: without them, the other devices lose the connection, and
     * the music that comes from the internet, or goes to a headset, stops. Not a choice, because nobody shares a connection to have it turned off.
     */
    fun switchesToKeep(): Set<String> = when {
        sharing || playing -> setOf("wifi", "mobile_data", "bluetooth")
        else -> emptySet()
    }
}

/** Why everything waits, although the screen is off. */
@Serializable
enum class HoldReason {
    @SerialName("call")
    CALL,

    @SerialName("playing")
    PLAYING,

    @SerialName("sharing")
    SHARING,

    @SerialName("charging")
    CHARGING,

    /** Shizuku, or another access, was gone. It is the only one that is not about the use of the phone. */
    @SerialName("access")
    ACCESS
}

/** The first thing to wait for, or null when nothing holds the sequence. A call always does, and the rest is a choice. */
fun Settings.holdFor(use: PhoneUse): HoldReason? = when {
    use.inCall -> HoldReason.CALL
    use.playing && waitForMusic -> HoldReason.PLAYING
    use.sharing && waitForSharing -> HoldReason.SHARING
    use.charging && waitForCharger -> HoldReason.CHARGING
    else -> null
}

/** The apps in use that are not frozen. One that plays audio never is, and the one on the screen is a choice. */
fun Settings.leftAlone(inUse: Map<String, SkipReason>): Map<String, SkipReason> =
    inUse.filterValues { it != SkipReason.IN_USE || keepOpenApp }
