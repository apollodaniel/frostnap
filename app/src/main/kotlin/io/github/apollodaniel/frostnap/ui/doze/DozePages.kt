package io.github.apollodaniel.frostnap.ui.doze

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.doze.Exemption
import io.github.apollodaniel.frostnap.core.freeze.AppItem
import io.github.apollodaniel.frostnap.core.freeze.AppState
import io.github.apollodaniel.frostnap.core.settings.Settings
import io.github.apollodaniel.frostnap.doze.Exemptions
import io.github.apollodaniel.frostnap.doze.StatsStore
import kotlinx.coroutines.launch

/** What the settings open about Doze. */
enum class DozePage(val tag: String, @param:StringRes val title: Int, @param:StringRes val text: Int) {
    EXEMPT("openExempt", R.string.doze_exempt, R.string.doze_exempt_text),
    SILENT("openSilent", R.string.silent, R.string.silent_text),
    STATS("openStats", R.string.stats, R.string.stats_text)
}

/** The lines of the settings. */
@Composable
internal fun DozeLinks(onOpen: (DozePage) -> Unit) = Column {
    for (page in DozePage.entries) {
        ListItem(
            supportingContent = { Text(stringResource(page.text)) },
            modifier = Modifier.clickable(role = Role.Button) { onOpen(page) }.testTag(page.tag)
        ) {
            Text(stringResource(page.title))
        }
    }
}

@Composable
internal fun DozePageScreen(
    page: DozePage,
    settings: Settings,
    apps: List<AppItem>?,
    exemptions: Exemptions,
    stats: StatsStore,
    onChange: ((Settings) -> Settings) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) = when (page) {
    DozePage.EXEMPT -> ExemptApps(apps, exemptions, onBack, modifier)
    DozePage.SILENT -> SilentApps(apps, settings.silentInDoze, onChange, onBack, modifier)
    DozePage.STATS -> StatsScreen(stats.stats.collectAsStateWithLifecycle(null).value, onBack, modifier)
}

@Composable
private fun ExemptApps(apps: List<AppItem>?, exemptions: Exemptions, onBack: () -> Unit, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val exempt by exemptions.apps.collectAsStateWithLifecycle()
    // The list can also be changed in the settings of Android.
    LifecycleResumeEffect(exemptions) {
        scope.launch { exemptions.refresh() }
        onPauseOrDispose {}
    }
    val found = exempt
    val fromSystem = stringResource(R.string.doze_exempt_system)
    val all = remember(apps, found) {
        // Android may have in its list what Frostnap leaves out of its own, such as a package without code.
        if (apps == null || found == null) {
            null
        } else {
            apps + (found.keys - apps.map { it.name }.toSet()).map { AppItem(it, it, system = true, state = AppState.Free) }
        }
    }
    AppChoice(
        title = stringResource(R.string.doze_exempt),
        text = stringResource(R.string.doze_exempt_more),
        apps = all,
        chosen = found.orEmpty().keys,
        locked = found.orEmpty().filterValues { it == Exemption.SYSTEM }.mapValues { fromSystem },
        onChoose = { name, on -> scope.launch { exemptions.set(name, on) } },
        onBack = onBack,
        modifier = modifier
    )
}

/** The ones the phone cannot do without are not offered: Android does not hide what most of them show. */
@Composable
private fun SilentApps(
    apps: List<AppItem>?,
    chosen: Set<String>,
    onChange: ((Settings) -> Settings) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier
) = AppChoice(
    title = stringResource(R.string.silent),
    text = stringResource(R.string.silent_more),
    apps = remember(apps, chosen) { apps?.filter { it.state !is AppState.Protected || it.name in chosen } },
    chosen = chosen,
    onChoose = { name, on -> onChange { it.copy(silentInDoze = if (on) it.silentInDoze + name else it.silentInDoze - name) } },
    onBack = onBack,
    modifier = modifier
)
