package io.github.apollodaniel.frostnap.privileged

import android.util.Log
import io.github.apollodaniel.frostnap.core.doze.Distractions
import io.github.apollodaniel.frostnap.core.doze.DozeExemptions
import io.github.apollodaniel.frostnap.core.doze.Exemption
import io.github.apollodaniel.frostnap.core.freeze.PackageNames

/** What Doze means for each app: the ones that escape it, and the ones whose notifications wait for its end. */
class DozeApps(private val system: SystemCalls) {
    fun exemptions(): Map<String, Exemption> = DozeExemptions.of(report("deviceidle", "whitelist"))

    /** Returns the list after the change. What came with the phone stays in it. */
    fun setExempt(name: String, exempt: Boolean): Map<String, Exemption> {
        val before = exemptions()
        if (!PackageNames.isValid(name) || before[name] == Exemption.SYSTEM || (name in before) == exempt) return before
        // The name is one argument, and only has letters, numbers, dots and underscores.
        val answer = report("deviceidle", "whitelist", (if (exempt) "+" else "-") + name)
        return exemptions().also { if ((name in it) != exempt) Log.w(PrivilegedService.TAG, "The list of Doze did not change: $answer") }
    }

    fun distractions(names: Array<String>): IntArray = names.map(::distractionsOf).toIntArray()

    /** Sets a number for each app, in as few calls as possible. */
    fun setDistractions(wanted: Map<String, Int>) {
        wanted.entries.groupBy({ it.value }, { it.key }).forEach { (flags, names) -> system.setDistractions(names.toTypedArray(), flags) }
    }

    /** Also when root hid it. */
    private fun isInstalled(name: String) = system.appInfo(name) != null || system.hiddenAppInfo(name) != null

    /** An app that is there and has no number is a report that did not end, and not an app without restrictions. */
    private fun distractionsOf(name: String): Int = if (PackageNames.isValid(name) && isInstalled(name)) {
        Distractions.of(report("package", name)).also { check(it != Distractions.UNKNOWN) { "No restrictions in the report of $name" } }
    } else {
        Distractions.UNKNOWN
    }
}
