package io.github.apollodaniel.frostnap.access

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Binder
import android.os.IBinder
import android.util.Log
import io.github.apollodaniel.frostnap.BuildConfig
import io.github.apollodaniel.frostnap.core.access.AccessSnapshot
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.access.Permission
import io.github.apollodaniel.frostnap.core.access.ReconnectPolicy
import io.github.apollodaniel.frostnap.core.access.ServiceLink
import io.github.apollodaniel.frostnap.core.access.toState
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.privileged.PrivilegedService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/**
 * Follows Shizuku and keeps the privileged service connected while it can.
 *
 * Everything here runs on the main thread, where Shizuku delivers its events. [scope] must use it too.
 */
class ShizukuAccess(private val context: Context, private val scope: CoroutineScope) : Access {
    private var stopped = false
    private val reconnect = ReconnectPolicy()
    private var link: ServiceLink = ServiceLink.Idle

    /**
     * Has to be held while connected. Android drops the notice that a process died when nothing points to
     * its binder anymore, and minifying removes a field that is never read. [refresh] reads it.
     */
    private val mutableService = MutableStateFlow<IPrivilegedService?>(null)

    override val service: StateFlow<IPrivilegedService?> = mutableService.asStateFlow()
    private val pending = PendingStep(scope)

    private val request = ConnectionRequest(context)
    private var asking: Job? = null

    /** The service ends with it, and so with this process. */
    private val life = Binder()

    private val mutableState = MutableStateFlow(snapshot().toState())
    override val state: StateFlow<AccessState> = mutableState.asStateFlow()

    private val serviceArgs = Shizuku.UserServiceArgs(ComponentName(context.packageName, PrivilegedService::class.java.name))
        .daemon(false)
        .processNameSuffix("privileged")
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder?) {
            scope.launch { greet(binder) }
        }

        /**
         * Not right away: the Shizuku library forgets every listener after this call returns, and with it
         * a connection asked for in here. [Dispatchers.Main] waits for the next turn of the main thread.
         */
        override fun onServiceDisconnected(name: ComponentName) {
            scope.launch(Dispatchers.Main) { onServiceLost() }
        }
    }

    private val onReceived = Shizuku.OnBinderReceivedListener { restart() }
    private val onDead = Shizuku.OnBinderDeadListener {
        pending.cancel()
        mutableService.value = null
        link = ServiceLink.Idle
        publish()
        // Something may start it again right away, as some versions of Shizuku do by themselves.
        askForConnection()
    }
    private val onPermission = Shizuku.OnRequestPermissionResultListener { _, _ -> restart() }

    init {
        Shizuku.addBinderReceivedListenerSticky(onReceived)
        Shizuku.addBinderDeadListener(onDead)
        Shizuku.addRequestPermissionResultListener(onPermission)
    }

    override fun refresh() {
        if (link is ServiceLink.Connected && service.value?.asBinder()?.isBinderAlive != true) return onServiceLost()
        if (canConnect() && link == ServiceLink.Idle) connect() else publish()
        askForConnection()
    }

    /** More than once, for about half a minute, because Shizuku may still be starting. */
    private fun askForConnection() {
        asking?.cancel()
        if (Shizuku.pingBinder() || !isManagerInstalled()) return
        asking = scope.launch {
            for (wait in ASK_AFTER_MS) {
                delay(wait)
                if (Shizuku.pingBinder()) return@launch
                request.send()
            }
        }
    }

    override fun retry() = restart()

    /** Shows the Shizuku window that asks for permission. */
    override fun requestPermission() {
        try {
            Shizuku.requestPermission(PERMISSION_REQUEST)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Shizuku stopped before the request", e)
            publish()
        }
    }

    override fun stop() {
        stopped = true
        Shizuku.removeBinderReceivedListener(onReceived)
        Shizuku.removeBinderDeadListener(onDead)
        Shizuku.removeRequestPermissionResultListener(onPermission)
        asking?.cancel()
        pending.cancel()
        mutableService.value = null
        // Its process has nothing more to do. Without Shizuku there is none.
        runCatching { if (Shizuku.pingBinder()) Shizuku.unbindUserService(serviceArgs, connection, true) }
            .onFailure { Log.w(TAG, "The service could not be ended", it) }
    }

    private fun restart() {
        reconnect.reset()
        if (link !is ServiceLink.Connected) link = ServiceLink.Idle
        refresh()
    }

    private fun connect() {
        link = ServiceLink.Connecting
        publish()
        pending.replace {
            try {
                Shizuku.bindUserService(serviceArgs, connection)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Shizuku stopped before the connection", e)
                onServiceLost()
                return@replace
            } catch (e: SecurityException) {
                Log.w(TAG, "Shizuku refused the connection", e)
                onServiceLost()
                return@replace
            }
            // Shizuku says nothing when the process cannot start.
            delay(CONNECT_TIMEOUT_MS)
            Log.w(TAG, "The service did not answer in $CONNECT_TIMEOUT_MS ms")
            onServiceLost()
        }
    }

    /** The first call proves that the service answers, and tells which access it has. */
    private suspend fun greet(binder: IBinder?) {
        val candidate = IPrivilegedService.Stub.asInterface(binder)
        val uid = withContext(Dispatchers.IO) {
            runCatching {
                candidate?.run {
                    endWith(life)
                    uid()
                }
            }.onFailure { Log.w(TAG, "The service did not answer", it) }.getOrNull()
        }
        if (stopped) return
        if (uid == null) return onServiceLost()
        pending.cancel()
        reconnect.reset()
        mutableService.value = candidate
        link = ServiceLink.Connected(uid)
        publish()
    }

    private fun onServiceLost() {
        mutableService.value = null
        val wait = if (canConnect()) reconnect.nextDelay() else null
        link = if (wait == null && canConnect()) ServiceLink.Failed else ServiceLink.Idle
        publish()
        if (wait == null) return
        pending.replace {
            delay(wait)
            if (canConnect() && link == ServiceLink.Idle) connect()
        }
    }

    private fun canConnect(): Boolean = !stopped && Shizuku.pingBinder() && isSupported() && permission() == Permission.GRANTED

    private fun publish() {
        mutableState.value = snapshot().toState()
    }

    private fun snapshot(): AccessSnapshot {
        val running = Shizuku.pingBinder()
        return AccessSnapshot(
            managerInstalled = isManagerInstalled(),
            serverRunning = running,
            serverSupported = !running || isSupported(),
            permission = if (running) permission() else Permission.CAN_ASK,
            service = link
        )
    }

    private fun isSupported(): Boolean = !Shizuku.isPreV11() && serverVersion() >= MIN_SERVER_VERSION

    private fun serverVersion(): Int = runCatching { Shizuku.getVersion() }.getOrDefault(0)

    private fun permission(): Permission = runCatching {
        when {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> Permission.GRANTED
            Shizuku.shouldShowRequestPermissionRationale() -> Permission.BLOCKED
            else -> Permission.CAN_ASK
        }
    }.getOrDefault(Permission.CAN_ASK)

    private fun isManagerInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(MANAGER_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    companion object {
        const val MANAGER_PACKAGE = "moe.shizuku.privileged.api"
        private const val TAG = "FrostnapAccess"
        private const val PERMISSION_REQUEST = 1
        private const val MIN_SERVER_VERSION = 13
        private const val CONNECT_TIMEOUT_MS = 15_000L
        private val ASK_AFTER_MS = longArrayOf(500, 2_000, 5_000, 10_000, 15_000)
    }
}
