package io.github.apollodaniel.frostnap.core.automation

/** What another app can ask for. The names are in docs/automation.md, so they never change. */
enum class AutomationAction(val word: String) {
    FREEZE("freeze"),
    UNFREEZE("unfreeze"),
    STATE("state"),

    /** Shows the notification that opens the update window. It is about no profile. */
    UPDATE("update")
}

/** Something to do with one profile, whose identifier is empty for [AutomationAction.UPDATE]. There is no way to name an app. */
data class AutomationRequest(val action: AutomationAction, val profile: String) {
    companion object {
        fun of(action: String?, profile: String?): AutomationRequest? {
            val known = AutomationAction.entries.firstOrNull { it.word == action } ?: return null
            if (known == AutomationAction.UPDATE) return AutomationRequest(known, "").takeIf { profile.isNullOrEmpty() }
            return profile?.takeIf { it.isNotEmpty() }?.let { AutomationRequest(known, it) }
        }

        /** From an address such as `content://io.github.apollodaniel.frostnap.automation/freeze/ID`. */
        fun of(path: List<String>): AutomationRequest? = if (path.size in 1..2) of(path[0], path.getOrNull(1)) else null
    }
}

enum class AutomationResult(val word: String) {
    OK("ok"),

    /** The profile changed, but some of its apps did not. */
    PARTIAL("partial"),

    /** All that an app that is not allowed ever hears, whatever it asked. */
    REFUSED("refused"),
    BAD_REQUEST("bad_request"),
    UNKNOWN_PROFILE("unknown_profile"),

    /** Another change is on its way. */
    BUSY("busy"),

    /** Shizuku is missing, Android did not say which apps are in use, or there is no store or no permission for the notification. */
    NOT_READY("not_ready")
}

/** [frozen] is null when there is nothing to say about a profile. [failed] counts the apps that refused the change, without naming them. */
data class AutomationAnswer(val result: AutomationResult, val frozen: Boolean? = null, val failed: Int = 0) {
    /** In the order in which a table shows them. */
    fun toFields(): Map<String, String> = linkedMapOf(
        "result" to result.word,
        "state" to when (frozen) {
            true -> "frozen"
            false -> "free"
            null -> ""
        },
        "failed" to failed.toString()
    )
}
