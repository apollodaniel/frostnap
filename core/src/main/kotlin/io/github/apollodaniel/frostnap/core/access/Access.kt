package io.github.apollodaniel.frostnap.core.access

/** Whether Shizuku lets this app in. */
enum class Permission {
    GRANTED,

    /** Not granted yet, or refused once. Asking shows the Shizuku window. */
    CAN_ASK,

    /** Refused for good. Only the Shizuku app can change it. */
    BLOCKED
}

/** The connection to the part of the app that runs with elevated access. */
sealed interface ServiceLink {
    data object Idle : ServiceLink

    data object Connecting : ServiceLink

    data class Connected(val uid: Int) : ServiceLink

    data object Failed : ServiceLink
}

/** What the privileged service runs as. For Shizuku, it is the access that it was started with. */
enum class Privilege(val abilities: Set<Ability>) {
    ADB(setOf(Ability.FREEZE, Ability.DOZE, Ability.DISABLE)),
    ROOT(setOf(Ability.FREEZE, Ability.DOZE, Ability.HIDE, Ability.DISABLE)),

    /** The device owner, through Dhizuku or not. It has no user of its own, so [ofUid] does not know it. */
    OWNER(setOf(Ability.FREEZE, Ability.HIDE))
    ;

    companion object {
        private const val ROOT_UID = 0
        private const val SHELL_UID = 2000

        fun ofUid(uid: Int): Privilege? = when (uid) {
            ROOT_UID -> ROOT
            SHELL_UID -> ADB
            else -> null
        }
    }
}

/** Everything known about Shizuku at one moment, as it was read from the system. */
data class AccessSnapshot(
    val managerInstalled: Boolean,
    val serverRunning: Boolean,
    val serverSupported: Boolean,
    val permission: Permission,
    val service: ServiceLink
)

/** What the snapshot means for the user: ready, or the one thing that is missing. */
sealed interface AccessState {
    data object NotInstalled : AccessState

    data object NotRunning : AccessState

    data object Outdated : AccessState

    data object NeedsPermission : AccessState

    data object Blocked : AccessState

    data object Connecting : AccessState

    data object Failed : AccessState

    data class Ready(val privilege: Privilege) : AccessState
}

/**
 * The first missing step, in the order a person has to solve them.
 *
 * A running server wins over a missing manager app: some systems bring Shizuku built in.
 */
fun AccessSnapshot.toState(): AccessState = when {
    !serverRunning -> if (managerInstalled) AccessState.NotRunning else AccessState.NotInstalled

    !serverSupported -> AccessState.Outdated

    permission == Permission.CAN_ASK -> AccessState.NeedsPermission

    permission == Permission.BLOCKED -> AccessState.Blocked

    else -> when (val link = service) {
        ServiceLink.Idle, ServiceLink.Connecting -> AccessState.Connecting
        ServiceLink.Failed -> AccessState.Failed
        is ServiceLink.Connected -> Privilege.ofUid(link.uid)?.let(AccessState::Ready) ?: AccessState.Failed
    }
}
