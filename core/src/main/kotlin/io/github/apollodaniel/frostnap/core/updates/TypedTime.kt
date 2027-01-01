package io.github.apollodaniel.frostnap.core.updates

/** What was typed in the two fields, in minutes after midnight, or null while it is not a time. [afternoon] is null with 24 hours. */
fun typedTime(hour: String, minute: String, afternoon: Boolean?): Int? {
    val minutes = numberIn(minute, 0..59) ?: return null
    if (afternoon == null) return numberIn(hour, 0..23)?.let { it * 60 + minutes }
    // 12 comes before 1: 12:30 AM is half an hour after midnight.
    return numberIn(hour, 1..12)?.let { (it % 12 + if (afternoon) 12 else 0) * 60 + minutes }
}

/** The hour as it is typed: 20 is 8 in the afternoon. */
fun hourToType(minutes: Int, with24Hours: Boolean): Int {
    val hour = minutes / 60
    return if (with24Hours) hour else (hour + 11) % 12 + 1
}

private fun numberIn(text: String, range: IntRange): Int? =
    text.takeIf { it.length in 1..2 && it.all { c -> c in '0'..'9' } }?.toInt()?.takeIf { it in range }
