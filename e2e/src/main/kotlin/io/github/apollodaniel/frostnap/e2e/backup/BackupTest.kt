package io.github.apollodaniel.frostnap.e2e.backup

import android.os.SystemClock
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Files
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Output
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** From a file, or a copied list, to the profiles and the settings. The files have the format of the other apps, and were not made by them. */
class BackupTest : E2eTest() {
    private val one = Sleeper(1)
    private val two = Sleeper(2)

    @Before
    fun prepare() {
        one.reset()
        two.reset()
        FILES.forEach(Files::delete)
        Frostnap.clearData()
        Frostnap.allowNotifications()
        Frostnap.openConnected()
    }

    @After
    fun clean() = FILES.forEach(Files::delete)

    @Test
    fun aListOfHail_becomesAProfile_andFreezesNothing() {
        Files.copy("""["${one.name}","${two.name}","com.example.gone"]""")
        openBackup()
        Frostnap.tap("pasteBackup")
        Frostnap.find("planned_Hail")
        Frostnap.find("missing_HAIL_TAGS")
        assertTrue("com.example.gone" in Frostnap.textOf("notInstalled"))
        // Nothing has changed yet.
        Frostnap.tap("back")
        Frostnap.tap("back")
        Frostnap.tap("back")
        Frostnap.find("noProfile")

        openBackup()
        Frostnap.tap("pasteBackup")
        import()
        Frostnap.find("profile_Hail")
        Frostnap.find("freezeProfile_Hail")
        assertFalse(one.isSuspended() || two.isSuspended())
    }

    @Test
    fun aFileOfEnforceDoze_bringsItsListAndItsDelay() {
        Files.write(
            ENFORCE_DOZE,
            """{"app":"com.akylas.enforcedoze","version":1,"prefs":{"dozeEnterDelay":{"type":"int","value":90},
            "turnOffWiFiInDoze":{"type":"boolean","value":true},"dozeAppBlockList":{"type":"stringSet","value":["${one.name}"]}}}"""
        )
        openBackup()
        Frostnap.tap("chooseBackup")
        Files.choose(ENFORCE_DOZE)
        Frostnap.find("planned_EnforceDoze")
        Frostnap.find("option_DOZE")
        Frostnap.find("option_DELAY")
        Frostnap.find("option_TURN_OFF")
        import()
        Frostnap.find("freezeProfile_EnforceDoze")
        assertFalse(one.isSuspended())
        Frostnap.tap("openSettings")
        Frostnap.waitUntilChosen("doze")
        Frostnap.waitUntilChosen("delay_90")
    }

    @Test
    fun aCopyOfFrostnap_bringsTheSameSettings() {
        Frostnap.createProfile("Games", listOf(one, two), listOf("onScreenOff"))
        Frostnap.turnOnDoze()
        Frostnap.tap("openSettings")
        Frostnap.tap("theme_dark")
        Frostnap.waitUntilChosen("theme_dark")
        Frostnap.tap("openBackup")
        Frostnap.tap("saveBackup")
        Files.save()
        Frostnap.find("backupMessage")
        Device.waitUntil("the copy") { Files.exists(OWN) }

        Frostnap.clearData()
        Frostnap.allowNotifications()
        Frostnap.openConnected()
        Frostnap.find("noProfile")
        openBackup()
        Frostnap.tap("chooseBackup")
        Files.choose(OWN)
        assertEquals("Suspend\nFreeze when the screen turns off", Frostnap.textOf("does_Games"))
        import()
        Device.waitUntil("both apps in the profile") { Frostnap.textOf("profileState_Games") == "2 apps" }
        Frostnap.tap("openSettings")
        for (choice in listOf("doze", "theme_dark")) Frostnap.waitUntilChosen(choice)
        // Saying that there is nothing new is the same as saying that everything is equal.
        Frostnap.tap("openBackup")
        Frostnap.tap("chooseBackup")
        Files.choose(OWN)
        Frostnap.find("importNothing")
    }

    @Test
    fun aBrokenFile_saysSoAndChangesNothing() {
        Files.write(BROKEN, """{"app":"io.github.apollodaniel.frostnap","format":1,"settings":{"doze":true,""")
        openBackup()
        Frostnap.tap("chooseBackup")
        Files.choose(BROKEN)
        assertEquals("The backup is damaged. Nothing changed.", Frostnap.textOf("backupMessage"))

        Files.copy("A shopping list")
        Frostnap.tap("pasteBackup")
        Device.waitUntil("the other message") {
            Frostnap.textOf("backupMessage") == "This is not a backup of Frostnap, Hail or EnforceDoze. Nothing changed."
        }
        Frostnap.tap("back")
        Frostnap.waitUntilChosen("theme_system")
        assertFalse(Frostnap.find("doze").isChecked)
        Frostnap.tap("back")
        Frostnap.find("noProfile")
    }

    @Test
    fun twoHundredApps_comeInWithinTwoSeconds() {
        openBackup()
        val times = List(3) { round ->
            Files.copy(List(200) { "\"com.example.crowd$round.n$it\"" }.joinToString(",", "[", "]"))
            val read = timed("pasteBackup", "applyImport")
            val applied = timed("applyImport", "importDone")
            Output.note("import.txt", "200 apps read in $read ms and applied in $applied ms")
            Frostnap.tap("back")
            Frostnap.tap("openBackup")
            read + applied
        }.sorted()
        assertTrue("The median of $times ms is too long", times[1] <= 2_000)
    }

    /** From the tap on one element until the other is there. */
    private fun timed(tap: String, until: String): Long {
        val button = Frostnap.findWhole(tap)
        val start = SystemClock.elapsedRealtime()
        button.click()
        Device.waitUntil(until) { Frostnap.hasTag(until) }
        return SystemClock.elapsedRealtime() - start
    }

    private fun openBackup() {
        Frostnap.tap("openSettings")
        Frostnap.tap("openBackup")
    }

    /** From what comes in to the home screen. */
    private fun import() {
        Frostnap.tap("applyImport")
        Frostnap.find("importDone")
        Frostnap.tap("back")
        Frostnap.tap("back")
    }

    private companion object {
        const val OWN = "frostnap.json"
        const val ENFORCE_DOZE = "enforcedoze_settings.json"
        const val BROKEN = "broken.json"
        val FILES = listOf(OWN, ENFORCE_DOZE, BROKEN)
    }
}
