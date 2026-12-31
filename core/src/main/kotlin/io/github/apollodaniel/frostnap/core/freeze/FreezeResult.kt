package io.github.apollodaniel.frostnap.core.freeze

/** The answer of the privileged service. The code is what crosses between the two processes. */
enum class FreezeResult(val code: Int) {
    DONE(0),

    /** On the list of apps that are never frozen. */
    PROTECTED(1),

    /** Android was told not to suspend this app. See `OP_SYSTEM_EXEMPT_FROM_SUSPENSION`. */
    EXEMPT(2),
    NOT_INSTALLED(3),

    /** Android did not do it, and nothing was changed. */
    REFUSED(4)
    ;

    companion object {
        /** An unknown code is not a success. */
        fun of(code: Int): FreezeResult = entries.firstOrNull { it.code == code } ?: REFUSED
    }
}
