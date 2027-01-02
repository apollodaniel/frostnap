package io.github.apollodaniel.frostnap.core.screen

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The history as text, to go with a bug report. It has only package names, times and results, and always in English, so that
 * whoever reads it does not depend on the language of the phone. The profiles stay out, because people give them their names.
 */
fun History.toText(zone: ZoneId): String {
    fun time(at: Long) = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(Instant.ofEpochSecond(at / 1_000).atZone(zone))
    return runs.joinToString("\n") { run ->
        buildString {
            appendLine("off: ${time(run.at)}")
            run.ended?.let { appendLine("on: ${time(it)}") }
            for (reason in run.held) appendLine("Waited ${reason.name}")
            if (run.noAccess) appendLine("NO_ACCESS")
            if (run.useUnknown) appendLine("USE_UNKNOWN")
            for (app in run.frozen.sorted()) appendLine("$app DONE")
            for ((app, reason) in run.skipped.toSortedMap()) appendLine("$app ${reason.name}")
            for ((app, result) in run.failed.toSortedMap()) appendLine("$app $result")
            appendLine("Doze ${run.doze.name}")
            run.dozeSince?.let { appendLine("Doze since: ${time(it)}") }
            if (run.dozeTime > 0) appendLine("Doze time: ${run.dozeTime / 1_000} s")
        }
    }
}
