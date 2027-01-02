package io.github.apollodaniel.frostnap.ui.history

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.freeze.FreezeResult
import io.github.apollodaniel.frostnap.core.screen.DozeOutcome
import io.github.apollodaniel.frostnap.core.screen.HoldReason
import io.github.apollodaniel.frostnap.core.screen.ScreenOffRun
import io.github.apollodaniel.frostnap.core.screen.SkipReason
import io.github.apollodaniel.frostnap.ui.apps.Loading
import io.github.apollodaniel.frostnap.ui.apps.problemOf
import io.github.apollodaniel.frostnap.ui.common.ListPage
import io.github.apollodaniel.frostnap.ui.settings.SwitchLines
import io.github.apollodaniel.frostnap.ui.theme.FrostnapTheme
import java.util.Locale

/** What was done each time the screen turned off, and what was not, with the reason. */
@Composable
fun HistoryScreen(runs: List<ScreenOffRun>?, labels: Map<String, String>, onBack: () -> Unit, modifier: Modifier = Modifier) {
    ListPage(title = stringResource(R.string.history), snackbar = null, modifier = modifier, onBack = onBack) {
        when {
            runs == null -> item { Loading() }

            runs.isEmpty() -> item {
                Text(stringResource(R.string.history_empty), Modifier.padding(16.dp).testTag("historyEmpty"))
            }

            else -> {
                item(key = "export") { ExportHistory(runs) }
                items(runs, key = { it.at }) { Run(it, labels) }
            }
        }
    }
}

@Composable
private fun Run(run: ScreenOffRun, labels: Map<String, String>) {
    val name = { app: String -> labels[app] ?: app }
    Column(Modifier.padding(16.dp).testTag("run"), Arrangement.spacedBy(4.dp)) {
        Text(
            text = DateUtils.formatDateTime(LocalContext.current, run.at, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }
        )
        for (reason in run.held) Line(stringResource(textOf(reason)), "held_${reason.name.lowercase()}")
        if (run.noAccess) {
            Line(stringResource(if (run.didSomething) R.string.history_access_lost else R.string.history_no_access), "runNoAccess")
        }
        if (run.useUnknown) Line(stringResource(R.string.history_use_unknown), "runUseUnknown")
        if (run.frozen.isNotEmpty()) {
            Line(stringResource(R.string.history_frozen, run.frozen.map(name).sorted().joinToString()), "runFrozen")
        }
        for (reason in SkipReason.entries) {
            val apps = run.skipped.filterValues { it == reason }.keys
            if (apps.isNotEmpty()) Line(stringResource(textOf(reason), apps.map(name).sorted().joinToString()), "run_${reason.name}")
        }
        for ((app, result) in run.failed) {
            val problem = problemOf(FreezeResult.entries.firstOrNull { it.name == result } ?: FreezeResult.REFUSED)
            Line(stringResource(R.string.history_not_frozen, name(app), stringResource(problem)), "runFailed")
        }
        SwitchLines(run) { text, tag -> Line(text, tag) }
        dozeOf(run)?.let { Line(it, "runDoze") }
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

@StringRes
private fun textOf(reason: SkipReason): Int = when (reason) {
    SkipReason.IN_USE -> R.string.history_in_use
    SkipReason.PLAYING -> R.string.history_playing
}

@StringRes
private fun textOf(reason: HoldReason): Int = when (reason) {
    HoldReason.CALL -> R.string.history_held_call
    HoldReason.PLAYING -> R.string.history_held_music
    HoldReason.SHARING -> R.string.history_held_sharing
    HoldReason.CHARGING -> R.string.history_held_charger
    HoldReason.ACCESS -> R.string.history_held_access
}

@Composable
private fun dozeOf(run: ScreenOffRun): String? = when (run.doze) {
    DozeOutcome.OFF -> null

    DozeOutcome.INTERRUPTED -> stringResource(R.string.history_doze_interrupted)

    DozeOutcome.CHARGING -> stringResource(R.string.history_doze_charging)

    DozeOutcome.FAILED -> stringResource(R.string.history_doze_failed)

    DozeOutcome.ASKED -> stringResource(R.string.history_doze_asked)

    DozeOutcome.ENTERED -> when {
        run.dozeSince != null -> stringResource(R.string.history_doze_now)
        run.dozeTime > 0 -> stringResource(R.string.history_doze, duration(run.dozeTime, currentLocale()))
        else -> stringResource(R.string.history_doze_unseen)
    }
}

@Composable
internal fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

/** As in "2 hr 5 min". Seconds only matter when there is nothing longer. */
internal fun duration(millis: Long, locale: Locale): String {
    val seconds = millis / 1_000
    val parts = when {
        seconds < 60 -> listOf(Measure(seconds, MeasureUnit.SECOND))
        seconds < 3_600 -> listOf(Measure(seconds / 60, MeasureUnit.MINUTE))
        else -> listOf(Measure(seconds / 3_600, MeasureUnit.HOUR), Measure(seconds % 3_600 / 60, MeasureUnit.MINUTE))
    }
    return MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT).formatMeasures(*parts.toTypedArray())
}

@Preview
@Composable
private fun HistoryPreview() = FrostnapTheme {
    val run = ScreenOffRun(
        at = 1_790_000_000_000,
        frozen = setOf("com.example.game"),
        skipped = mapOf("com.example.music" to SkipReason.PLAYING),
        doze = DozeOutcome.ENTERED,
        dozeTime = 7_500_000,
        ended = 1_790_007_500_000
    )
    HistoryScreen(listOf(run), emptyMap(), {})
}
