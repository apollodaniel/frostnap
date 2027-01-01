package io.github.apollodaniel.frostnap.e2e.support

import android.os.SystemClock

/** A phone call through the modem that the emulator imitates, and the connection shared by Wi-Fi. */
object Calls {
    private const val NUMBER = "5551234"

    fun start() {
        Device.run("am start -a android.intent.action.CALL -d tel:$NUMBER")
        Device.waitUntil("the call to begin") { isOn() }
        // The phone app has to finish opening its screen.
        SystemClock.sleep(2_000)
    }

    /** The key only ends the call when there is one. Without it, it would turn the screen off. */
    fun end() {
        if (!isOn()) return
        Device.run("input keyevent KEYCODE_ENDCALL")
        Device.waitUntil("the call to end") { !isOn() }
    }

    fun isOn(): Boolean = Regex("mCallState=([12])").containsMatchIn(Device.run("dumpsys telephony.registry"))
}

object Hotspot {
    /** Android needs Wi-Fi to be there, and not every emulator can share it. */
    fun start() {
        val answer = AsShell.startHotspot()
        Output.note("hotspot.txt", answer)
        check("onTetheringStarted" in answer) { "The hotspot did not start: $answer" }
        Device.waitUntil("the hotspot") { isOn() }
    }

    fun stop() {
        AsShell.stopHotspot()
        Device.waitUntil("the hotspot to end") { !isOn() }
    }

    fun isOn(): Boolean = Regex("- TetheredState -").containsMatchIn(Device.run("dumpsys tethering"))
}
