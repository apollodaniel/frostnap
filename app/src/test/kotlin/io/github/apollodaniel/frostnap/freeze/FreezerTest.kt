package io.github.apollodaniel.frostnap.freeze

import android.os.DeadObjectException
import android.os.IBinder
import io.github.apollodaniel.frostnap.core.freeze.AppState
import io.github.apollodaniel.frostnap.core.freeze.Before
import io.github.apollodaniel.frostnap.core.freeze.FreezeMode
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.freeze.FrozenApp
import io.github.apollodaniel.frostnap.core.freeze.Protection
import io.github.apollodaniel.frostnap.core.freeze.SystemState
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

private const val GAME = "com.example.game"
private const val RESTRICTED = 1
private const val DISABLED = 3

class FreezerTest {
    @TempDir
    lateinit var folder: File

    private val phone = FakePhone()
    private val service = MutableStateFlow<IPrivilegedService?>(phone)
    private val store by lazy { RecordStore(File(folder, "frozen.json")) }
    private val freezer by lazy { Freezer(store, service, phone::read, now = { 7 }, io = Dispatchers.Unconfined) }

    private suspend fun recorded() = store.record.first().apps

    private suspend fun stateOfGame() = freezer.apps.first()!!.single { it.name == GAME }.state

    @Test
    fun `freezing writes the record first, with what the app was like`() = runBlocking {
        phone.background = 3
        val entry = FrozenApp(FreezeMode.SUSPEND, since = 7, before = Before(background = 3, enabled = 0))
        phone.onFreeze = { runBlocking { assertEquals(mapOf(GAME to entry), recorded()) } }
        freezer.refresh()
        assertEquals(FreezeResult.DONE, freezer.freeze(GAME, FreezeMode.SUSPEND))
        assertEquals(1, phone.freezes)
        assertEquals(AppState.Frozen(FreezeMode.SUSPEND, 7), stateOfGame())
    }

    @Test
    fun `unfreezing gives back what the app had, in both modes`() = runBlocking {
        phone.background = 3
        phone.enabled = 1
        freezer.refresh()
        for (mode in FreezeMode.entries) {
            freezer.freeze(GAME, mode)
            assertEquals(FreezeResult.DONE, freezer.unfreeze(GAME))
            assertEquals(3 to 1, phone.background to phone.enabled)
            assertEquals(emptyMap<String, FrozenApp>(), recorded())
            assertEquals(AppState.Free, stateOfGame())
        }
    }

    @Test
    fun `an app frozen by something else is left alone`() = runBlocking {
        phone.suspended = true
        freezer.refresh()
        assertEquals(AppState.FrozenElsewhere, stateOfGame())
        assertEquals(FreezeResult.REFUSED, freezer.unfreeze(GAME))
        assertEquals(FreezeResult.REFUSED, freezer.freeze(GAME, FreezeMode.DISABLE))
        assertTrue(phone.suspended)
        assertEquals(0, phone.freezes)
        assertEquals(emptyMap<String, FrozenApp>(), recorded())
    }

    @Test
    fun `a refusal leaves nothing in the record`() = runBlocking {
        for (answer in listOf(FreezeResult.PROTECTED, FreezeResult.REFUSED, FreezeResult.EXEMPT)) {
            phone.refusal = answer
            assertEquals(answer, freezer.freeze(GAME, FreezeMode.SUSPEND))
            assertEquals(emptyMap<String, FrozenApp>(), recorded())
        }
    }

    @Test
    fun `the mark that refuses suspension is reported, and goes away when it is cleared`() = runBlocking {
        phone.refusal = FreezeResult.EXEMPT
        freezer.freeze(GAME, FreezeMode.SUSPEND)
        assertEquals(setOf(GAME), freezer.exempt.value)
        assertEquals(FreezeResult.DONE, freezer.clearExemption(GAME))
        assertEquals(emptySet<String>(), freezer.exempt.value)
        assertTrue(phone.suspended)
    }

    @Test
    fun `a service that dies in the middle leaves the entry, and the next reading settles it`() = runBlocking {
        phone.background = 3
        // It died after freezing.
        phone.afterFreeze = { throw DeadObjectException() }
        assertEquals(FreezeResult.REFUSED, freezer.freeze(GAME, FreezeMode.SUSPEND))
        freezer.refresh()
        assertEquals(AppState.Frozen(FreezeMode.SUSPEND, 7), stateOfGame())
        freezer.unfreeze(GAME)

        // It died before, with the background already restricted.
        phone.onFreeze = {
            phone.background = RESTRICTED
            throw DeadObjectException()
        }
        freezer.freeze(GAME, FreezeMode.SUSPEND)
        assertEquals(setOf(GAME), recorded().keys)
        freezer.refresh()
        assertEquals(emptyMap<String, FrozenApp>(), recorded())
        assertEquals(3, phone.background)
    }

    @Test
    fun `an app unfrozen or removed outside leaves the record`() = runBlocking {
        phone.background = 3
        freezer.freeze(GAME, FreezeMode.SUSPEND)
        phone.suspended = false
        freezer.refresh()
        assertEquals(emptyMap<String, FrozenApp>(), recorded())
        assertEquals(3, phone.background)

        freezer.freeze(GAME, FreezeMode.SUSPEND)
        phone.installed = false
        freezer.refresh()
        assertEquals(emptyMap<String, FrozenApp>(), recorded())
    }

    @Test
    fun `without the service nothing changes, and the record waits for it`() = runBlocking {
        freezer.freeze(GAME, FreezeMode.SUSPEND)
        phone.suspended = false
        service.value = null
        freezer.refresh()
        assertEquals(setOf(GAME), recorded().keys)
        assertEquals(FreezeResult.REFUSED, freezer.freeze(GAME, FreezeMode.SUSPEND))
        assertEquals(1, phone.freezes)
    }

    @Test
    fun `protected apps say why, also with a reason this version does not know`() = runBlocking {
        phone.protection = "KEYBOARD"
        freezer.refresh()
        assertEquals(AppState.Protected(Protection.KEYBOARD), stateOfGame())
        phone.protection = "SOMETHING_NEW"
        freezer.refresh()
        assertEquals(AppState.Protected(Protection.ESSENTIAL), stateOfGame())
    }

    @Test
    fun `a damaged record is kept aside`() = runBlocking {
        File(folder, "frozen.json").writeText("{broken")
        assertEquals(emptyMap<String, FrozenApp>(), recorded())
        assertEquals("{broken", File(folder, "frozen.json.damaged").readText())
    }
}

/** A phone with one app, and the privileged service that changes it. */
private class FakePhone : IPrivilegedService {
    var installed = true
    var suspended = false
    var background = 0
    var enabled = 0
    var refusal: FreezeResult? = null
    var protection: String? = null
    var freezes = 0
    var onFreeze = {}
    var afterFreeze = {}

    fun read() = listOf(InstalledApp(GAME, "Game", system = false, state = SystemState(suspended, enabled == DISABLED))).filter {
        installed
    }

    override fun uid() = 2000

    override fun destroy() = Unit

    override fun asBinder(): IBinder? = null

    override fun protectedApps(): Map<String, String> = protection?.let { mapOf(GAME to it) }.orEmpty()

    override fun before(packageName: String) = intArrayOf(background, enabled)

    override fun freeze(packageName: String, disable: Boolean): Int {
        freezes++
        onFreeze()
        refusal?.let { return it.code }
        if (disable) {
            enabled = DISABLED
        } else {
            background = RESTRICTED
            suspended = true
        }
        afterFreeze()
        return FreezeResult.DONE.code
    }

    override fun unfreeze(packageName: String, disabled: Boolean, background: Int, enabled: Int): Int {
        if (disabled) {
            if (this.enabled == DISABLED) this.enabled = enabled
        } else {
            suspended = false
            if (this.background == RESTRICTED) this.background = background
        }
        return FreezeResult.DONE.code
    }

    override fun clearExemption(packageName: String): Int {
        refusal = null
        return FreezeResult.DONE.code
    }
}
