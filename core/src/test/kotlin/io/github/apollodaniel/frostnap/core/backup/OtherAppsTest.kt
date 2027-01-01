package io.github.apollodaniel.frostnap.core.backup

import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.settings.Settings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private const val GAME = "com.example.game"
private const val CHAT = "org.example.chat"
private const val MUSIC = "com.example.music"
private const val NEWS = "net.example.news_reader"
private const val OLD = "com.example.Old.app"

/**
 * The files follow what the code of each version writes, character by character, with invented apps. They were not saved by the
 * apps themselves. The names of the folders and of the files are the tags of the releases: v1.9.0, v1.10.0 and v1.11.0 of Hail,
 * and v1.10.8/92, v1.10.9/93 and v1.10.10/94 of EnforceDoze.
 */
class OtherAppsTest {
    private val hail = listOf("1.9.0", "1.10.0", "1.11.0")
    private val enforceDoze = listOf("1.10.8", "1.10.9", "1.10.10")

    private fun file(name: String) = checkNotNull(javaClass.getResource("/backup/$name")) { name }.readText()

    private fun Backup.names() = profiles.map { it.name to it.apps }

    @Test
    fun `the list that Hail copies becomes one profile`() {
        for (version in hail) {
            val backup = read(file("hail-$version/clipboard.txt"))
            assertEquals(BackupSource.HAIL, backup.source)
            assertEquals(listOf("Hail" to setOf(GAME, CHAT, MUSIC, NEWS, OLD)), backup.names(), version)
            assertEquals(setOf(Missing.HAIL_TAGS, Missing.HAIL_OPTIONS), backup.missing)
            assertEquals(listOf("Hail" to setOf(GAME)), read(file("hail-$version/clipboard-one.txt")).names(), version)
        }
    }

    @Test
    fun `each tag of Hail becomes a profile, in the order of its tabs`() {
        for (version in hail) {
            // Since 1.10 an app can have more than one tag.
            val main = if (version == "1.9.0") setOf(CHAT, MUSIC, NEWS) else setOf(GAME, CHAT, MUSIC, NEWS)
            val files = listOf(file("hail-$version/tags.json"), file("hail-$version/apps.json"))
            for (order in listOf(files, files.reversed())) {
                val backup = read(*order.toTypedArray())
                assertEquals(listOf("Padrão" to main, "Jogos/Games" to setOf(GAME, OLD)), backup.names(), version)
                assertEquals(setOf(Missing.HAIL_OPTIONS, Missing.HAIL_PINNED, Missing.HAIL_WHITELIST), backup.missing)
                assertEquals(2, backup.profiles.map { it.color }.toSet().size)
                assertTrue(backup.profiles.none { it.onScreenOff })
            }
        }
    }

    @Test
    fun `without the file of the tags, the profiles get a number`() {
        for (version in hail) {
            val backup = read(file("hail-$version/apps.json"))
            assertEquals(listOf("Hail -1843530262", "Hail"), backup.profiles.map { it.name })
            assertTrue(Missing.HAIL_TAG_NAMES in backup.missing)
        }
    }

    @Test
    fun `an app of Hail without a tag still comes in`() {
        for (app in listOf("""{"package":"$GAME"}""", """{"package":"$GAME","tags":[]}""")) {
            assertEquals(listOf("Hail" to setOf(GAME)), read("[$app]").names())
        }
        assertEquals(listOf("Hail" to setOf(GAME)), read("""[{"package":"$GAME"}]""", """[{"tag":" ","id":0}]""").names())
        assertEquals(emptyList<Any>(), read("[]").names())
    }

    @Test
    fun `EnforceDoze becomes Doze, its delay and a profile`() {
        for (version in enforceDoze) {
            val backup = read(file("enforcedoze-$version.json"))
            assertEquals(BackupSource.ENFORCEDOZE, backup.source)
            val options = Settings(
                doze = true,
                screenOffDelay = 90,
                waitForCharger = true,
                turnOff = setOf("wifi"),
                silentInDoze = setOf("net.example.news_reader")
            )
            assertEquals(options, backup.options(Settings()), version)
            val profile = backup.profiles.single()
            assertEquals(listOf("EnforceDoze" to setOf(GAME, CHAT, OLD)), backup.names())
            assertTrue(profile.onScreenOff && profile.untilScreenOn && profile.mode == FreezeMode.SUSPEND)
            val missing = setOf(Missing.MOTION_SENSORS, Missing.PERIODS, Missing.DOZE_TIMES)
            assertEquals(if (version == "1.10.10") missing + Missing.QUICK_DOZE else missing, backup.missing, version)
            assertEquals(emptySet<String>(), backup.unknown)
        }
    }

    @Test
    fun `a long delay becomes the longest here, and doze on the charger is missing`() {
        val backup = read(
            """{"app":"com.akylas.enforcedoze","version":1,"prefs":{"dozeEnterDelay":{"type":"int","value":1800},
            "disableWhenCharging":{"type":"boolean","value":false},"whitelistCurrentApp":{"type":"boolean","value":false}}}"""
        )
        assertEquals(Settings(doze = true, screenOffDelay = 300, keepOpenApp = false), backup.options(Settings()))
        assertEquals(setOf(Missing.WHILE_CHARGING), backup.missing)
    }

    @Test
    fun `an option that EnforceDoze gets later is shown by its name`() {
        val text = """{"app":"com.akylas.enforcedoze","version":1,"prefs":{"newThing":{"type":"long","value":5},
            "other":{"type":"float","value":1.5},"dozeAppBlockList":{"type":"stringSet","value":[]}}}"""
        val backup = read(text)
        assertEquals(setOf("newThing", "other"), backup.unknown)
        assertEquals(emptyList<Any>(), backup.names())
    }
}

internal fun read(vararg files: String): Backup {
    var id = 0
    return BackupReader.read(files.toList()) { "id${id++}" }
}
