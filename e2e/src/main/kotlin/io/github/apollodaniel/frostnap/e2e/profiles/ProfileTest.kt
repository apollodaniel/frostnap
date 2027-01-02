package io.github.apollodaniel.frostnap.e2e.profiles

import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** What a person does with a group of apps, checked against what Android says about each one. */
open class ProfileTest : E2eTest() {
    private val game = Sleeper(1)
    private val chat = Sleeper(2)
    private val mail = Sleeper(3)
    private val all = listOf(game, chat, mail)

    @Before
    fun freshStart() {
        all.forEach { it.reset() }
        Frostnap.clearData()
        Frostnap.openConnected()
    }

    @Test
    fun oneTap_freezesAndUnfreezesAll() {
        Frostnap.createProfile("Games", all)
        freeze("Games", all)
        Frostnap.reopen()
        unfreeze("Games", free = all)
        all.forEach { assertEquals("default", it.background()) }
        game.wake()
    }

    @Test
    fun anotherProfile_changesOnlyWhatIsDifferent() {
        Frostnap.createProfile("Games", listOf(game, chat))
        Frostnap.createProfile("Work", listOf(chat, mail))
        Frostnap.find("chosenNone")
        freeze("Games", listOf(game, chat))
        freeze("Work", listOf(chat, mail))
        Frostnap.find("chooseProfile_Games")
        assertFalse("Only the first one asked for it", game.isSuspended())
        unfreeze("Work", free = all)
        Frostnap.find("chosenNone")
    }

    @Test
    fun deletedProfile_leavesItsAppsUsable() {
        Frostnap.createProfile("Games", listOf(game, chat))
        freeze("Games", listOf(game, chat))
        Frostnap.tap("profile_Games")
        Frostnap.tap("deleteProfile")
        Frostnap.tap("confirm")
        Frostnap.find("noProfile")
        for (app in listOf(game, chat)) {
            assertFalse("${app.name} is still suspended", app.isSuspended())
            app.wake()
        }
    }

    @Test
    fun copy_hasTheSameChoicesAndFreezesNothing() {
        // A profile that waits for the screen asks for it.
        Frostnap.allowNotifications()
        // Not the one that is chosen at first. An owner cannot disable.
        val mode = if (asOwner == null) "mode_disable" else "mode_hide"
        Frostnap.createProfile("Games", listOf(game, chat), listOf(mode, "onScreenOff"))
        Frostnap.tap("profile_Games")
        Frostnap.tap("duplicateProfile")
        // Nothing is saved until the person says so.
        Frostnap.tap("back")
        Frostnap.find("duplicateProfile")
        Frostnap.tap("back")
        Frostnap.find("profile_Games")
        assertFalse("It was saved without being asked", Frostnap.hasTag("profile_Games 2"))

        Frostnap.tap("profile_Games")
        Frostnap.tap("duplicateProfile")
        assertEquals("Games 2", Frostnap.textOf("profileName"))
        Frostnap.waitUntilChosen(mode)
        Frostnap.waitUntilChosen("onScreenOff")
        Frostnap.tap("saveProfile")
        Frostnap.find("profile_Games 2")
        Frostnap.find("profile_Games")
        Frostnap.tap("profile_Games 2")
        for (app in listOf(game, chat)) {
            Frostnap.find("state_${app.name}")
            assertEquals("${app.name} was frozen", 0, app.enabledState())
            assertFalse("${app.name} was frozen", app.isSuspended())
        }
    }

    @Test
    fun removedApp_isUnfrozen() {
        Frostnap.createProfile("Games", listOf(game, chat))
        freeze("Games", listOf(game, chat))
        Frostnap.tap("profile_Games")
        Frostnap.tap("editProfile")
        Frostnap.search(chat.label)
        Frostnap.tap("choose_${chat.name}")
        Frostnap.tap("saveProfile")
        Device.waitUntil("the removed app to be free") { !chat.isSuspended() }
        assertTrue("The other one left too", game.isSuspended())
    }

    /** It became protected after it was chosen, so only the service can refuse. */
    @Test
    fun appThatFails_doesNotStopTheOthersAndSaysWhy() {
        Frostnap.createProfile("Games", all)
        mail.becomeAdmin()
        try {
            freeze("Games", listOf(game, chat))
            assertFalse("A protected app was suspended", mail.isSuspended())
            Frostnap.tap("profile_Games")
            // The refusal of the service, or what the app is now, if the list was already read again.
            val reasons = listOf("Needed right now, so it was not frozen", "Administers this device")
            Device.waitUntil("the reason") { Frostnap.textOf("state_${mail.name}") in reasons }
        } finally {
            mail.resignAsAdmin()
        }
        Frostnap.open()
        Frostnap.tap("freezeRest")
        Device.waitUntil("the last app to be frozen") { mail.isSuspended() }
    }

    @Test
    fun frozenApp_opensFromTheProfileAndTheRestStaysFrozen() {
        Frostnap.createProfile("Games", listOf(game, chat))
        freeze("Games", listOf(game, chat))
        Frostnap.tap("profile_Games")
        Frostnap.tap("openForNow_${game.name}")
        Device.waitUntil("the app to open") { !game.isSuspended() && game.isRunning() }
        assertTrue("The other one is not frozen anymore", chat.isSuspended())

        Frostnap.open()
        Frostnap.tap("freezeRest")
        Device.waitUntil("the app to be frozen again") { game.isSuspended() }
    }

    private fun freeze(profile: String, apps: List<Sleeper>) {
        Frostnap.tap("chooseProfile_$profile")
        Frostnap.find("chosenProfile_$profile")
        Device.waitUntil("the apps of $profile to be frozen") { apps.all { it.isSuspended() } }
    }

    private fun unfreeze(profile: String, free: List<Sleeper>) {
        Frostnap.tap("chooseNone")
        Frostnap.find("chooseProfile_$profile")
        free.forEach { assertFalse("${it.name} is still suspended", it.isSuspended()) }
    }
}
