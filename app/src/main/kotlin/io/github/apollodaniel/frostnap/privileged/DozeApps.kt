package io.github.apollodaniel.frostnap.privileged

import android.util.Log
import io.github.apollodaniel.frostnap.core.doze.DozeExemptions
import io.github.apollodaniel.frostnap.core.doze.Exemption
import io.github.apollodaniel.frostnap.core.freeze.PackageNames

/** The apps that escape Doze. */
class DozeApps {
    fun exemptions(): Map<String, Exemption> = DozeExemptions.of(report("deviceidle", "whitelist"))

    /** Returns the list after the change. What came with the phone stays in it. */
    fun setExempt(name: String, exempt: Boolean): Map<String, Exemption> {
        val before = exemptions()
        if (!PackageNames.isValid(name) || before[name] == Exemption.SYSTEM || (name in before) == exempt) return before
        // The name is one argument, and only has letters, numbers, dots and underscores.
        val answer = report("deviceidle", "whitelist", (if (exempt) "+" else "-") + name)
        return exemptions().also { if ((name in it) != exempt) Log.w(PrivilegedService.TAG, "The list of Doze did not change: $answer") }
    }
}
