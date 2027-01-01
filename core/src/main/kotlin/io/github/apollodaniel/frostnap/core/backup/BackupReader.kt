package io.github.apollodaniel.frostnap.core.backup

import io.github.apollodaniel.frostnap.core.freeze.PackageNames
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Finds out which app wrote the files, and reads them. They come from outside, so nothing in them is taken for granted. */
object BackupReader {
    /** For all the files together. A backup with thousands of apps is smaller. */
    const val MAX_BYTES = 1024 * 1024

    /** Real backups have up to 4 levels. Reading thousands of them could take all the memory of the thread. */
    private const val MAX_LEVELS = 32

    /** Hail has its apps and its tags in two files. Any other backup is a single one. */
    fun read(files: List<String>, newId: () -> String): Backup {
        if (files.sumOf { it.length.toLong() } > MAX_BYTES) throw BackupException(BackupProblem.TOO_BIG)
        val parts = files.map { part(it.removePrefix(BYTE_ORDER_MARK).trim()) }
        val single = parts.singleOrNull()
        return when {
            single is Part.Own -> OwnFile.read(single.root)
            single is Part.EnforceDoze -> EnforceDozeFile.read(single.root, newId)
            parts.isEmpty() -> throw BackupException(BackupProblem.UNREADABLE)
            parts.all { it is Part.Hail } -> HailFiles.read(parts.map { (it as Part.Hail).content }, newId)
            else -> throw BackupException(BackupProblem.MIXED)
        }
    }

    private sealed interface Part {
        class Own(val root: JsonObject) : Part
        class EnforceDoze(val root: JsonObject) : Part
        class Hail(val content: JsonArray) : Part
    }

    private fun part(text: String): Part {
        // Hail copies the name alone when there is only one app.
        if ('.' in text && PackageNames.isValid(text)) return Part.Hail(JsonArray(listOf(JsonPrimitive(text))))
        if (!text.startsWith('{') && !text.startsWith('[')) throw BackupException(BackupProblem.UNKNOWN)
        if (levels(text) > MAX_LEVELS) damaged()
        val root = try {
            Json.parseToJsonElement(text)
        } catch (e: SerializationException) {
            damaged(e)
        }
        return when {
            root is JsonArray && HailFiles.knows(root) -> Part.Hail(root)
            root is JsonObject && root.text("app") == OwnFile.APP -> Part.Own(root)
            root is JsonObject && root.text("app") == EnforceDozeFile.APP -> Part.EnforceDoze(root)
            else -> throw BackupException(BackupProblem.UNKNOWN)
        }
    }

    private fun levels(text: String): Int {
        var level = 0
        var deepest = 0
        var quoted = false
        var escaped = false
        for (char in text) {
            when {
                escaped -> escaped = false
                quoted && char == '\\' -> escaped = true
                char == '"' -> quoted = !quoted
                quoted -> Unit
                char == '[' || char == '{' -> deepest = maxOf(deepest, ++level)
                char == ']' || char == '}' -> level--
            }
        }
        return deepest
    }

    private const val BYTE_ORDER_MARK = "\uFEFF"
}

/** Null when it is not there, or is not a text. */
internal fun JsonObject.text(key: String): String? = this[key]?.text

internal val JsonElement.text: String? get() = (this as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

/** A package name goes from here to a privileged call, so one that Android would not accept condemns the file. */
internal fun JsonElement.packageName(): String = text?.takeIf(PackageNames::isValid) ?: damaged()
