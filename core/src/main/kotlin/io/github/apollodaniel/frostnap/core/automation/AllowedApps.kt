package io.github.apollodaniel.frostnap.core.automation

import kotlinx.serialization.Serializable

/**
 * An app that may start profiles. Android gives the access of an app to its user identifier, and a few apps share one, so
 * all the [packages] of it are allowed together. The [signers] are the SHA-256 of the certificates that signed them.
 */
@Serializable
data class AllowedApp(val packages: Set<String> = emptySet(), val signers: Set<String> = emptySet())

/** Who may start profiles from outside. */
@Serializable
data class AutomationSettings(val on: Boolean = false, val allowed: List<AllowedApp> = emptyList()) {
    /** In the place of whatever was allowed before with one of the same names. */
    fun allow(app: AllowedApp): AutomationSettings = copy(allowed = allowed.filter { it.packages.none(app.packages::contains) } + app)

    fun remove(app: AllowedApp): AutomationSettings = copy(allowed = allowed - app)

    fun allows(caller: Caller): Boolean = on && allowed.any(caller::isStill)
}

/** An app as Android describes it now. [pastSigners] are the ones that handed over to the one of today. */
data class Caller(val packages: Set<String>, val signers: Set<String>, val pastSigners: Set<String> = emptySet()) {
    /** An app of the same name made by someone else, or one more app behind the same identifier, is not the one that was allowed. */
    fun isStill(app: AllowedApp): Boolean = packages.isNotEmpty() && packages == app.packages &&
        signers.isNotEmpty() && (signers == app.signers || app.signers.singleOrNull() in pastSigners)

    fun toAllowed() = AllowedApp(packages, signers)
}
