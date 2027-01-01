package io.github.apollodaniel.frostnap.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.ui.common.Heading
import io.github.apollodaniel.frostnap.ui.common.SwitchItem

/** What everything waits for, with the screen off. A call is not here as a choice, because it always is one of them. */
@Composable
internal fun ExceptionSettings(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    Column {
        Heading(stringResource(R.string.exceptions))
        Text(
            text = stringResource(R.string.exceptions_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        SwitchItem(
            stringResource(R.string.wait_music),
            stringResource(R.string.wait_music_text),
            settings.waitForMusic,
            "waitForMusic"
        ) { on ->
            onChange { it.copy(waitForMusic = on) }
        }
        SwitchItem(
            stringResource(R.string.wait_sharing),
            stringResource(R.string.wait_sharing_text),
            settings.waitForSharing,
            "waitForSharing"
        ) { on ->
            onChange { it.copy(waitForSharing = on) }
        }
        SwitchItem(
            stringResource(R.string.wait_charger),
            stringResource(R.string.wait_charger_text),
            settings.waitForCharger,
            "waitForCharger"
        ) { on ->
            onChange { it.copy(waitForCharger = on) }
        }
        SwitchItem(
            stringResource(R.string.keep_open_app),
            stringResource(R.string.keep_open_app_text),
            settings.keepOpenApp,
            "keepOpenApp"
        ) { on ->
            onChange { it.copy(keepOpenApp = on) }
        }
    }
}
