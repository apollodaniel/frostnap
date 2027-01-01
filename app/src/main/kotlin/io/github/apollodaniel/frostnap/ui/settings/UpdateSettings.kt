package io.github.apollodaniel.frostnap.ui.settings

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.ui.common.Heading
import io.github.apollodaniel.frostnap.ui.common.SwitchItem
import io.github.apollodaniel.frostnap.updates.Store
import java.util.Calendar

/** Nothing of it is there without a store to open. */
@Composable
internal fun UpdateSettings(
    settings: Settings,
    stores: List<Store>,
    onChange: ((Settings) -> Settings) -> Unit,
    onUpdate: (Store) -> Unit
) {
    if (stores.isEmpty()) return
    var choosing by rememberSaveable { mutableStateOf(false) }
    Column {
        Heading(stringResource(R.string.updates))
        SwitchItem(
            stringResource(R.string.reminder),
            stringResource(R.string.reminder_setting_text),
            settings.updateReminder,
            "updateReminder"
        ) { on ->
            onChange { it.copy(updateReminder = on) }
        }
        if (settings.updateReminder) {
            ListItem(
                supportingContent = { Text(shown(settings.updateTime)) },
                modifier = Modifier.clickable(role = Role.Button) { choosing = true }.testTag("updateTime")
            ) {
                Text(stringResource(R.string.reminder_time))
            }
        }
        for (store in stores) {
            ListItem(modifier = Modifier.clickable(role = Role.Button) { onUpdate(store) }.testTag("update_${store.name.lowercase()}")) {
                Text(stringResource(R.string.update_now, stringResource(store.title)))
            }
        }
    }
    if (choosing) {
        TimeQuestion(settings.updateTime, onCancel = { choosing = false }) { time ->
            onChange { it.copy(updateTime = time) }
            choosing = false
        }
    }
}

/** With the keyboard and not with a clock face, which does not fit with large text. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeQuestion(minutes: Int, onCancel: () -> Unit, onChoose: (Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = minutes / 60, initialMinute = minutes % 60)
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.reminder_time)) },
        text = { TimeInput(state) },
        confirmButton = {
            TextButton(onClick = { onChoose(state.hour * 60 + state.minute) }, modifier = Modifier.testTag("saveTime")) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
        modifier = Modifier.semantics { testTagsAsResourceId = true }
    )
}

/** As the phone shows the time, with 12 or 24 hours. */
@Composable
private fun shown(minutes: Int): String {
    val time = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, minutes / 60)
        set(Calendar.MINUTE, minutes % 60)
    }
    return DateFormat.getTimeFormat(LocalContext.current).format(time.time)
}
