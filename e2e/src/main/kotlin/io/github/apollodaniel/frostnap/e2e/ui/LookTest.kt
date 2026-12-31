package io.github.apollodaniel.frostnap.e2e.ui

import io.github.apollodaniel.frostnap.e2e.support.Accessibility
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Output
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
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
        Device.run("cmd uimode night ${if (night) "yes" else "no"}")
        Device.run("settings put system font_scale $fontScale")
        mirror(mirrored)
        // Android works out the direction when the language changes, so it changes twice.
        setLanguage("de")
        setLanguage(language)
        Frostnap.openConnected()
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

        Frostnap.tap("openSettings")
        checkScreen("settings", "dynamicColor")
        Frostnap.tap("back")

        Frostnap.tap("openAbout")
        checkScreen("about", "author")
    }

    /** Takes a picture, runs the accessibility checks, and makes sure the last element can be reached. */
    private fun checkScreen(name: String, last: String) {
        Frostnap.find(if (name == "home") "status_ready" else "back")
        Device.ui.waitForIdle()
        val theme = if (night) "dark" else "light"
        val file = File(Output.screens, "${name}_${language}_${theme}_$fontScale${if (mirrored) "_mirrored" else ""}.png")
        assertTrue("No picture of $name", Device.ui.takeScreenshot(file))
        val top = Accessibility.problems()

        val bounds = Frostnap.find(last).visibleBounds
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
        @JvmStatic
        @Parameterized.Parameters(name = "{0} night={1} font={2} mirrored={3}")
        fun cases(): List<Array<Any>> = buildList {
            for (language in listOf("en", "pt-BR")) {
                for (night in listOf(false, true)) {
                    for (font in listOf("1.0", "2.0")) add(arrayOf(language, night, font, false))
                }
            }
            add(arrayOf("en", false, "1.0", true))
        }
    }
}
