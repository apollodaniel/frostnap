package io.github.apollodaniel.frostnap.doze

import io.github.apollodaniel.frostnap.access.ShizukuAccess

/** What Frostnap has around Doze. One of each, for as long as the app lives. */
class DozeParts(access: ShizukuAccess) {
    val exemptions = Exemptions(access.service)
}
