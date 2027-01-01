package io.github.apollodaniel.frostnap.core.backup

import io.github.apollodaniel.frostnap.core.settings.Settings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/** Files that cannot be used. None of them gives a backup, so nothing can be applied. */
class BackupReaderTest {
    private fun problemOf(vararg files: String) =
        assertThrows(BackupException::class.java, { read(*files) }, files.joinToString().take(200)).problem

    private fun enforceDoze(options: String, version: String = "1") =
        """{"app":"com.akylas.enforcedoze","version":$version,"prefs":{$options}}"""

    private fun own(settings: String, format: String = "1") =
        """{"app":"io.github.apollodaniel.frostnap","format":$format,"settings":$settings}"""

    @Test
    fun `a file of something else is unknown`() {
        val others = listOf(
            "", "hello", "null", "42", "PK\u0003\u0004\uFFFD\u0000", "<map><string name=\"a\">b</string></map>", "{}",
            """{"app":"com.example.other","version":1,"prefs":{}}""", """{"app":1}""", "[1,2]", "[null]", """[{"name":"x"}]""",
            """["com.example.game",1]""", """[{"package":"com.example.game"},"com.example.chat"]""", "com.example.game com.example.chat"
        )
        for (text in others) assertEquals(BackupProblem.UNKNOWN, problemOf(text), text)
        assertEquals(BackupProblem.UNREADABLE, problemOf())
    }

    @Test
    fun `a backup that ends in the middle is damaged`() {
        val whole = backupOf(Settings(doze = true))
        for (length in listOf(1, whole.length / 3, whole.length - 1)) {
            assertEquals(BackupProblem.DAMAGED, problemOf(whole.take(length)))
        }
        assertEquals(BackupProblem.DAMAGED, problemOf("""["com.example.game","""))
    }

    @Test
    fun `a wrong value anywhere condemns a file of Hail`() {
        val app = """"package":"com.example.game""""
        val wrong = listOf(
            """["com.example.game; reboot"]""", """["../../etc"]""", """["${"a".repeat(300)}"]""", """[{"package":5}]""",
            """[{$app,"tag":"0"}]""", """[{$app,"tag":1.5}]""", """[{$app,"tag":99999999999}]""", """[{$app,"tags":3}]""",
            """[{$app,"tags":[null]}]""", """[{$app,"pinned":"yes"}]""", """[{$app,"whitelisted":{}}]"""
        )
        for (text in wrong) assertEquals(BackupProblem.DAMAGED, problemOf(text), text.take(100))
        assertEquals(BackupProblem.DAMAGED, problemOf("""[{$app}]""", """[{"tag":3,"id":0}]"""))
    }

    @Test
    fun `a wrong value anywhere condemns a file of EnforceDoze`() {
        val wrong = listOf(
            """"dozeEnterDelay":{"type":"int","value":-1}""", """"dozeEnterDelay":{"type":"int","value":999999}""",
            """"dozeEnterDelay":{"type":"string","value":"30"}""", """"dozeEnterDelay":{"type":"int","value":"30"}""",
            """"turnOffWiFiInDoze":{"type":"int","value":1}""", """"turnOffWiFiInDoze":{"type":"boolean","value":1}""",
            """"notificationBlockList":{"type":"boolean","value":true}""", """"dozeAppBlockList":{"type":"stringSet","value":"a.b"}""",
            """"dozeAppBlockList":{"type":"stringSet","value":[1]}""", """"dozeAppBlockList":{"type":"stringSet","value":["a b"]}""",
            """"dozeAppBlockList":{"type":"boolean","value":true}""", """"new":{"type":"date","value":1}""", """"new":{"type":"int"}""",
            """"new":{"type":"int","value":[]}""", """"new":{"type":"string","value":5}""", """"new":5"""
        )
        for (option in wrong) assertEquals(BackupProblem.DAMAGED, problemOf(enforceDoze(option)), option)
        assertEquals(BackupProblem.DAMAGED, problemOf("""{"app":"com.akylas.enforcedoze","prefs":{}}"""))
        assertEquals(BackupProblem.DAMAGED, problemOf("""{"app":"com.akylas.enforcedoze","version":1,"prefs":[]}"""))
    }

    @Test
    fun `a wrong value anywhere condemns a file of Frostnap`() {
        val wrong = listOf(
            "[]", """{"screenOffDelay":-5}""", """{"screenOffDelay":999999}""", """{"screenOffDelay":"long"}""", """{"updateTime":1440}""",
            """{"doze":{}}""", """{"profiles":[{"id":"1"}]}""", """{"profiles":[{"id":"1","name":" "}]}""",
            """{"profiles":[{"id":"","name":"A"}]}""",
            """{"profiles":[{"id":"1","name":"A"},{"id":"1","name":"B"}]}""", """{"profiles":[{"id":"1","name":"A","apps":["a b"]}]}"""
        )
        for (settings in wrong) assertEquals(BackupProblem.DAMAGED, problemOf(own(settings)), settings)
        assertEquals(BackupProblem.DAMAGED, problemOf("""{"app":"io.github.apollodaniel.frostnap"}"""))
    }

    @Test
    fun `a newer format is not guessed`() {
        assertEquals(BackupProblem.NEWER, problemOf(enforceDoze("", version = "2")))
        assertEquals(BackupProblem.NEWER, problemOf(own("{}", format = "2")))
    }

    @Test
    fun `files that do not belong together are refused`() {
        val apps = """[{"package":"com.example.game","tag":1}]"""
        val tags = """[{"tag":"Games","id":1}]"""
        val list = """["com.example.game"]"""
        assertEquals(BackupProblem.ONLY_TAGS, problemOf(tags))
        for (files in listOf(listOf(apps, apps), listOf(tags, tags), listOf(list, tags), listOf(list, list), listOf(apps, own("{}")))) {
            assertEquals(BackupProblem.MIXED, problemOf(*files.toTypedArray()))
        }
    }

    @Test
    fun `a huge file, or one with a thousand levels, ends with a message`() {
        assertEquals(BackupProblem.TOO_BIG, problemOf(" ".repeat(BackupReader.MAX_BYTES + 1)))
        val half = " ".repeat(BackupReader.MAX_BYTES / 2 + 1)
        assertEquals(BackupProblem.TOO_BIG, problemOf(half, half))
        val most = BackupReader.MAX_BYTES / 2 - 100
        for (deep in listOf("[".repeat(most), "[".repeat(most) + "]".repeat(most))) {
            assertEquals(BackupProblem.DAMAGED, problemOf(deep))
            assertEquals(BackupProblem.DAMAGED, problemOf(enforceDoze(""""new":{"type":"int","value":$deep}""")))
            assertEquals(BackupProblem.DAMAGED, problemOf(own("""{"new":$deep}""")))
        }
    }

    @Test
    fun `brackets in a name are not levels`() {
        val name = "\\\"" + "[{".repeat(50)
        val backup = read("""[{"package":"com.example.game","tag":1}]""", """[{"tag":"$name","id":1}]""")
        assertEquals("\"" + "[{".repeat(50), backup.profiles.single().name)
    }
}
