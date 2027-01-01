package io.github.apollodaniel.frostnap.core.access

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Something that needs more than an app may do. The screens ask for it, and not for the name of the access. */
enum class Ability {
    /** To suspend apps, and at least one way to take them out of sight. */
    FREEZE,
    DOZE,

    /** To freeze an app by hiding it, as if it was not installed. */
    HIDE,

    /** To freeze an app by turning it off. */
    DISABLE
}

/** The ways to get access. The person chooses one, and Frostnap never changes it by itself. */
@Serializable
enum class AccessKind(
    /** What it can always do. With [Privilege.ROOT] Shizuku can do more, which is only known when it is ready. */
    val abilities: Set<Ability>
) {
    @SerialName("shizuku")
    SHIZUKU(Privilege.ADB.abilities),

    @SerialName("root")
    ROOT(Privilege.ROOT.abilities),

    @SerialName("dhizuku")
    DHIZUKU(Privilege.OWNER.abilities),

    /** Frostnap itself is the device owner. */
    @SerialName("owner")
    OWNER(Privilege.OWNER.abilities);

    /** What can be done in this [state], or what will be when it is ready. */
    fun abilitiesIn(state: AccessState): Set<Ability> = (state as? AccessState.Ready)?.privilege?.abilities ?: abilities
}
