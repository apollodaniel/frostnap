package io.github.apollodaniel.frostnap.freeze

import android.os.IBinder
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.freeze.SystemState
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService

const val GAME = "com.example.game"
const val CHAT = "com.example.chat"
const val MAIL = "com.example.mail"
const val RESTRICTED = 1
const val DISABLED = 3

/** A phone with three apps, and the privileged service that changes them. */
class FakePhone : IPrivilegedService {
    val game = FakeApp()
    val chat = FakeApp()
    val mail = FakeApp()
    private val apps = mapOf(GAME to game, CHAT to chat, MAIL to mail)

    val refusals = mutableMapOf<String, FreezeResult>()
    val stuck = mutableSetOf<String>()
    var protection: String? = null
    var answers = true
    var freezes = 0
    var readings = 0
    var onBefore = {}
    var onFreeze = {}
    var afterFreeze = {}
    var afterUnfreeze = {}

    fun frozen() = apps.filterValues { it.hidden || it.suspended || it.enabled == DISABLED }.keys

    fun read(): List<InstalledApp> {
        readings++
        return apps.filterValues { it.installed }.map { (name, app) ->
            InstalledApp(name, place = null, system = false, state = SystemState(app.suspended, app.enabled == DISABLED, app.hidden))
        }
    }

    override fun endWith(life: IBinder) = Unit

    override fun uid(): Int {
        check(answers) { "Shizuku stopped" }
        return 2000
    }

    override fun destroy() = Unit

    override fun asBinder(): IBinder? = null

    override fun protectedApps(): Map<String, String> {
        check(answers) { "Shizuku stopped" }
        return protection?.let { mapOf(GAME to it) }.orEmpty()
    }

    override fun before(packageNames: Array<String>): IntArray {
        onBefore()
        return packageNames.flatMap { name -> apps.getValue(name).let { listOf(it.background, it.enabled) } }.toIntArray()
    }

    override fun freeze(packageNames: Array<String>, disable: Boolean): IntArray {
        freezes++
        events += "freeze"
        onFreeze()
        check(answers) { "Shizuku stopped" }
        val results = packageNames.map { name ->
            val app = apps.getValue(name)
            val result = if (app.installed) refusals[name] ?: FreezeResult.DONE else FreezeResult.NOT_INSTALLED
            if (result == FreezeResult.DONE) {
                if (disable) {
                    app.enabled = DISABLED
                } else {
                    app.background = RESTRICTED
                    app.suspended = true
                }
            }
            result.code
        }
        afterFreeze()
        return results.toIntArray()
    }

    var onUnfreeze = {}

    override fun unfreeze(packageNames: Array<String>, disabled: Boolean, before: IntArray) = packageNames.mapIndexed { index, name ->
        if (index == 0) onUnfreeze()
        check(answers) { "Shizuku stopped" }
        val app = apps.getValue(name)
        when {
            !app.installed -> FreezeResult.NOT_INSTALLED

            name in stuck -> FreezeResult.REFUSED

            else -> {
                if (disabled) {
                    if (app.enabled == DISABLED) app.enabled = before[index * 2 + 1]
                } else {
                    app.suspended = false
                    if (app.background == RESTRICTED) app.background = before[index * 2]
                }
                FreezeResult.DONE
            }
        }.code
    }.toIntArray().also { afterUnfreeze() }

    /** What the phone did, in order. */
    val events = mutableListOf<String>()
    var inUse: Map<String, String>? = emptyMap()
    var doze = "ACTIVE"
    var afterDoze = "IDLE"
    var onDoze = {}

    var onInUse = {}

    override fun inUse(): Map<String, String>? {
        onInUse()
        check(answers) { "Shizuku stopped" }
        return inUse
    }

    override fun dozeState(): String {
        check(answers) { "Shizuku stopped" }
        return doze
    }

    override fun lastUses(packageNames: Array<String>) = LongArray(packageNames.size + 1)

    override fun enterDoze(): String {
        events += "doze"
        onDoze()
        check(answers) { "Shizuku stopped" }
        doze = afterDoze
        return doze
    }

    override fun leaveDoze(): String {
        events += "awake"
        doze = "ACTIVE"
        return doze
    }

    override fun hide(packageNames: Array<String>) = setHidden(packageNames, true)

    override fun unhide(packageNames: Array<String>) = setHidden(packageNames, false)

    private fun setHidden(names: Array<String>, hidden: Boolean) = names.map { name ->
        if (name !in stuck) apps.getValue(name).hidden = hidden
        if (name in stuck) FreezeResult.REFUSED.code else FreezeResult.DONE.code
    }.toIntArray()

    /** The switches, as on most phones during the day. One that is missing here is missing on the phone. */
    val switches = mutableMapOf(
        "wifi" to 1,
        "mobile_data" to 1,
        "bluetooth" to 1,
        "location" to 1,
        "sensors" to 1,
        "battery_saver" to 0
    )
    val stuckSwitches = mutableSetOf<String>()
    var onSwitch = {}

    override fun switchState(id: String): Int {
        check(answers) { "Shizuku stopped" }
        return switches[id] ?: -1
    }

    override fun setSwitch(id: String, on: Boolean, limitMs: Int): Int {
        events += "$id=${if (on) 1 else 0}"
        if (id !in stuckSwitches) switches[id] = if (on) 1 else 0
        onSwitch()
        return switchState(id)
    }

    val exempt = mutableMapOf(MAIL to "SYSTEM")
    val distractions = mutableMapOf(GAME to 0, CHAT to 1, MAIL to 0)
    var onHide = {}

    override fun dozeExemptions(): Map<String, String> = exempt.toMap()

    override fun setDozeExemption(packageName: String, exempt: Boolean): Map<String, String> {
        if (exempt) this.exempt[packageName] = "USER" else this.exempt -= packageName
        return dozeExemptions()
    }

    override fun distractions(packageNames: Array<String>) = packageNames.map { distractions[it] ?: -1 }.toIntArray()

    override fun hideNotifications(packageNames: Array<String>): IntArray {
        onHide()
        events += "hide"
        for (name in packageNames) if (refusals[name] == null) distractions.computeIfPresent(name) { _, flags -> flags or 2 }
        return distractions(packageNames)
    }

    override fun showNotifications(packageNames: Array<String>, before: IntArray): IntArray {
        check(answers) { "Shizuku stopped" }
        events += "show"
        packageNames.forEachIndexed { index, name ->
            if (name !in stuck) distractions.computeIfPresent(name) { _, flags -> if (flags and 2 != 0) before[index] else flags }
        }
        return distractions(packageNames)
    }

    override fun clearExemption(packageName: String): Int {
        refusals.remove(packageName)
        return FreezeResult.DONE.code
    }
}

class FakeApp {
    var installed = true
    var suspended = false
    var hidden = false
    var background = 0
    var enabled = 0
}
