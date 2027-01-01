package io.github.apollodaniel.frostnap.updates

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.apollodaniel.frostnap.FrostnapApp
import io.github.apollodaniel.frostnap.MainActivity
import io.github.apollodaniel.frostnap.R
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Unfreezes the apps, and only then opens the store. It is an activity because Android does not let a service or a
 * receiver open one from a notification. There is nothing to see in it but the wait.
 */
class UpdateActivity : ComponentActivity() {
    private val app get() = application as FrostnapApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store.entries.firstOrNull { it.name == intent.getStringExtra(STORE) }
        // Android may create it again when the phone turns. The first one is still at work.
        if (store == null || savedInstanceState != null) return finish()
        setContent {
            val text = stringResource(R.string.unfreezing)
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                CircularProgressIndicator(Modifier.semantics { contentDescription = text })
            }
        }
        // In the scope of the app, so that leaving this screen does not stop it in the middle.
        app.scope.launch {
            try {
                update(store)
            } catch (e: IOException) {
                Log.e("FrostnapUpdates", "The window could not be opened", e)
                tell(getString(R.string.update_failed))
            } finally {
                finish()
            }
        }
    }

    private suspend fun update(store: Store) {
        app.reminder.hide()
        // The app may have just started, and Shizuku takes a moment to answer.
        app.access.refresh()
        // The service starts first, while this screen is still there. Later, Android might refuse it, and nothing would close the window.
        val stuck = UpdateService.whileOpening(this) {
            withTimeoutOrNull(CONNECTION_MS) { app.access.service.first { it != null } }?.let { app.freezer.openWindow() }
        }
        if (stuck == null) {
            tell(getString(R.string.update_no_access))
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        if (stuck.isNotEmpty()) tell(resources.getQuantityString(R.plurals.update_stuck, stuck.size, stuck.size))
        if (!store.open(this)) tell(getString(R.string.store_did_not_open, getString(store.title)))
    }

    private fun tell(text: String) = Toast.makeText(app, text, Toast.LENGTH_LONG).show()

    companion object {
        private const val STORE = "store"
        private const val CONNECTION_MS = 8_000L

        fun intent(context: Context, store: Store): Intent = Intent(context, UpdateActivity::class.java)
            .putExtra(STORE, store.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun pending(context: Context, store: Store): PendingIntent =
            PendingIntent.getActivity(context, store.ordinal, intent(context, store), PendingIntent.FLAG_IMMUTABLE)
    }
}
