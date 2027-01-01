package io.github.apollodaniel.frostnap.ui.owner

import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import io.github.apollodaniel.frostnap.R

/** In the place of the switch. One that is off and cannot be tapped would not say why. */
@Composable
fun DozeUnavailable() = ListItem(
    supportingContent = { Text(stringResource(R.string.doze_unavailable)) },
    modifier = Modifier.testTag("dozeUnavailable")
) {
    Text(stringResource(R.string.enter_doze))
}
