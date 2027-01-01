package io.github.apollodaniel.frostnap

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import io.github.apollodaniel.frostnap.screen.ScreenService
import io.github.apollodaniel.frostnap.ui.FrostnapUi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val app get() = application as FrostnapApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FrostnapUi(
                app.access,
                app.accessActions,
                app.settings,
                app.freezer,
                app.freezeActions,
                app.history,
                app.shortcuts,
                app.backups,
                app.doze
            )
        }
    }

    override fun onResume() {
        super.onResume()
        // Shizuku may have been installed, started or opened while this app was in the background.
        app.access.refresh()
        // And apps may have been frozen or unfrozen by something else.
        app.scope.launch { app.freezer.refresh() }
        // The service gives back what was turned off, also when nothing else needs it any more.
        lifecycleScope.launch {
            if (app.settings.settings.first().changesSystem && app.switches.pending.first()) ScreenService.start(this@MainActivity)
        }
    }

    companion object {
        /** The same as the icon of the app, so that one that was open comes back where it was. */
        fun intent(context: Context): Intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
