package io.github.apollodaniel.frostnap.access

import android.util.Log
import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.settings.SettingsStore
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The access that the settings have, for the rest of the app, which does not know which one it is.
 * It changes only with [choose]. When the access fails, the state says so, and no other takes its place.
 */
class ChosenAccess(private val settings: SettingsStore, private val scope: CoroutineScope, private val create: (AccessKind) -> Access) :
    Access {
    private val mutableState = MutableStateFlow<AccessState>(AccessState.Connecting)
    private val mutableService = MutableStateFlow<IPrivilegedService?>(null)
    override val state: StateFlow<AccessState> = mutableState.asStateFlow()
    override val service: StateFlow<IPrivilegedService?> = mutableService.asStateFlow()

    /** Null until the settings are read. */
    private var current: Access? = null
    private var following: Job = follow()

    suspend fun choose(kind: AccessKind) = settings.update { it.copy(access = kind) }

    override fun refresh() {
        current?.refresh()
    }

    override fun retry() {
        if (following.isActive) current?.retry() else following = follow()
    }

    override fun requestPermission() {
        current?.requestPermission()
    }

    override fun stop() {
        following.cancel()
        leave()
    }

    private fun follow(): Job = scope.launch {
        try {
            settings.settings.map { it.access }.distinctUntilChanged().collectLatest(::use)
        } catch (e: IOException) {
            Log.w("FrostnapAccess", "The chosen access could not be read", e)
            leave()
            mutableState.value = AccessState.Failed
        }
    }

    private suspend fun use(kind: AccessKind) = coroutineScope {
        leave()
        val access = create(kind)
        current = access
        launch { access.state.collect { mutableState.value = it } }
        launch { access.service.collect { mutableService.value = it } }
        access.refresh()
    }

    private fun leave() {
        current?.stop()
        current = null
        mutableService.value = null
        mutableState.value = AccessState.Connecting
    }
}
