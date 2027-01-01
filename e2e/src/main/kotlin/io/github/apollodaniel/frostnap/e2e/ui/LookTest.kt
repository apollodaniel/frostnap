package io.github.apollodaniel.frostnap.e2e.ui

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import io.github.apollodaniel.frostnap.e2e.support.Accessibility
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.Doze
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Files
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Output
import io.github.apollodaniel.frostnap.e2e.support.Radio
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import io.github.apollodaniel.frostnap.e2e.support.Status
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Every screen, in each language, theme and text size. The mirrored case uses the developer option
 * that turns the layout around, as in languages written from right to left.
 */
@RunWith(Parameterized::class)
class LookTest(private val language: String, private val night: Boolean, private val fontScale: String, private val mirrored: Boolean) :
    E2eTest() {
    /** All the screens in one test, and with large text each of them is long. */
    override val limitMinutes get() = 10L

    private val free = Sleeper(1)
    private val frozen = Sleeper(2)

    @Before
    fun prepare() {
        free.reset()
        frozen.reset()
        // Not by Frostnap, so that the list has both kinds of line without another tap.
        Sleeper(3).run {
            reset()
            suspendOutside()
        }
        // Without a store, the settings do not show the part about the updates.
        Sleeper.store.install()
        Device.run("cmd uimode night ${if (night) "yes" else "no"}")
        Device.run("settings put system font_scale $fontScale")
        mirror(mirrored)
        // Android works out the direction when the language changes, so it changes twice.
        setLanguage("de")
        setLanguage(language)
        Frostnap.allowNotifications()
        Frostnap.openConnected()
        val tab = if (language == "en") "Profiles" else "Perfis"
        assertTrue("The app is not in $language", Frostnap.has(By.text(tab)))
        // The profile of the case before serves this one too.
        Device.waitUntil("the profiles") { Frostnap.hasTag("profile_$PROFILE") || Frostnap.hasTag("noProfile") }
        if (Frostnap.hasTag("noProfile")) {
            Frostnap.turnOnDoze()
            Frostnap.turnOnReminder()
            Frostnap.turnOff(listOf(Radio.LOCATION))
            Frostnap.createProfile(PROFILE, listOf(free, frozen), listOf("onScreenOff", "untilScreenOn", "belowBattery"))
            turnScreenOffAndOn()
            // The services of Google can cover the app with a warning that the location was off.
            Frostnap.openConnected()
        }
        Frostnap.search(frozen.label)
        Frostnap.tap("freeze_${frozen.name}")
        Frostnap.waitForFrozen(frozen)
        // The notice with the undo covers part of a line, and the checks would take that line for a small target.
        Frostnap.openConnected()
    }

    @After
    fun restore() {
        Device.run("cmd uimode night no")
        Device.run("settings put system font_scale 1.0")
        mirror(false)
        setLanguage("en")
        Sleeper.store.uninstall()
    }

    @Test
    fun everyScreen_isReadableAndAccessible() {
        Frostnap.search("Sleeper")
        Frostnap.waitForFrozen(frozen)
        checkScreen("home", "app_${free.name}")
        assertEquals("The layout is mirrored", mirrored, actionsAreOnTheLeft())

        Frostnap.tap("app_${free.name}")
        checkScreen("app", "disable")
        Frostnap.tap("back")
        Frostnap.tap("app_${frozen.name}")
        Frostnap.find("openForNow")
        checkScreen("frozen", "pinApp")
        Frostnap.tap("back")

        Frostnap.tap("tab_profiles")
        checkScreen("profiles", "newProfile")
        Frostnap.tap("profile_$PROFILE")
        checkScreen("profile", "app_${frozen.name}")
        Frostnap.tap("deleteProfile")
        checkScreen("delete", "confirm")
        Frostnap.tap("cancel")
        Frostnap.tap("editProfile")
        checkScreen("editor", "systemApps")
        Frostnap.tap("back")
        Frostnap.tap("editProfile")
        if (!Frostnap.find("onScreenOff").isChecked) Frostnap.tap("onScreenOff")
        Frostnap.find("aggressiveDoze")
        checkScreen("saver", "systemApps")
        Frostnap.tap("back")
        Frostnap.tap("back")

        Frostnap.tap("openSettings")
        checkScreen("settings", "dynamicColor")
        Frostnap.tap("updateTime")
        checkScreen("time", "saveTime")
        Device.ui.pressBack()
        // In the middle, where the check of the whole screen does not stop.
        Frostnap.tap("back")
        Frostnap.tap("openSettings")
        Frostnap.find("waitForMusic")
        checkScreen("exceptions", "keepOpenApp")
        // The check leaves the list at the end, where the line of the history may be under the title.
        Frostnap.tap("back")
        Frostnap.tap("openSettings")
        Frostnap.tap("openHistory")
        Frostnap.find("runTurnedOff")
        checkScreen("history", "runDoze")
        Frostnap.tap("back")
        Frostnap.tap("openAutomation")
        Frostnap.tap("allowApp")
        Frostnap.type("search", free.label)
        checkScreen("allow", "allow_${free.name}")
        Frostnap.tap("allow_${free.name}")
        checkScreen("question", "confirm")
        Frostnap.tap("confirm")
        checkScreen("automation", "copy_$PROFILE")
        Frostnap.tap("back")
        for ((name, last) in listOf("exempt" to "systemApps", "silent" to "systemApps", "stats" to "statsNote")) {
            Frostnap.tap("open${name.replaceFirstChar(Char::uppercase)}")
            checkScreen(name, last)
            Frostnap.tap("back")
        }
        Frostnap.tap("openBackup")
        checkScreen("backup", "pasteBackup")
        Files.copy("""["${free.name}","com.example.gone"]""")
        Frostnap.tap("pasteBackup")
        checkScreen("import", "notInstalled")
        Frostnap.tap("back")
        Frostnap.tap("back")
        Frostnap.tap("openAccess")
        checkScreen("access", "accessChange")
        Frostnap.tap("back")
        Frostnap.tap("back")

        Frostnap.tap("openSettings")
        Frostnap.tap("openAccess")
        Frostnap.tap("access_owner")
        checkScreen("owner", "copyCommand")
        repeat(3) { Frostnap.tap("back") }

        Frostnap.tap("openAbout")
        checkScreen("about", "author")
        Frostnap.tap("back")

        Shizuku.stop()
        Frostnap.waitForStatus(Status.NOT_RUNNING)
        checkScreen("stopped", "primaryAction")
        Frostnap.openConnected()

        // Once is enough, where the texts take the most room.
        if (language != "en" && fontScale != "1.0" && !night) {
            Frostnap.tap("profile_$PROFILE")
            Frostnap.tap("deleteProfile")
            Frostnap.tap("confirm")
            checkScreen("empty", "newProfile")
        }
        // Without the profile, the next case has to make it again. Here that is rare, and it covers the longest texts.
        if (mirrored || (fontScale != "1.0" && !night)) checkFirstUse()
    }

    private fun checkFirstUse() {
        Frostnap.clearData()
        // Shizuku remembers the permission while it runs, and Android forgets the language.
        Shizuku.revoke()
        setLanguage(language)
        Frostnap.open(skipFirstUse = false)
        checkScreen("first_access", "access_shizuku")
        Frostnap.tap("access_shizuku")
        Shizuku.allow()
        Frostnap.waitForStatus(Status.READY)
        checkScreen("first_check", "continue")
        Frostnap.tap("continue")
        Frostnap.find("profileName")
        checkScreen("first_profile", "choose_${free.name}")
    }

    /** So that the history has something to show. */
    private fun turnScreenOffAndOn() {
        val apps = listOf(free, frozen)
        Doze.screenOff()
        Device.waitUntil("the apps to be frozen") { apps.all { it.isSuspended() } }
        // It comes after the apps, and the screen would stop it.
        Device.waitUntil("the location to be off") { Radio.LOCATION.isAsleep() }
        Doze.screenOn()
        Device.waitUntil("the apps to be free") { apps.none { it.isSuspended() } }
    }

    /** Takes a picture, runs the accessibility checks, and makes sure the last element can be reached. */
    private fun checkScreen(name: String, last: String) {
        Frostnap.find(
            when (name) {
                in HOME -> "status_ready"

                "first_access" -> "skipFirstUse"

                "stopped" -> Status.NOT_RUNNING.tag

                // A window over the screen, without its back button.
                in QUESTIONS -> last

                else -> "back"
            }
        )
        Device.ui.waitForIdle()
        // The elements are known before they are drawn, and the picture would still have the screen of before.
        SystemClock.sleep(300)
        val theme = if (night) "dark" else "light"
        val file = File(Output.screens, "${name}_${language}_${theme}_$fontScale${if (mirrored) "_mirrored" else ""}.png")
        assertTrue("No picture of $name", Device.ui.takeScreenshot(file))
        val top = Accessibility.problems()

        val bounds = Frostnap.findWhole(last).visibleBounds
        assertTrue(
            "$last is outside the screen: $bounds",
            bounds.left >= 0 && bounds.right <= Device.ui.displayWidth && bounds.height() > 0
        )
        val bottom = Accessibility.problems()
        assertEquals("Accessibility problems in $name", emptyList<String>(), (top + bottom).distinct())
    }

    private fun setLanguage(tag: String) {
        Device.run("cmd locale set-app-locales ${Device.target} --user 0 --locales $tag")
    }

    private fun mirror(on: Boolean) {
        Device.run("setprop debug.force_rtl $on")
    }

    private fun actionsAreOnTheLeft(): Boolean = Frostnap.find("openAbout").visibleCenter.x < Device.ui.displayWidth / 2

    companion object {
        private const val PROFILE = "Games"
        private val HOME = listOf("home", "profiles", "empty")
        private val QUESTIONS = listOf("delete", "time", "question")

        @BeforeClass
        @JvmStatic
        fun withoutProfiles() = Frostnap.clearData()

        /** With a part, only its half: the two run at the same time on two devices. */
        @Parameterized.Parameters(name = "{0} night={1} font={2} mirrored={3}")
        @JvmStatic
        fun cases(): List<Array<Any>> {
            val all: List<Array<Any>> = buildList {
                for (language in listOf("en", "pt-BR")) {
                    for (night in listOf(false, true)) {
                        for (font in listOf("1.0", "2.0")) add(arrayOf(language, night, font, false))
                    }
                }
                add(arrayOf("en", false, "1.0", true))
            }
            val part = InstrumentationRegistry.getArguments().getString("part") ?: return all
            val (english, rest) = all.partition { (language, _, _, mirrored) -> language == "en" && mirrored == false }
            return mapOf("en" to english, "pt" to rest).getValue(part)
        }
    }
}
