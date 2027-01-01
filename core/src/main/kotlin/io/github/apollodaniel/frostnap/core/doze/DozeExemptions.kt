package io.github.apollodaniel.frostnap.core.doze

import io.github.apollodaniel.frostnap.core.freeze.PackageNames

/** Who put an app in the list of the ones that escape Doze. */
enum class Exemption {
    /** It came with the phone, and stays. */
    SYSTEM,

    /** Added by the person, here or in the settings of Android. */
    USER
}

object DozeExemptions {
    /**
     * Reads `dumpsys deviceidle whitelist`, with lines as `user,com.example.chat,10123`. The ones marked `system-excidle` only
     * escape other limits, and sleep in Doze as any app.
     */
    fun of(report: String): Map<String, Exemption> {
        val found = report.lineSequence().map { it.trim().split(',') }
            .filter { it.size == 3 && PackageNames.isValid(it[1]) }
            .groupBy({ it[0] }, { it[1] })
        return found["user"].orEmpty().associateWith { Exemption.USER } + found["system"].orEmpty().associateWith { Exemption.SYSTEM }
    }
}
