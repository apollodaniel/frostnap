package io.github.apollodaniel.frostnap.ui.history

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.screen.History
import io.github.apollodaniel.frostnap.core.screen.ScreenOffRun
import io.github.apollodaniel.frostnap.core.screen.toText
import java.io.IOException
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Saves the history as text where the person chooses. Android asks where, so no permission is needed. */
@Composable
internal fun ExportHistory(runs: List<ScreenOffRun>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { place ->
        if (place != null) scope.launch { context.say(if (context.write(place, runs)) R.string.export_done else R.string.export_failed) }
    }
    OutlinedButton(
        onClick = {
            try {
                choose.launch("frostnap-history.txt")
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "No app saves files", e)
                context.say(R.string.export_failed)
            }
        },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("exportHistory")
    ) { Text(stringResource(R.string.export_history)) }
}

private suspend fun Context.write(place: Uri, runs: List<ScreenOffRun>): Boolean = withContext(Dispatchers.IO) {
    try {
        val text = History(runs = runs).toText(ZoneId.systemDefault())
        // The file may have been there before, and longer.
        contentResolver.openOutputStream(place, "wt")?.use { it.write(text.toByteArray()) } != null
    } catch (e: IOException) {
        Log.w(TAG, "The history was not saved", e)
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "Android did not let the history be saved", e)
        false
    }
}

private fun Context.say(@StringRes text: Int) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

private const val TAG = "FrostnapScreen"
