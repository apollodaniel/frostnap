package io.github.apollodaniel.frostnap.ui.settings

import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.updates.hourToType
import io.github.apollodaniel.frostnap.core.updates.typedTime
import java.text.DateFormatSymbols

/**
 * With the keyboard and not with a clock face, which does not fit with large text. The fields of Material for this have
 * buttons for the morning and the afternoon that are too low to tap with ease.
 */
@Composable
internal fun TimeQuestion(minutes: Int, onCancel: () -> Unit, onChoose: (Int) -> Unit) {
    val with24Hours = DateFormat.is24HourFormat(LocalContext.current)
    var hour by rememberSaveable { mutableStateOf(hourToType(minutes, with24Hours).toString()) }
    var minute by rememberSaveable { mutableStateOf((minutes % 60).toString().padStart(2, '0')) }
    var afternoon by rememberSaveable { mutableStateOf(minutes >= 12 * 60) }
    val time = typedTime(hour, minute, afternoon.takeUnless { with24Hours })
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.reminder_time)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField(R.string.hour, hour, ImeAction.Next, "hour") { hour = it }
                    NumberField(R.string.minute, minute, ImeAction.Done, "minute") { minute = it }
                }
                if (!with24Hours) {
                    Row(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
                        DateFormatSymbols.getInstance().amPmStrings.forEachIndexed { half, name ->
                            FilterChip(
                                selected = afternoon == (half == 1),
                                onClick = { afternoon = half == 1 },
                                label = { Text(name) },
                                modifier = Modifier.testTag("half_$half")
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { time?.let(onChoose) }, enabled = time != null, modifier = Modifier.testTag("saveTime")) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
        modifier = Modifier.semantics { testTagsAsResourceId = true }
    )
}

@Composable
private fun RowScope.NumberField(@StringRes label: Int, value: String, action: ImeAction, tag: String, onChange: (String) -> Unit) =
    TextField(
        value = value,
        onValueChange = { text -> if (text.length <= 2 && text.all { it in '0'..'9' }) onChange(text) },
        label = { Text(stringResource(label)) },
        singleLine = true,
        // On the color of the dialog, where the text stands out more.
        colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = action),
        modifier = Modifier.weight(1f).testTag(tag)
    )
