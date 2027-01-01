package io.github.apollodaniel.frostnap.core.backup

import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.core.profiles.ProfileColor
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Hail has no backup file. What can be read is the list that it copies, which has only the names of the apps, and the two files
 * that it keeps for itself, `apps.json` and `tags.json`, which only root can reach.
 */
internal object HailFiles {
    private const val NAME = "Hail"

    /** The tag that an app has before it gets another. */
    private const val DEFAULT_TAG = 0

    private class App(val name: String, val tags: List<Int>, val pinned: Boolean, val whitelisted: Boolean)

    fun knows(content: JsonArray): Boolean = isList(content) || isApps(content) || isTags(content)

    private fun isList(content: JsonArray) = content.isNotEmpty() && content.all { it is JsonPrimitive && it.isString }

    /** Also without any app, as Hail leaves it after the last one is taken out. */
    private fun isApps(content: JsonArray) = content.all { it is JsonObject && "package" in it }

    private fun isTags(content: JsonArray) = content.isNotEmpty() && content.all { it is JsonObject && "tag" in it && "id" in it }

    fun read(contents: List<JsonArray>, newId: () -> String): Backup {
        val (apps, others) = contents.partition(::isApps)
        val tags = others.filter(::isTags)
        val lists = others - tags.toSet()
        return when {
            contents.size == 1 && lists.size == 1 -> list(lists.single(), newId)
            contents.size == 1 && tags.size == 1 -> throw BackupException(BackupProblem.ONLY_TAGS)
            apps.size == 1 && lists.isEmpty() && tags.size <= 1 -> withTags(apps.single(), tags.singleOrNull(), newId)
            else -> throw BackupException(BackupProblem.MIXED)
        }
    }

    private fun list(names: JsonArray, newId: () -> String) = Backup(
        source = BackupSource.HAIL,
        profiles = listOf(Profile(newId(), NAME, apps = names.map { it.packageName() }.toSet())),
        missing = setOf(Missing.HAIL_TAGS, Missing.HAIL_OPTIONS)
    )

    private fun withTags(content: JsonArray, tagContent: JsonArray?, newId: () -> String): Backup {
        val apps = content.map(::app)
        val names = tagContent?.associate { tag ->
            tag as JsonObject
            tag.getValue("id").int() to (tag.text("tag") ?: damaged()).trim().take(MAX_TEXT).ifEmpty { NAME }
        }
        val used = apps.flatMap { it.tags }.toSet()
        // In the order of the tabs of Hail, and then the ones without a name.
        val order = names.orEmpty().keys.filter { it in used } + (used - names.orEmpty().keys).sorted()
        val profiles = order.mapIndexed { index, tag ->
            Profile(
                id = newId(),
                name = names?.get(tag) ?: if (tag == DEFAULT_TAG) NAME else "$NAME $tag",
                color = ProfileColor.entries[index % ProfileColor.entries.size],
                apps = apps.filter { tag in it.tags }.map { it.name }.toSet()
            )
        }
        val missing = buildSet {
            add(Missing.HAIL_OPTIONS)
            if (names == null) add(Missing.HAIL_TAG_NAMES)
            if (apps.any { it.pinned }) add(Missing.HAIL_PINNED)
            if (apps.any { it.whitelisted }) add(Missing.HAIL_WHITELIST)
        }
        return Backup(BackupSource.HAIL, profiles, missing)
    }

    /** Hail 1.10 changed `tag`, with one number, to `tags`, with a list of them. */
    private fun app(content: JsonElement): App {
        content as JsonObject
        val tags = when (val many = content["tags"]) {
            null -> listOf(content["tag"]?.int() ?: DEFAULT_TAG)
            is JsonArray -> many.map { it.int() }
            else -> damaged()
        }
        return App(
            name = content.getValue("package").packageName(),
            // Without any tag, the app is still one that the person chose.
            tags = tags.ifEmpty { listOf(DEFAULT_TAG) },
            pinned = content.flag("pinned"),
            whitelisted = content.flag("whitelisted")
        )
    }

    private fun JsonElement.int(): Int = (this as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull ?: damaged()

    private fun JsonObject.flag(key: String): Boolean {
        val value = this[key] ?: return false
        return (value as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: damaged()
    }
}
