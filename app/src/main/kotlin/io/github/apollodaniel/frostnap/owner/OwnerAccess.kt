package io.github.apollodaniel.frostnap.owner

import io.github.apollodaniel.frostnap.access.Access
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.access.Privilege
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Frostnap itself is the device owner. There is nothing to connect to: Android knows it, also right after a restart. */
class OwnerAccess(private val ownership: Ownership) : Access {
    private val mutableState = MutableStateFlow<AccessState>(AccessState.NotRunning)
    private val mutableService = MutableStateFlow<IPrivilegedService?>(null)
    override val state: StateFlow<AccessState> = mutableState.asStateFlow()
    override val service: StateFlow<IPrivilegedService?> = mutableService.asStateFlow()

    override fun refresh() {
        val owner = ownership.isOwner()
        mutableService.value = if (owner) ownership.service() else null
        mutableState.value = if (owner) AccessState.Ready(Privilege.OWNER) else AccessState.NotRunning
    }

    override fun retry() = refresh()

    override fun requestPermission() = refresh()

    override fun stop() {
        mutableService.value = null
    }
}
