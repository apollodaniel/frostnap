package io.github.apollodaniel.frostnap.triggers

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.apollodaniel.frostnap.FrostnapApp
import io.github.apollodaniel.frostnap.MainActivity
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.access.settled
import io.github.apollodaniel.frostnap.access.titleOf
import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.triggers.TileState
import io.github.apollodaniel.frostnap.core.triggers.tileState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/** The quick settings tile. It switches the profile that was chosen in the settings. */
class SwitchTile : TileService() {
    private val app get() = application as FrostnapApp
    private var listening: Job? = null
    private var alive = true

    /** The panel is open. */
    override fun onStartListening() {
        listening?.cancel()
        app.access.refresh()
        val settled = flow {
            emit(false)
            app.access.state.settled()
            emit(true)
        }
        listening = app.scope.launch {
            combine(app.settings.settings, app.freezer.activeProfiles, app.access.state, settled) { settings, active, access, settled ->
                // In the first moments, it would say that Shizuku is not running when it is.
                settings.access to
                    settings.tileState(active, if (settled || access is AccessState.Ready) access else AccessState.Connecting)
            }.collect { (kind, state) -> show(kind, state) }
        }
    }

    override fun onStopListening() {
        listening?.cancel()
    }

    override fun onDestroy() {
        listening?.cancel()
        alive = false
        super.onDestroy()
    }

    /** In the scope of the app, because the panel can close before the profile is frozen. */
    override fun onClick() {
        app.scope.launch {
            when (val switched = app.profileSwitch.switch(app.settings.settings.first().tileProfile)) {
                // The tile shows when all went well.
                is Switched.Done -> switched.notice?.takeIf { it.failed.isNotEmpty() }?.let { app.say(it) }

                // The home screen says what is missing. If the panel is gone by now, nothing should cover what came after it.
                is Switched.NoAccess, Switched.NoProfile -> if (alive) openApp()
            }
        }
    }

    private fun show(access: AccessKind, state: TileState) {
        val tile = qsTile ?: return
        // Android ignores the taps on a tile that is unavailable, and here a tap leads to what is missing. So it is never that.
        tile.state = if (state is TileState.Ready && state.active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = when (state) {
            TileState.NoProfile -> getString(R.string.app_name)
            is TileState.NoAccess -> state.profile.name
            is TileState.Ready -> state.profile.name
        }
        tile.subtitle = when (state) {
            TileState.NoProfile -> getString(R.string.tile_choose)
            is TileState.NoAccess -> getString(titleOf(access, state.access))
            is TileState.Ready -> getString(if (state.active) R.string.tile_frozen else R.string.state_free)
        }
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = MainActivity.intent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
