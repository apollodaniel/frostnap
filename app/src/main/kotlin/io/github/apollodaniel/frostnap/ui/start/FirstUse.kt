package io.github.apollodaniel.frostnap.ui.start

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.access.AccessKind
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.privileged.IPrivilegedService
import io.github.apollodaniel.frostnap.ui.common.Page
import io.github.apollodaniel.frostnap.ui.home.AccessCard
import io.github.apollodaniel.frostnap.ui.home.HomeActions
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme

private enum class Step { ACCESS, CHECK, PROFILE }

/** From the installation to the first profile: the access, a check that it works, and the apps. */
@Composable
fun FirstUse(
    access: AccessKind,
    state: AccessState,
    choices: List<AccessChoice>,
    service: IPrivilegedService?,
    apps: List<AppItem>?,
    busy: Set<String>,
    onRequestPermission: () -> Unit,
    onRetry: () -> Unit,
    onSave: (Profile) -> Unit,
    onEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    var reached by rememberSaveable { mutableStateOf(Step.ACCESS) }
    // Without access there is nothing to choose from, and the step before says what is missing.
    val step = if (reached == Step.PROFILE && state !is AccessState.Ready) Step.CHECK else reached
    val back = { reached = if (step == Step.PROFILE) Step.CHECK else Step.ACCESS }

    BackHandler(enabled = step != Step.ACCESS, onBack = back)
    when (step) {
        Step.ACCESS -> Page(stringResource(R.string.app_name), modifier, actions = { Skip(onEnd) }) {
            StepTitle(step, stringResource(R.string.first_access_title), stringResource(R.string.first_access_text))
            choices.forEach { choice ->
                AccessOption(choice) {
                    reached = Step.CHECK
                    choice.onChoose()
                }
            }
        }

        Step.CHECK -> Page(stringResource(R.string.app_name), modifier, onBack = back, actions = { Skip(onEnd) }) {
            StepTitle(step, stringResource(R.string.first_check_title))
            AccessCard(
                access,
                state,
                HomeActions(onRequestPermission = onRequestPermission, onRetry = onRetry, onChooseAccess = back, onOpenOwner = back)
            )
            if (state is AccessState.Ready) {
                Button(
                    onClick = { reached = Step.PROFILE },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("continue")
                ) { Text(stringResource(R.string.next)) }
            }
        }

        Step.PROFILE -> ProfileStep(
            title = { StepTitle(step, stringResource(R.string.first_profile_title), stringResource(R.string.first_profile_text)) },
            apps = apps,
            service = service,
            busy = busy,
            onSave = onSave,
            onSkip = { Skip(onEnd) },
            onBack = back,
            modifier = modifier
        )
    }
}

@Composable
private fun Skip(onSkip: () -> Unit) = TextButton(onClick = onSkip, modifier = Modifier.testTag("skipFirstUse")) {
    Text(stringResource(R.string.skip))
}

@Composable
private fun StepTitle(step: Step, title: String, text: String? = null) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.step, step.ordinal + 1, Step.entries.size),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        if (text != null) Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun AccessOption(choice: AccessChoice, onChoose: () -> Unit) {
    Surface(
        onClick = onChoose,
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).semantics { role = Role.Button }.testTag(choice.tag)
    ) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
            Text(stringResource(choice.title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(choice.text), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Preview
@Composable
private fun FirstUsePreview() = FrostnapTheme {
    val choice = AccessChoice("access_shizuku", R.string.shizuku, R.string.shizuku_text) {}
    FirstUse(AccessKind.SHIZUKU, AccessState.NeedsPermission, listOf(choice), null, emptyList(), emptySet(), {}, {}, {}, {})
}
