package io.github.apollodaniel.frostnap.owner

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.rosan.dhizuku.api.Dhizuku
import com.rosan.dhizuku.api.DhizukuRequestPermissionListener
import io.github.apollodaniel.frostnap.access.Access
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.access.Privilege
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dhizuku is the device owner, and shares what it can do.
 *
 * Frostnap asks it only once, for the scope to freeze apps. Android keeps the scope, so from then on Frostnap calls Android by
 * itself, also after a restart and when Dhizuku is closed.
 */
class DhizukuAccess(private val context: Context, private val scope: CoroutineScope, private val ownership: Ownership) : Access {
    private val mutableState = MutableStateFlow<AccessState>(AccessState.Connecting)
    private val mutableService = MutableStateFlow<IPrivilegedService?>(null)
    override val state: StateFlow<AccessState> = mutableState.asStateFlow()
    override val service: StateFlow<IPrivilegedService?> = mutableService.asStateFlow()
    private var reading: Job? = null

    /** Dhizuku answers in another process, and may have to start first. */
    override fun refresh() {
        reading?.cancel()
        reading = scope.launch {
            val found = withContext(Dispatchers.IO) { read() }
            mutableService.value = if (found is AccessState.Ready) ownership.service() else null
            mutableState.value = found
        }
    }

    override fun retry() = refresh()

    override fun requestPermission() {
        val listener = object : DhizukuRequestPermissionListener() {
            override fun onRequestPermission(grantResult: Int) {
                scope.launch { refresh() }
            }
        }
        scope.launch(Dispatchers.IO) { asking("the permission") { Dhizuku.requestPermission(listener) } }
    }

    override fun stop() {
        reading?.cancel()
        mutableService.value = null
    }

    private fun read(): AccessState {
        if (ownership.isDelegate()) return AccessState.Ready(Privilege.OWNER)
        if (asking("the connection") { Dhizuku.init(context) } != true) {
            return if (isInstalled()) AccessState.NotRunning else AccessState.NotInstalled
        }
        if (asking("the permission") { Dhizuku.isPermissionGranted() } != true) return AccessState.NeedsPermission
        asking("the scope") {
            val scopes = Dhizuku.getDelegatedScopes().orEmpty().toSet() + DevicePolicyManager.DELEGATION_PACKAGE_ACCESS
            Dhizuku.setDelegatedScopes(scopes.toTypedArray())
        }
        return if (ownership.isDelegate()) AccessState.Ready(Privilege.OWNER) else AccessState.Failed
    }

    private fun isInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    /** The library answers with an exception when Dhizuku stops or refuses. */
    private fun <T> asking(what: String, call: () -> T): T? = try {
        call()
    } catch (e: RuntimeException) {
        Log.w("FrostnapAccess", "Dhizuku did not give $what", e)
        null
    }

    companion object {
        const val PACKAGE = "com.rosan.dhizuku"
    }
}
