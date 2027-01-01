package io.github.apollodaniel.frostnap.access

import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** One way to reach the privileged service. Everything here is called on the main thread. */
interface Access {
    /** Ready, or the one thing that is missing. */
    val state: StateFlow<AccessState>

    /** Null while there is no connection. */
    val service: StateFlow<IPrivilegedService?>

    /** Reads everything again, and connects if it can. Call it when the app comes back to the screen. */
    fun refresh()

    /** Starts over after a failure, by request of the user. */
    fun retry()

    /** Shows what asks the person for permission. */
    fun requestPermission()

    /** Ends the connection, because another access was chosen. This one is not used again. */
    fun stop()
}

/** In the place of an access that this version does not have. */
object UnavailableAccess : Access {
    override val state: StateFlow<AccessState> = MutableStateFlow(AccessState.Failed)
    override val service: StateFlow<IPrivilegedService?> = MutableStateFlow(null)

    override fun refresh() = Unit

    override fun retry() = Unit

    override fun requestPermission() = Unit

    override fun stop() = Unit
}
