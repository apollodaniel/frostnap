package io.github.apollodaniel.frostnap.core.backup

import io.github.apollodaniel.frostnap.core.automation.AllowedApp
import io.github.apollodaniel.frostnap.core.automation.AutomationSettings
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.profiles.ProfileColor
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.core.settings.ThemeMode
import java.time.Duration
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTimeout
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ImportPlanTest {
    private val games = Profile("1", "Games", ProfileColor.PINK, FreezeMode.DISABLE, setOf("com.example.game"), onScreenOff = true)
    private val work = Profile("2", "Work", apps = setOf("com.example.mail", "com.example.chat"), untilScreenOn = true)
    private val full = Settings(
        theme = ThemeMode.DARK,
        dynamicColor = false,
        profiles = listOf(games, work),
        doze = true,
        screenOffDelay = 300,
        updateReminder = true,
        updateTime = 75,
        tileProfile = "1",
        waitForMusic = true,
        waitForSharing = true,
        waitForCharger = true,
        keepOpenApp = false,
        turnOff = setOf("wifi", "battery_saver"),
        silentInDoze = setOf("com.example.chat")
    )

    private fun Backup.plan(now: Settings, active: Set<String> = emptySet()) = plan(now, active, installed = emptySet())

    private fun ImportPlan.fates() = profiles.map { it.profile.name to it.fate }

    @Test
    fun `exporting and importing gives the same settings`() {
        for (settings in listOf(full, Settings())) assertEquals(settings, read(backupOf(settings)).plan(Settings()).settings)
        val plan = read(backupOf(full)).plan(Settings())
        assertEquals(ChangedOption.entries.toSet() - ChangedOption.OTHER, plan.options)
        assertEquals(listOf("Games" to ProfileFate.NEW, "Work" to ProfileFate.NEW), plan.fates())
    }

    @Test
    fun `the file says who wrote it and in which format, and may have fields of a later version`() {
        val root = Json.parseToJsonElement(backupOf(full)).jsonObject
        assertEquals(setOf("app", "format", "settings"), root.keys)
        val later = backupOf(full).replaceFirst("{", "{\"more\":[1],").replace("\"theme\"", "\"radios\":{\"wifi\":true},\"theme\"")
        assertEquals(full, read(later).plan(Settings()).settings)
    }

    @Test
    fun `a file does not let automation apps in, nor out`() {
        val mine = AutomationSettings(on = true, allowed = listOf(AllowedApp(setOf("com.example.mine"), setOf("aa"))))
        val other = AutomationSettings(on = true, allowed = listOf(AllowedApp(setOf("com.example.other"), setOf("bb"))))
        val file = backupOf(full.copy(automation = other))
        assertFalse("com.example.other" in file)
        // As somebody could write it by hand.
        val written = file.replaceFirst("\"theme\"", "\"automation\":${Json.encodeToString(other)},\"theme\"")
        assertEquals(mine, read(written).plan(Settings(automation = mine)).settings.automation)
        assertEquals(AutomationSettings(), read(written).plan(Settings()).settings.automation)
    }

    @Test
    fun `importing what is already there changes nothing`() {
        val plan = read(backupOf(full)).plan(full, active = setOf("1"))
        assertTrue(plan.changesNothing)
        assertEquals(full, plan.settings)
        assertEquals(listOf(ProfileFate.SAME, ProfileFate.SAME), plan.profiles.map { it.fate })
    }

    @Test
    fun `a profile that is active stays as it is, and one that is not in the file stays too`() {
        val changed = full.copy(
            theme = ThemeMode.LIGHT,
            profiles = listOf(Profile("3", "Later"), work.copy(apps = emptySet()), games.copy(mode = FreezeMode.SUSPEND))
        )
        val plan = read(backupOf(full)).plan(changed, active = setOf("1"))
        assertEquals(listOf("Games" to ProfileFate.KEPT, "Work" to ProfileFate.REPLACES), plan.fates())
        assertEquals(listOf(games.copy(mode = FreezeMode.SUSPEND), work, Profile("3", "Later")), plan.settings.profiles)
        assertEquals(setOf(ChangedOption.THEME), plan.options)
        assertFalse(plan.changesNothing)
    }

    @Test
    fun `what comes from another app is added, once, with a name of its own`() {
        val backup = read("""["com.example.game","com.example.chat"]""")
        val now = full.copy(profiles = listOf(games.copy(name = "Hail"), work.copy(name = "Hail 2")))
        val plan = backup.plan(now, active = setOf("1"))
        assertEquals(now.profiles, plan.settings.profiles.take(2))
        assertEquals("Hail 3", plan.settings.profiles.last().name)
        assertEquals(emptySet<ChangedOption>(), plan.options)

        val again = backup.plan(plan.settings)
        assertTrue(again.changesNothing)
        assertEquals(plan.settings, again.settings)
    }

    @Test
    fun `two tags with the same name become two profiles`() {
        val backup = read("""[{"package":"a.b","tags":[1]},{"package":"a.c","tags":[2]}]""", """[{"tag":"X","id":1},{"tag":"X","id":2}]""")
        assertEquals(listOf("X", "X 2"), backup.plan(Settings()).settings.profiles.map { it.name })
    }

    @Test
    fun `what is not installed is told, and stays in the profile`() {
        val plan = read(
            """["com.example.game","com.example.chat"]"""
        ).plan(Settings(), emptySet(), setOf("com.example.chat", "com.example.mail"))
        assertEquals(setOf("com.example.game"), plan.notInstalled)
        assertEquals(setOf("com.example.game", "com.example.chat"), plan.settings.profiles.single().apps)
    }

    @Test
    fun `200 apps take much less than 2 seconds`() {
        val names = List(200) { "com.example.crowd.n$it" }
        val apps = names.joinToString(",", "[", "]") { """{"package":"$it","pinned":false,"whitelisted":false,"tags":[0,1]}""" }
        val tags = """[{"tag":"All","id":0},{"tag":"Again","id":1}]"""
        val many = full.copy(profiles = listOf(games.copy(apps = names.toSet())))
        assertTimeout(Duration.ofSeconds(2)) {
            assertEquals(200, read(names.joinToString(",", "[", "]") { "\"$it\"" }).plan(Settings()).notInstalled.size)
            assertEquals(listOf(200, 200), read(apps, tags).plan(Settings()).settings.profiles.map { it.apps.size })
            assertEquals(many, read(backupOf(many)).plan(Settings()).settings)
        }
    }
}
