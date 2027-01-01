package io.github.apollodaniel.frostnap.access

import android.content.Context
import android.os.IBinder
import android.util.Log
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.access.ReconnectPolicy
import io.github.apollodaniel.frostnap.core.access.RootCommand
import io.github.apollodaniel.frostnap.core.access.ServiceLink
import io.github.apollodaniel.frostnap.core.access.SuAnswer
import io.github.apollodaniel.frostnap.core.access.rootState
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.privileged.RootMain
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/**
 * Starts the privileged service through `su`, and keeps it connected while it can.
 *
 * It asks once. After a refusal it waits for [retry], because each time may open the window of the root manager.
 * Everything here runs on the main thread, and [scope] must use it too.
 */
class RootAccess(private val context: Context, private val scope: CoroutineScope) : Access {
    private val reconnect = ReconnectPolicy()
    private val pending = PendingStep(scope)
    private var link: ServiceLink = ServiceLink.Idle
    private var answer = SuAnswer.NONE
    private var stopped = false

    private val mutableService = MutableStateFlow<IPrivilegedService?>(null)
    override val service: StateFlow<IPrivilegedService?> = mutableService.asStateFlow()
    private val mutableState = MutableStateFlow(rootState(answer, link))
    override val state: StateFlow<AccessState> = mutableState.asStateFlow()

    private val taker: (IBinder) -> Unit = { binder -> scope.launch { greet(binder) } }

    init {
        RootProvider.taker.set(taker)
    }

    override fun refresh() {
        if (link is ServiceLink.Connected && service.value?.asBinder()?.isBinderAlive != true) return onServiceLost()
        if (canConnect() && link == ServiceLink.Idle) connect() else publish()
    }

    override fun retry() {
        reconnect.reset()
        answer = SuAnswer.NONE
        if (link !is ServiceLink.Connected) link = ServiceLink.Idle
        refresh()
    }

    /** The root manager asks by itself when `su` starts. */
    override fun requestPermission() = retry()

    override fun stop() {
        stopped = true
        RootProvider.taker.compareAndSet(taker, null)
        pending.cancel()
        service.value?.let(::end)
        mutableService.value = null
    }

    private fun connect() {
        link = ServiceLink.Connecting
        publish()
        pending.replace {
            val answered = askForRoot()
            answer = answered
            if (answered != SuAnswer.ALLOWED) {
                link = ServiceLink.Idle
                publish()
                return@replace
            }
            // The service calls back by itself. Nothing says when it cannot.
            delay(CONNECT_TIMEOUT_MS)
            Log.w(TAG, "The service did not answer in $CONNECT_TIMEOUT_MS ms")
            onServiceLost()
        }
    }

    private suspend fun askForRoot(): SuAnswer {
        val command = RootCommand.start(context.packageCodePath, context.packageName, RootMain::class.java.name)
        Log.i(TAG, "Asking root to run: $command")
        return try {
            runInterruptible(Dispatchers.IO) { runAsRoot(command) }
        } catch (e: IOException) {
            Log.w(TAG, "There is no su for this app", e)
            SuAnswer.MISSING
        }
    }

    /** The shell of `su` reads the command from its input, which works the same in every root manager. */
    private fun runAsRoot(command: String): SuAnswer {
        val output = File.createTempFile("root", null, context.cacheDir)
        // To a file, because a pipe would keep this waiting for a shell that never ends.
        val process = ProcessBuilder("su").redirectErrorStream(true).redirectOutput(output).start()
        try {
            try {
                process.outputStream.bufferedWriter().use { it.write("$command\n") }
            } catch (e: IOException) {
                // It was refused, and ended without reading.
                Log.i(TAG, "su did not read the command", e)
            }
            if (!process.waitFor(ASK_LIMIT_S, TimeUnit.SECONDS)) return SuAnswer.REFUSED
            return RootCommand.answer(output.readText()).also { Log.i(TAG, "su answered: $it") }
        } finally {
            process.destroy()
            output.delete()
        }
    }

    /** The first call proves that the service answers, and as whom. */
    private suspend fun greet(binder: IBinder) {
        val candidate = IPrivilegedService.Stub.asInterface(binder)
        val uid = withContext(Dispatchers.IO) {
            runCatching {
                binder.linkToDeath({ scope.launch(Dispatchers.Main) { onDeath(binder) } }, 0)
                candidate.uid()
            }.onFailure { Log.w(TAG, "The service did not answer", it) }.getOrNull()
        }
        if (stopped) return end(candidate)
        if (uid == null) return onServiceLost()
        pending.cancel()
        reconnect.reset()
        // Two may arrive, when one took longer than the limit.
        service.value?.takeIf { it.asBinder() != binder }?.let(::end)
        answer = SuAnswer.ALLOWED
        mutableService.value = candidate
        link = ServiceLink.Connected(uid)
        publish()
    }

    private fun onDeath(binder: IBinder) {
        if (service.value?.asBinder() == binder) onServiceLost()
    }

    private fun onServiceLost() {
        if (stopped) return
        mutableService.value = null
        val wait = reconnect.nextDelay()
        link = if (wait == null) ServiceLink.Failed else ServiceLink.Idle
        publish()
        if (wait == null) return
        pending.replace {
            delay(wait)
            if (canConnect() && link == ServiceLink.Idle) connect()
        }
    }

    private fun end(service: IPrivilegedService) {
        // The answer never comes, because the process is gone.
        scope.launch(Dispatchers.IO) {
            runCatching { service.destroy() }.onFailure { Log.i(TAG, "The service ended") }
        }
    }

    private fun canConnect() = !stopped && (answer == SuAnswer.NONE || answer == SuAnswer.ALLOWED)

    private fun publish() {
        mutableState.value = rootState(answer, link)
    }

    companion object {
        private const val TAG = "FrostnapAccess"
        private const val CONNECT_TIMEOUT_MS = 15_000L

        /** The person has to read the window of the root manager and choose. */
        private const val ASK_LIMIT_S = 60L

        /** Without asking for it. Some root managers hide it until the app is allowed. */
        fun isVisible(): Boolean = System.getenv("PATH").orEmpty().split(':').any { File(it, "su").exists() }
    }
}
