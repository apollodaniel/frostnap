package io.github.apollodaniel.frostnap.e2e.support

import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiObject2

/** What the home screen can say about Shizuku. The tag of each one is in HomeScreen.kt. */
enum class Status(val tag: String) {
    NOT_INSTALLED("status_notInstalled"),
    NOT_RUNNING("status_notRunning"),
    NEEDS_PERMISSION("status_needsPermission"),
    CONNECTING("status_connecting"),
    READY("status_ready")
}

/** Drives the app the way a person does: by what is on the screen. */
object Frostnap {
    private const val HOME = "status_"
    private const val SKIP = "skipFirstUse"

    /** The parts of the screen that the title and the buttons of Android may cover, from the top. */
    private const val TITLE = 0.15f
    private const val BUTTONS = 0.9f

    /** The names that Android gives to its own elements have a colon. */
    private val OWN_TAG = Regex("[^:]+").toPattern()

    /** The tests begin on the home screen, so the first use is skipped when it comes up. */
    fun open(skipFirstUse: Boolean = true) {
        val activity = "${Device.target}/io.github.apollodaniel.frostnap.MainActivity"
        // The same intent as the launcher, so an app that was open comes back where it was.
        val result = Device.run("am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $activity")
        check("Error" !in result) { "The app did not open: $result" }
        Device.waitUntil("Frostnap on the screen") { Device.ui.hasObject(By.pkg(Device.target).depth(0)) }
        if (skipFirstUse) passFirstUse()
    }

    /** Costs one look at the screen when there is nothing to skip. Nothing is drawn until the app has read its settings. */
    fun passFirstUse() {
        Device.waitUntil("Frostnap to draw its screen") { Device.ui.hasObject(By.pkg(Device.target).res(OWN_TAG)) }
        if (!hasTag(SKIP)) return
        tap(SKIP)
        Device.waitUntil("the first use to end") { !hasTag(SKIP) }
    }

    fun forceStop() {
        if (Owner.kind == Owner.Kind.FROSTNAP && Owner.exists()) return Owner.close()
        val before = pid()
        Device.run("am force-stop ${Device.target}")
        // Shizuku can start the app again at once, to hand its connection over. That is another process.
        Device.waitUntil("Frostnap to stop") { before == null || pid() != before }
    }

    fun reopen() {
        forceStop()
        open()
    }

    /** Back to how it is right after the installation. */
    fun clearData() {
        Owner.beforeClearingData()
        val allowed = Shizuku.isAllowed()
        val result = Device.run("pm clear ${Device.target}").trim()
        check(result == "Success") { "pm clear: $result" }
        // Android stops the app once more a moment after it answers, and would close it if it were already open.
        SystemClock.sleep(2_000)
        // Android took the permission away too. Shizuku goes on as if it had not, and forgets it only when it starts again.
        if (allowed) Shizuku.grant()
    }

    fun pid(): String? = Device.processNamed(Device.target)?.pid

    /** After the privileged process dies. Longer than this means that the first try was lost. */
    fun waitForRecovery() = waitForStatus(Status.READY, 8_000)

    fun waitForStatus(status: Status, timeoutMs: Long = 30_000) {
        try {
            Device.waitUntil("the status ${status.name}", timeoutMs) { Device.ui.hasObject(By.res(status.tag)) }
        } catch (e: AssertionError) {
            throw AssertionError("${e.message}. The screen shows: ${currentStatus()}", e)
        }
    }

    /** Opens the app with Shizuku running and the permission given, or with another access in the tests that ask for it. */
    fun openConnected() {
        Owner.kind?.let { return Owner.openConnected(it) }
        if (Root.allowing) return openWithRoot()
        Shizuku.start()
        reopen()
        allowAccess()
    }

    /** A Shizuku that was stopped soon after the permission was given may have forgotten it. */
    fun allowAccess() {
        val answers = listOf(Status.READY.tag, Status.NEEDS_PERMISSION.tag)
        Device.waitUntil("an answer from Shizuku", 30_000) { currentStatus() in answers }
        if (currentStatus() == Status.NEEDS_PERMISSION.tag) {
            tap("primaryAction")
            Shizuku.allow()
        }
        waitForStatus(Status.READY)
    }

    private fun openWithRoot() {
        // It is one of the apps that are never frozen, so the tests of the list look for it.
        Shizuku.install()
        reopen()
        chooseAccess("root")
        waitForStatus(Status.READY)
    }

    /** From the home screen, and back to it. */
    fun chooseAccess(name: String) {
        tap("openSettings")
        tap("openAccess")
        if (!find("access_$name").let { it.isChecked || it.isSelected }) tap("access_$name")
        waitUntilChosen("access_$name")
        tap("back")
        tap("back")
    }

    fun currentStatus(): String = retryWhenStale { Device.ui.findObject(By.res(Regex("$HOME.*").toPattern()))?.resourceName ?: "none" }

    /** Finds an element by its tag and scrolls to it when needed: down, and then up, because a screen that opens slowly was already scrolled. */
    fun find(tag: String): UiObject2 {
        var direction = Direction.DOWN
        // Each scroll takes about 2 seconds, and the settings are long with large text on a low screen.
        return Device.waitFor("the element $tag", 45_000) {
            Device.ui.findObject(By.res(tag)) ?: run {
                if (!scroll(direction)) direction = Direction.reverse(direction)
                null
            }
        }
    }

    /** Like [find], with all of the element in view, and not only the edge of it. */
    fun findWhole(tag: String): UiObject2 {
        repeat(3) {
            val element = findStill(tag)
            val list = Device.ui.findObject(By.pkg(Device.target).scrollable(true)) ?: return element
            // The list also goes under the buttons of Android, and a tap there would press one of them.
            if (element.visibleBounds.bottom < minOf(list.visibleBounds.bottom, Device.ui.displayHeight * 9 / 10)) return element
            if (!scroll(Direction.DOWN, 0.2f)) return element
        }
        return findStill(tag)
    }

    /** While the list still moves, a tap only stops it. */
    private fun findStill(tag: String): UiObject2 {
        // To scroll there may take longer than the wait below.
        find(tag)
        var before: Rect? = null
        return Device.waitFor("$tag to stay in its place") {
            val element = find(tag)
            val now = element.visibleBounds
            element.takeIf { now == before }.also { before = now }
        }
    }

    /** A button is off while the change of the tap before is on its way. */
    fun tap(tag: String) {
        retryWhenStale { Device.waitUntil("$tag to be on") { find(tag).isEnabled } }
        retryWhenStale { findClear(tag).click() }
    }

    /** A list also goes under the title of the screen and under the buttons of Android, and a tap there misses what is below. */
    private fun findClear(tag: String): UiObject2 {
        repeat(3) {
            val element = findStill(tag)
            if (generateSequence(element.parent) { it.parent }.none { it.isScrollable }) return element
            val place = element.visibleCenter.y.toFloat() / Device.ui.displayHeight
            val direction = if (place < TITLE) {
                Direction.UP
            } else if (place > BUTTONS) {
                Direction.DOWN
            } else {
                return element
            }
            if (!scroll(direction, 0.2f)) return element
        }
        return findStill(tag)
    }

    /** Leaves only this app in the list. The field is at the top, so a list that was scrolled goes back first. */
    fun search(text: String) {
        // In the editor of a profile, the field comes after the other choices.
        var direction = if (hasTag("saveProfile")) Direction.DOWN else Direction.UP
        Device.waitUntil("the search to have $text") {
            // The home screen opens on the profiles. Each time, because a message of Android over the screen can take the tap.
            val otherTab = Device.ui.findObject(By.res("tab_apps"))?.takeIf { !it.isSelected }
            val field = if (otherTab == null) Device.ui.findObject(By.res("search")) else null
            if (otherTab != null) {
                otherTab.click()
            } else if (field == null) {
                if (!scroll(direction)) direction = Direction.reverse(direction)
            } else if (field.text != text) {
                field.text = text
            }
            field?.text == text
        }
    }

    /** The button says what can be done to the app, so it also tells the state. */
    fun waitForFrozen(app: Sleeper) = Device.waitUntil("${app.name} frozen in the list") { hasTag("unfreeze_${app.name}") }

    fun waitForFree(app: Sleeper) = Device.waitUntil("${app.name} free in the list") { hasTag("freeze_${app.name}") }

    fun hasTag(tag: String): Boolean = Device.ui.hasObject(By.res(tag))

    fun type(tag: String, text: String) = retryWhenStale { find(tag).text = text }

    /** Makes a profile as a person would, starting from the home screen. The [choices] are tags of switches to turn on. */
    fun createProfile(name: String, apps: List<Sleeper>, choices: List<String> = emptyList()) {
        tap("tab_profiles")
        tap("newProfile")
        type("profileName", name)
        for (choice in choices) {
            tap(choice)
            waitUntilChosen(choice)
        }
        for (app in apps) {
            search(app.label)
            tap("choose_${app.name}")
            waitUntilChosen("choose_${app.name}")
        }
        tap("saveProfile")
        find("profile_$name")
    }

    /** Nothing when it is already on, as after a test that failed: a tap would turn it off. */
    private fun choose(tag: String) {
        if (!find(tag).isChecked) tap(tag)
        waitUntilChosen(tag)
    }

    fun turnOnDoze() {
        tap("openSettings")
        choose("doze")
        tap("back")
    }

    /** What changes with the screen. */
    fun turnOff(radios: List<Radio>) {
        tap("openSettings")
        for (radio in radios) {
            tap("turnOff_${radio.tag}")
            waitUntilChosen("turnOff_${radio.tag}")
        }
        tap("back")
    }

    fun turnOnReminder() {
        tap("openSettings")
        choose("updateReminder")
        tap("back")
    }

    /** So that no window of Android covers the app when the service starts. */
    fun allowNotifications() {
        if (Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.TIRAMISU
        ) {
            Device.run("pm grant ${Device.target} android.permission.POST_NOTIFICATIONS")
        }
    }

    fun waitUntilChosen(tag: String) = Device.waitUntil("$tag to be chosen") { find(tag).let { it.isChecked || it.isSelected } }

    fun textOf(tag: String): String = retryWhenStale { find(tag).text.orEmpty() }

    fun has(selector: BySelector): Boolean = Device.ui.hasObject(selector.pkg(Device.target))

    /**
     * False at the end of the list. What the gesture itself answers is not enough: with large text, it also says that the
     * list ended in the middle of it.
     */
    private fun scroll(direction: Direction, distance: Float = 0.5f): Boolean = try {
        Device.ui.findObject(By.pkg(Device.target).scrollable(true))?.run {
            val before = places(this)
            // The list goes under the title, and a gesture that starts on the title moves nothing.
            setGestureMarginPercentage(0.2f)
            scroll(direction, distance)
            Device.ui.waitForIdle()
            places(this) != before
        } ?: false
    } catch (_: StaleObjectException) {
        // The screen changed. The next try sees the new one.
        true
    }

    private fun places(list: UiObject2) = list.findObjects(By.res(Regex(".+").toPattern())).map { it.resourceName to it.visibleBounds }

    /** The tree can change between finding an element and using it. */
    private fun <T> retryWhenStale(action: () -> T): T {
        repeat(3) {
            try {
                return action()
            } catch (_: StaleObjectException) {
                Device.ui.waitForIdle()
            }
        }
        return action()
    }
}
