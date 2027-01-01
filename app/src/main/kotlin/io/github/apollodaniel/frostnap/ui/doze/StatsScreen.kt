package io.github.apollodaniel.frostnap.ui.doze

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.doze.DozeStats
import io.github.apollodaniel.frostnap.core.doze.DozeTotals
import io.github.apollodaniel.frostnap.ui.apps.Loading
import io.github.apollodaniel.frostnap.ui.common.ListPage
import io.github.apollodaniel.frostnap.ui.history.currentLocale
import io.github.apollodaniel.frostnap.ui.history.duration
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What Doze did in the last 30 days, all together and day by day. */
@Composable
internal fun StatsScreen(stats: DozeStats?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(currentLocale())
    ListPage(title = stringResource(R.string.stats), snackbar = null, modifier = modifier, onBack = onBack) {
        when {
            stats == null -> item { Loading() }

            stats.days.isEmpty() -> item { Text(stringResource(R.string.stats_empty), Modifier.padding(16.dp).testTag("statsEmpty")) }

            else -> {
                item(key = "total") { Totals(stringResource(R.string.stats_total), stats.total, "total") }
                items(stats.newest, key = { it.first.toEpochDay() }) { (day, totals) -> Totals(date.format(day), totals, "day") }
                item(key = "note") {
                    Text(
                        stringResource(R.string.stats_note),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp).testTag("statsNote")
                    )
                }
            }
        }
    }
}

@Composable
private fun Totals(title: String, totals: DozeTotals, tag: String) {
    val locale = currentLocale()
    val time = { millis: Long -> duration(millis, locale) }
    Column(Modifier.padding(16.dp).testTag("stats_$tag"), Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Line(stringResource(R.string.stats_doze, time(totals.doze), time(totals.screenOff)), "${tag}Doze")
        Line(pluralStringResource(R.plurals.stats_windows, totals.windows, totals.windows), "${tag}Windows")
        if (totals.onBattery > 0) {
            Line(stringResource(R.string.stats_battery, totals.battery, time(totals.onBattery)), "${tag}Battery")
        }
    }
    HorizontalDivider()
}

@Composable
private fun Line(text: String, tag: String) = Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.testTag(tag)
)

@Preview
@Composable
private fun StatsPreview() = FrostnapTheme {
    StatsScreen(DozeStats(days = mapOf(20_000L to DozeTotals(28_800_000, 25_200_000, 3, 4, 28_800_000))), {})
}
