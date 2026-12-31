package io.github.apollodaniel.frostnap.core.freeze

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ProtectedAppsTest {
    private val protectedApps = ProtectedApps(
        SystemRoles(
            frostnap = "frostnap",
            shizuku = setOf("shizuku"),
            launchers = setOf("launcher"),
            keyboards = setOf("keyboard"),
            phones = setOf("phone"),
            accessibility = setOf("reader"),
            deviceAdmins = setOf("admin"),
            essential = setOf("installer")
        )
    )

    private fun reason(name: String, appId: Int = 10_100) = protectedApps.reasonFor(PackageFacts(name, appId))

    @Test
    fun `whoever does an essential job is protected, with the reason`() {
        val expected = mapOf(
            "frostnap" to Protection.FROSTNAP,
            "shizuku" to Protection.SHIZUKU,
            "launcher" to Protection.LAUNCHER,
            "keyboard" to Protection.KEYBOARD,
            "phone" to Protection.PHONE,
            "reader" to Protection.ACCESSIBILITY,
            "admin" to Protection.DEVICE_ADMIN,
            "installer" to Protection.ESSENTIAL,
            "com.android.systemui" to Protection.ESSENTIAL,
            "com.android.providers.media" to Protection.ESSENTIAL
        )
        assertEquals(expected, expected.mapValues { (name, _) -> reason(name) })
    }

    @Test
    fun `parts of Android are protected whatever their name`() {
        assertEquals(Protection.ESSENTIAL, reason("vendor.part", appId = 1001))
        assertEquals(Protection.ESSENTIAL, protectedApps.reasonFor(PackageFacts("always.on", 10_100, persistent = true)))
        assertEquals(Protection.ESSENTIAL, protectedApps.reasonFor(PackageFacts("mainline", 10_100, module = true)))
    }

    @Test
    fun `any other app can be frozen`() {
        assertNull(reason("game"))
        assertNull(reason("preinstalled.game", appId = 10_000))
    }
}
