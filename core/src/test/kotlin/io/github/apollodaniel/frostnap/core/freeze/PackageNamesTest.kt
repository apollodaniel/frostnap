package io.github.apollodaniel.frostnap.core.freeze

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PackageNamesTest {
    @Test
    fun `accepts the names of real packages`() {
        listOf("android", "com.android.shell", "com.example.App_2", "org.x.n1").forEach { assertTrue(PackageNames.isValid(it), it) }
    }

    @Test
    fun `refuses everything else`() {
        val bad =
            listOf("", " ", ".", "a.", ".a", "a..b", "1a.b", "a.1b", "a b", "a;id", "a.b\n", "\$(id)", "a/b", "--user", "a.b-c", "á.b")
        bad.forEach { assertFalse(PackageNames.isValid(it), it) }
        assertFalse(PackageNames.isValid("a".repeat(224)))
    }
}
