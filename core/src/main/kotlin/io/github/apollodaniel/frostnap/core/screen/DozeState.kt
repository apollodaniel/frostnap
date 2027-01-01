package io.github.apollodaniel.frostnap.core.screen

/** The steps of deep Doze, by the names that `dumpsys deviceidle get deep` gives them. */
enum class DozeState {
    ACTIVE,
    INACTIVE,
    IDLE_PENDING,
    SENSING,
    LOCATING,

    /** Deep Doze. */
    IDLE,

    /** Inside deep Doze, but for a few moments the apps can work. */
    IDLE_MAINTENANCE,
    QUICK_DOZE_DELAY;

    /** A maintenance moment goes back to deep Doze by itself. */
    val isDeep: Boolean get() = this == IDLE || this == IDLE_MAINTENANCE

    companion object {
        /** The answer of an access that cannot read nor force Doze. It is no state, so [of] gives null for it. */
        const val UNAVAILABLE = "UNAVAILABLE"

        /** The answer has to be one whole name. Null for anything else, as when a version has a name of its own. */
        fun of(answer: String): DozeState? = entries.firstOrNull { it.name == answer.trim() }
    }
}
