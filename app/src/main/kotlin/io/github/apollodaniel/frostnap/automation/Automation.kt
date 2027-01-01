package io.github.apollodaniel.frostnap.automation

import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.automation.AutomationAction
import io.github.apollodaniel.frostnap.core.automation.AutomationAnswer
import io.github.apollodaniel.frostnap.core.automation.AutomationRequest
import io.github.apollodaniel.frostnap.core.automation.AutomationResult
import io.github.apollodaniel.frostnap.core.automation.Caller
import io.github.apollodaniel.frostnap.freeze.FreezeActions
import io.github.apollodaniel.frostnap.freeze.Freezer
import io.github.apollodaniel.frostnap.settings.SettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex

/** Answers the other apps. Whoever is not allowed always gets the same answer, before anything else is looked at. */
class Automation(
    private val settings: SettingsStore,
    private val freezer: Freezer,
    private val actions: FreezeActions,
    private val awaitAccess: suspend () -> AccessState,
    private val remind: suspend () -> Boolean
) {
    /** One change at a time. The others are told to come back, so many requests never pile up. */
    private val turn = Mutex()

    /** [who] asks Android, which is not worth it while nobody is allowed. */
    suspend fun answer(request: AutomationRequest?, who: () -> Caller?): AutomationAnswer {
        val automation = settings.settings.first().automation
        if (!automation.on || automation.allowed.isEmpty()) return REFUSED
        val caller = who()?.takeIf(automation::allows) ?: return REFUSED
        if (request == null) return AutomationAnswer(AutomationResult.BAD_REQUEST)
        if (request.action == AutomationAction.UPDATE) {
            if (freezer.windowOpen.first()) return AutomationAnswer(AutomationResult.BUSY)
            return AutomationAnswer(if (remind()) AutomationResult.OK else AutomationResult.NOT_READY)
        }
        if (settings.settings.first().profiles.none { it.id == request.profile }) return AutomationAnswer(AutomationResult.UNKNOWN_PROFILE)
        if (request.action == AutomationAction.STATE) return about(request, AutomationResult.OK)
        if (!turn.tryLock()) return about(request, AutomationResult.BUSY)
        return try {
            change(request, caller)
        } finally {
            turn.unlock()
        }
    }

    private suspend fun change(request: AutomationRequest, caller: Caller): AutomationAnswer {
        val freeze = request.action == AutomationAction.FREEZE
        if (awaitAccess() !is AccessState.Ready) return about(request, AutomationResult.NOT_READY)
        // The same care as with the charger: the person did not ask for it at this moment, and may be using one of the apps.
        val inUse = if (freeze) freezer.inUse() ?: return about(request, AutomationResult.NOT_READY) else emptySet()
        // The wait can take seconds, and the permission may have been taken back, or the profile deleted.
        val now = settings.settings.first()
        if (!now.automation.allows(caller)) return REFUSED
        val profile = now.profiles.firstOrNull { it.id == request.profile } ?: return AutomationAnswer(AutomationResult.UNKNOWN_PROFILE)
        // The store may be updating these apps right now. They freeze when the window closes.
        if (freeze && freezer.holdForWindow(setOf(profile.id))) return about(request, AutomationResult.OK)
        val failed = actions.changeProfile(profile, freeze, skip = inUse)?.failed ?: return about(request, AutomationResult.BUSY)
        return about(request, if (failed.isEmpty()) AutomationResult.OK else AutomationResult.PARTIAL, failed.size)
    }

    private suspend fun about(request: AutomationRequest, result: AutomationResult, failed: Int = 0) =
        AutomationAnswer(result, frozen = request.profile in freezer.active(), failed)

    private companion object {
        val REFUSED = AutomationAnswer(AutomationResult.REFUSED)
    }
}
