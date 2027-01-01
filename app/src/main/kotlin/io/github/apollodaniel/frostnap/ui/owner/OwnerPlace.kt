package io.github.apollodaniel.frostnap.ui.owner

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.apollodaniel.frostnap.FrostnapApp
import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.owner.AppsInUse

/** The screen with what Android says now. It is read again when the person comes back from the settings or from the computer. */
@Composable
fun OwnerPlace(chosen: AccessKind, onUse: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = context.applicationContext as FrostnapApp
    val stopping by app.ownerActions.stopping.collectAsStateWithLifecycle()
    val failed by app.ownerActions.failed.collectAsStateWithLifecycle()
    fun read() = OwnerStatus(app.ownership.isOwner(), chosen == AccessKind.OWNER, AppsInUse.isAllowed(context))
    var status by remember { mutableStateOf(read()) }
    LifecycleResumeEffect(chosen, stopping) {
        status = read()
        onPauseOrDispose {}
    }
    OwnerScreen(
        status = status.copy(failed = failed, stopping = stopping),
        command = app.ownership.command,
        onUse = onUse,
        onStop = app.ownerActions::stopOwning,
        onBack = onBack,
        modifier = modifier
    )
}
