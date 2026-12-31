package io.github.apollodaniel.frostnap.core.freeze

/** Why an app can never be frozen. Without any of these, the phone may have no way to undo it. */
enum class Protection {
    FROSTNAP,
    SHIZUKU,
    LAUNCHER,
    KEYBOARD,
    PHONE,
    ACCESSIBILITY,
    DEVICE_ADMIN,
    ESSENTIAL
}

/** What the system says about an app that matters to protect it. */
data class PackageFacts(
    val name: String,
    val appId: Int,
    /** Android keeps it running all the time. */
    val persistent: Boolean = false,
    /** Part of Android that is updated on its own. */
    val module: Boolean = false
)

/** Who does the essential jobs of the phone at this moment. */
data class SystemRoles(
    val frostnap: String,
    /** Shizuku, or any app that takes its place. */
    val shizuku: Set<String> = emptySet(),
    val launchers: Set<String> = emptySet(),
    val keyboards: Set<String> = emptySet(),
    val phones: Set<String> = emptySet(),
    val accessibility: Set<String> = emptySet(),
    val deviceAdmins: Set<String> = emptySet(),
    /** The installer, the permission controller, the settings and the like, under the names of this phone. */
    val essential: Set<String> = emptySet()
)

class ProtectedApps(private val roles: SystemRoles) {
    fun reasonFor(app: PackageFacts): Protection? = when {
        app.name == roles.frostnap -> Protection.FROSTNAP
        app.name in roles.shizuku -> Protection.SHIZUKU
        app.name in roles.launchers -> Protection.LAUNCHER
        app.name in roles.keyboards -> Protection.KEYBOARD
        app.name in roles.phones -> Protection.PHONE
        app.name in roles.accessibility -> Protection.ACCESSIBILITY
        app.name in roles.deviceAdmins -> Protection.DEVICE_ADMIN
        app.name in roles.essential || app.name in ALWAYS || app.name.startsWith(PROVIDERS) -> Protection.ESSENTIAL
        app.appId < FIRST_APP_ID || app.persistent || app.module -> Protection.ESSENTIAL
        else -> null
    }

    private companion object {
        /** Android gives the numbers below this one to its own parts. */
        const val FIRST_APP_ID = 10_000

        /** The contacts, the media, the downloads and other data that every app reads. */
        const val PROVIDERS = "com.android.providers."
        val ALWAYS = setOf("android", "com.android.shell", "com.android.systemui", "com.android.settings")
    }
}
