package io.github.apollodaniel.frostnap.core.access

import io.github.apollodaniel.frostnap.core.freeze.FreezeMode

/**
 * How an access with these [abilities] does what was asked. The device owner may not disable an app, but it may hide it, and a
 * profile that disables goes on working after a change of access. For the person, both take the app out of sight.
 */
fun FreezeMode.with(abilities: Set<Ability>): FreezeMode =
    if (this == FreezeMode.DISABLE && Ability.DISABLE !in abilities && Ability.HIDE in abilities) FreezeMode.HIDE else this
