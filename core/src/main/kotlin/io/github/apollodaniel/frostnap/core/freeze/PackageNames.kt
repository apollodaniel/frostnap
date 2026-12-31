package io.github.apollodaniel.frostnap.core.freeze

/** The names Android accepts for a package. Anything else never reaches a privileged call. */
object PackageNames {
    private const val MAX_LENGTH = 223
    private val pattern = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)*")

    fun isValid(name: String): Boolean = name.length <= MAX_LENGTH && pattern.matches(name)
}
