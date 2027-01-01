package io.github.apollodaniel.frostnap.core.freeze

/** Remembers when each app was last in use, to find the ones that the person left. The times are in milliseconds, of any clock. */
class LastUse(private val limit: Long) {
    private val seen = mutableMapOf<String, Long>()

    /** The apps out of [opened] that have not been in use for the whole [limit]. One that was just opened counts as in use. */
    fun left(opened: Set<String>, inUse: Set<String>, now: Long): Set<String> {
        seen.keys.retainAll(opened)
        for (name in opened) if (name in inUse || name !in seen) seen[name] = now
        return opened.filter { now - seen.getValue(it) >= limit }.toSet()
    }
}
