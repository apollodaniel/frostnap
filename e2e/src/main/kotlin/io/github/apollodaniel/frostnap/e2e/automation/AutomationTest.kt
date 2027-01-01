package io.github.apollodaniel.frostnap.e2e.automation

import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import io.github.apollodaniel.frostnap.e2e.support.Shizuku
import io.github.apollodaniel.frostnap.e2e.support.Sleeper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Another app asks for a profile, through each door, with and without the permission of the person. */
class AutomationTest : E2eTest() {
    private val apps = listOf(Sleeper(1), Sleeper(2))
    private val caller = Sleeper(3)
    private lateinit var id: String

    @Before
    fun prepare() {
        // An earlier test may have left the one with another signature.
        caller.uninstall()
        (apps + caller).forEach { it.reset() }
        Frostnap.clearData()
        Frostnap.openConnected()
        Frostnap.createProfile("Night", apps)
        Frostnap.tap("openSettings")
        Frostnap.tap("openAutomation")
        id = Frostnap.textOf("id_Night")
    }

    @After
    fun reset() {
        Frostnap.clearData()
        caller.uninstall()
        apps.forEach { it.reset() }
    }

    @Test
    fun allowedApp_changesTheProfileAndGetsTheResult() {
        allow()
        Frostnap.tap("automationOn")
        Frostnap.waitUntilChosen("automationOn")
        // The first request also has to start the app.
        Device.ui.pressHome()
        Frostnap.forceStop()
        assertEquals(answer("ok", "frozen"), ask("call", "freeze"))
        assertTrue(apps.all { it.isSuspended() })
        assertEquals(answer("ok", "frozen"), ask("query", "state"))
        assertEquals(answer("ok", "free"), ask("query", "unfreeze"))
        assertTrue(apps.none { it.isSuspended() })

        val told = "action=freeze failed=0 profile=$id result=ok state=frozen"
        assertEquals(told, ask("activity", "freeze"))
        assertEquals(told, heard("broadcast"))
        assertTrue(apps.all { it.isSuspended() })

        for (door in listOf("call", "query")) assertEquals(answer("unknown_profile", ""), ask(door, "unfreeze", profile = "nothing"))
        // The name of an app is not a profile.
        assertEquals(answer("unknown_profile", ""), ask("call", "unfreeze", profile = apps[0].name))
        assertEquals(answer("bad_request", ""), ask("call", "delete"))
        assertTrue(apps.all { it.isSuspended() })
        assertEquals(answer("ok", "free"), ask("call", "unfreeze"))

        Shizuku.stop()
        assertEquals(answer("not_ready", "free"), ask("call", "freeze"))
    }

    @Test
    fun appThatIsNotAllowed_isRefusedAndChangesNothing() {
        // Someone else is allowed, and the door is open.
        allow(apps[0])
        Frostnap.tap("automationOn")
        Frostnap.waitUntilChosen("automationOn")
        for (door in listOf("call", "query")) {
            for (action in listOf("freeze", "unfreeze", "state", "delete")) assertEquals(REFUSED, ask(door, action))
            // It cannot find out which profiles exist.
            assertEquals(REFUSED, ask(door, "state", profile = "nothing"))
        }
        assertEquals("", ask("activity", "freeze", pretend = apps[0].name))
        val before = Frostnap.pid()
        assertEquals("refused=1000", ask("flood", "freeze"))
        assertEquals("Frostnap is still the same process", before, Frostnap.pid())
        assertTrue(apps.none { it.isSuspended() })
    }

    @Test
    fun permission_isOffAtFirstAndCanBeTakenBackAtOnce() {
        allow()
        assertEquals("Requests are off until the person turns them on", REFUSED, ask("call", "freeze"))
        back()
        Frostnap.tap("automationOn")
        Frostnap.waitUntilChosen("automationOn")
        assertEquals(answer("ok", "frozen"), ask("call", "freeze"))

        back()
        Frostnap.tap("disallow_${caller.name}")
        Frostnap.find("noneAllowed")
        assertEquals(REFUSED, ask("call", "unfreeze"))
        assertEquals("", ask("activity", "unfreeze"))
        assertTrue(apps.all { it.isSuspended() })
    }

    @Test
    fun appWithTheSameNameAndAnotherSignature_isRefused() {
        allow()
        Frostnap.tap("automationOn")
        Frostnap.waitUntilChosen("automationOn")
        caller.installFromSomeoneElse()
        assertEquals(REFUSED, ask("call", "freeze"))
        assertEquals("", ask("activity", "freeze"))
        assertFalse(apps.any { it.isSuspended() })
    }

    @Test
    fun manyRequestsOfAnAllowedApp_doNotPileUp() {
        allow()
        Frostnap.tap("automationOn")
        Frostnap.waitUntilChosen("automationOn")
        val before = Frostnap.pid()
        val answers = ask("flood", "freeze").split(" ").associate { it.substringBefore("=") to it.substringAfter("=").toInt() }
        assertEquals("$answers", setOf("busy", "ok"), answers.keys + setOf("busy", "ok"))
        assertEquals("$answers", 1000, answers.values.sum())
        assertEquals("Frostnap is still the same process", before, Frostnap.pid())
        assertTrue(apps.all { it.isSuspended() })
        assertEquals(answer("ok", "free"), ask("call", "unfreeze"))
    }

    /** From the screen with the list, and back to it. */
    private fun allow(app: Sleeper = caller) {
        Frostnap.tap("allowApp")
        Frostnap.find("search").text = app.label
        Frostnap.tap("allow_${app.name}")
        Frostnap.tap("confirm")
        Frostnap.find("allowed_${app.name}")
    }

    private fun back() {
        Frostnap.open()
        Frostnap.find("automationOn")
    }

    private fun answer(result: String, state: String) = "failed=0 result=$result state=$state"

    private var asked = 0

    private fun ask(door: String, action: String, profile: String = id, pretend: String? = null): String {
        asked++
        val address = "content://${Device.target}.automation/$action/$profile"
        val lie = pretend?.let { " --es pretend $it" }.orEmpty()
        Device.run(
            "am start -W -S -n ${caller.name}/io.github.apollodaniel.frostnap.sleeper.CallerActivity " +
                "--es door $door --es address $address --es target ${Device.target} --es ask ${tag()}$lie"
        )
        return heard(door)
    }

    /** What the caller wrote about the last request. */
    private fun heard(door: String): String = Device.waitFor("the answer to $door", 60_000) {
        Device.run("logcat -d -s Caller:I").lines().firstOrNull { "${tag()} $door: " in it }?.substringAfter(" $door: ")?.removeSuffix(".")
    }

    /** Not the same in two tests, because the log stays. */
    private fun tag() = "$id-$asked"

    private companion object {
        const val REFUSED = "failed=0 result=refused state="
    }
}
