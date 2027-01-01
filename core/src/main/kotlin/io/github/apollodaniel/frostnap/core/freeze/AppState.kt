package io.github.apollodaniel.frostnap.core.freeze

/** What the system says about one app right now. */
data class SystemState(val suspended: Boolean, val disabled: Boolean, val hidden: Boolean = false) {
    val frozen: Boolean get() = suspended || disabled || hidden

    fun isFrozenBy(mode: FreezeMode): Boolean = when (mode) {
        FreezeMode.SUSPEND -> suspended
        FreezeMode.DISABLE -> disabled
        FreezeMode.HIDE -> hidden
    }
}

/** What an app is for Frostnap, and with it what can be done to it. */
sealed interface AppState {
    data object Free : AppState

    data class Frozen(val mode: FreezeMode, val since: Long) : AppState

    /** Frozen, but not by Frostnap, which leaves it alone. */
    data object FrozenElsewhere : AppState

    data class Protected(val reason: Protection) : AppState
}

/** What is already frozen comes first: an app can become protected later, and still has to be unfrozen. */
fun stateOf(system: SystemState, frozen: FrozenApp?, protection: Protection?): AppState = when {
    frozen != null && system.isFrozenBy(frozen.mode) -> AppState.Frozen(frozen.mode, frozen.since)
    system.frozen -> AppState.FrozenElsewhere
    protection != null -> AppState.Protected(protection)
    else -> AppState.Free
}

/** What the record has to become after it is compared with the system. */
data class Reconciliation(
    /** Not installed anymore. */
    val gone: Set<String>,
    /** Unfrozen by something else, or never frozen because the app was closed in the middle. What they had before is still to be given back. */
    val released: Set<String>
)

/** [system] has the installed apps only. */
fun FreezeRecord.reconcile(system: Map<String, SystemState>): Reconciliation = Reconciliation(
    gone = apps.keys - system.keys,
    released = apps.filter { (name, app) -> system[name]?.isFrozenBy(app.mode) == false }.keys
)
