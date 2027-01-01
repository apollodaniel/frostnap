package io.github.apollodaniel.frostnap.core.access

import io.github.apollodaniel.frostnap.core.freeze.FreezeMode

/** Shizuku and root make the changes in the name of the same user of Android, so each one can undo what the other did. */
private val SHELL = setOf(AccessKind.SHIZUKU, AccessKind.ROOT)

/** The ways of freezing that [to] could not undo after [from]. Apps frozen like that are unfrozen before the change. */
fun cannotUndo(from: AccessKind, to: AccessKind): Set<FreezeMode> = when {
    from == to -> emptySet()

    from in SHELL && to in SHELL -> if (Ability.HIDE in to.abilities) emptySet() else setOf(FreezeMode.HIDE)

    // Android only lets the one that suspended an app bring it back.
    else -> FreezeMode.entries.toSet()
}

/** The one to suggest: root asks for nothing after a restart, and Shizuku works on every phone. */
fun suggestedAccess(hasRoot: Boolean): AccessKind = if (hasRoot) AccessKind.ROOT else AccessKind.SHIZUKU
