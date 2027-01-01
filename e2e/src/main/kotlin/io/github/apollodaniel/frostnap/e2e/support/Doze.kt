package io.github.apollodaniel.frostnap.e2e.support

/** Doze, through the commands that Android gives to the ADB user. */
object Doze {
    const val ACTIVE = "ACTIVE"
    const val IDLE = "IDLE"
    const val MAINTENANCE = "IDLE_MAINTENANCE"

    /** One of: deep, light, force, screen, charging, network. */
    fun read(what: String): String = ask("get $what")

    fun deep(): String = read("deep")

    fun isForced(): Boolean = read("force") == "true"

    fun force(): String = ask("force-idle deep")

    fun unforce(): String = ask("unforce")

    fun ask(what: String): String = Device.run("dumpsys deviceidle $what").trim()

    /** In one line, for the notes of a test. */
    fun summary(): String = listOf("deep", "light", "force", "screen", "charging").joinToString(" ") { "$it=${read(it)}" }

    fun screenOff() {
        Device.run("input keyevent KEYCODE_SLEEP")
    }

    fun screenOn() {
        Device.run("input keyevent KEYCODE_WAKEUP")
        Device.run("wm dismiss-keyguard")
    }

    /** Nothing forced, the charger as it is, and the screen on. */
    fun reset() {
        Device.run("dumpsys battery reset")
        ask("enable")
        unforce()
        screenOn()
        Device.waitUntil("Doze to end") { deep() == ACTIVE }
    }
}
