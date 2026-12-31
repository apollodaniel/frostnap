package io.github.apollodaniel.frostnap.ui.about

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.BuildConfig
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.ui.common.Page
import io.github.apollodaniel.frostnap.ui.common.openLink
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme

private const val PROJECT = "https://github.com/apollodaniel/frostnap"

@Composable
fun AboutScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Page(title = stringResource(R.string.about), modifier = modifier, onBack = onBack) {
        ListItem(supportingContent = { Text(BuildConfig.VERSION_NAME, Modifier.testTag("version")) }) {
            Text(stringResource(R.string.version))
        }
        LinkItem(stringResource(R.string.source_code), PROJECT.removePrefix("https://"), PROJECT, "sourceCode")
        LinkItem(stringResource(R.string.license), stringResource(R.string.license_text), "$PROJECT/blob/main/LICENSE", "license")
        LinkItem(
            stringResource(R.string.report_problem),
            stringResource(R.string.report_problem_text),
            "$PROJECT/issues/new/choose",
            "report"
        )

        Text(
            text = stringResource(R.string.thanks),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() }
        )
        LinkItem("Hail", stringResource(R.string.thanks_hail), "https://github.com/aistra0528/Hail", "hail")
        LinkItem("EnforceDoze", stringResource(R.string.thanks_enforcedoze), "https://github.com/Akylas/EnforceDoze", "enforceDoze")
        LinkItem("Shizuku", stringResource(R.string.thanks_shizuku), "https://github.com/RikkaApps/Shizuku", "shizuku")

        LinkItem(stringResource(R.string.created_by), "github.com/apollodaniel", "https://github.com/apollodaniel", "author")
    }
}

@Composable
private fun LinkItem(title: String, text: String, url: String, tag: String) {
    val context = LocalContext.current
    ListItem(
        supportingContent = { Text(text) },
        trailingContent = { Icon(painterResource(R.drawable.ic_open_in_new), contentDescription = null) },
        modifier = Modifier.clickable(role = Role.Button) { context.openLink(url) }.testTag(tag)
    ) {
        Text(title)
    }
}

@Preview
@Composable
private fun AboutPreview() = FrostnapTheme {
    AboutScreen({})
}
