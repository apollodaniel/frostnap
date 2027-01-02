package io.github.apollodaniel.frostnap.ui.profiles

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.profiles.ProfileColor
import io.github.apollodaniel.frostnap.core.profiles.ProfileItem
import io.github.apollodaniel.frostnap.freeze.FreezeActions
import io.github.apollodaniel.frostnap.ui.apps.Loading
import io.github.apollodaniel.frostnap.ui.home.HomeActions

/** Null while the apps are being read. */
fun LazyListScope.profileList(profiles: List<ProfileItem>?, busy: Set<String>, on: HomeActions) {
    when {
        profiles == null -> item(key = "loading") { Loading() }

        profiles.isEmpty() -> item(key = "empty") { NoProfile(on.onNewProfile) }

        else -> {
            val waiting = FreezeActions.NO_PROFILE in busy
            item(key = "none") { NoneRow(chosen = profiles.none { it.active }, waiting) { on.onChooseProfile(null) } }
            items(profiles, key = { it.profile.id }) { ProfileRow(it, waiting || it.profile.id in busy, on) }
            // The button that floats over the list would hide the last one.
            item(key = "end") { Box(Modifier.padding(top = 88.dp)) }
        }
    }
}

/** The way back from any profile. */
@Composable
private fun NoneRow(chosen: Boolean, busy: Boolean, onChoose: () -> Unit) {
    val name = stringResource(R.string.none)
    ListItem(
        leadingContent = {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
                Icon(painterResource(R.drawable.ic_lock_open), contentDescription = null)
            }
        },
        supportingContent = { Text(stringResource(R.string.none_text)) },
        trailingContent = { if (chosen) ChosenMark(Modifier.testTag("chosenNone")) else ChooseButton(name, busy, "chooseNone", onChoose) },
        modifier = Modifier.testTag("noneRow")
    ) {
        Text(name)
    }
}

@Composable
private fun ChosenMark(modifier: Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
        Icon(painterResource(R.drawable.ic_check_circle), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.chosen), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

/** With only "Choose", a screen reader would say the same for every button of the list. */
@Composable
private fun ChooseButton(name: String, busy: Boolean, tag: String, onClick: () -> Unit) {
    val description = stringResource(R.string.choose_this, name)
    FilledTonalButton(
        onClick = onClick,
        enabled = !busy,
        modifier = Modifier.testTag(tag).semantics { contentDescription = description }
    ) { Text(stringResource(R.string.choose)) }
}

@Composable
private fun ProfileRow(item: ProfileItem, busy: Boolean, on: HomeActions) {
    val profile = item.profile
    ListItem(
        leadingContent = { ProfileBadge(profile, 40.dp) },
        supportingContent = { Text(stateOf(item), Modifier.testTag("profileState_${profile.name}")) },
        trailingContent = {
            if (item.active) {
                ChosenMark(Modifier.testTag("chosenProfile_${profile.name}"))
            } else if (item.apps.isNotEmpty()) {
                ChooseButton(profile.name, busy, "chooseProfile_${profile.name}") { on.onChooseProfile(profile) }
            }
        },
        modifier = Modifier.clickable { on.onOpenProfile(profile) }.testTag("profile_${profile.name}")
    ) {
        Text(profile.name)
    }
}

@Composable
fun stateOf(item: ProfileItem): String = when {
    item.active -> stringResource(R.string.profile_active, item.frozen, item.apps.size)
    item.apps.isEmpty() -> stringResource(R.string.profile_empty)
    else -> pluralStringResource(R.plurals.profile_apps, item.apps.size, item.apps.size)
}

/** The color and the first letter of the profile. The name is always next to it, so a screen reader skips it. */
@Composable
fun ProfileBadge(profile: Profile, size: Dp, modifier: Modifier = Modifier) {
    Surface(color = profile.color.tone, contentColor = Color.White, shape = CircleShape, modifier = modifier.size(size)) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.clearAndSetSemantics {}) {
            // It has to fit in the circle, so it does not grow with the text of the system.
            val letter = with(LocalDensity.current) { (size / 2).toSp() }
            Text(profile.name.take(profile.name.offsetByCodePoints(0, minOf(1, profile.name.length))).uppercase(), fontSize = letter)
        }
    }
}

/** Dark enough for white letters, in both themes. */
val ProfileColor.tone: Color
    get() = when (this) {
        ProfileColor.BLUE -> Color(0xFF2F5DA8)
        ProfileColor.GREEN -> Color(0xFF2E6B3F)
        ProfileColor.ORANGE -> Color(0xFF9A4A00)
        ProfileColor.PINK -> Color(0xFFA0356B)
        ProfileColor.PURPLE -> Color(0xFF6A4BA3)
        ProfileColor.GRAY -> Color(0xFF5B5F66)
    }

@Composable
private fun NoProfile(onNew: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp).testTag("noProfile")
    ) {
        Text(
            text = stringResource(R.string.no_profile_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() }
        )
        Text(stringResource(R.string.no_profile_text), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Button(onClick = onNew, modifier = Modifier.padding(top = 8.dp).testTag("newProfile")) {
            Text(stringResource(R.string.new_profile))
        }
    }
}

/** The version of this button with a text and an icon as parameters hides the text from a screen reader. */
@Composable
fun NewProfileButton(onClick: () -> Unit) = ExtendedFloatingActionButton(onClick = onClick, modifier = Modifier.testTag("newProfile")) {
    Icon(painterResource(R.drawable.ic_add), contentDescription = null)
    Spacer(Modifier.width(12.dp))
    Text(stringResource(R.string.new_profile))
}
