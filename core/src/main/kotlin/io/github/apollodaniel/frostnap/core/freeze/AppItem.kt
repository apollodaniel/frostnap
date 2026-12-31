package io.github.apollodaniel.frostnap.core.freeze

import java.text.Normalizer

/** One line of the list. */
data class AppItem(val name: String, val label: String, val system: Boolean, val state: AppState)

/**
 * What the list shows, in alphabetical order.
 *
 * The apps of the system stay out until they are asked for, except the ones Frostnap froze: those can always be found.
 */
fun List<AppItem>.matching(query: String, withSystem: Boolean): List<AppItem> {
    val wanted = query.trim().simplified()
    return filter { withSystem || !it.system || it.state is AppState.Frozen }
        .filter { wanted in it.label.simplified() || wanted in it.name.lowercase() }
        .sortedWith(compareBy({ it.label.simplified() }, { it.name }))
}

/** Without accents and capital letters, so that "cafe" finds "Café". */
private fun String.simplified(): String = Normalizer.normalize(this, Normalizer.Form.NFD).replace(accents, "").lowercase()

private val accents = Regex("\\p{Mn}+")
