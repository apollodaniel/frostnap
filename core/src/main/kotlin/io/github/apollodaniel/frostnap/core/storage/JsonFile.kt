package io.github.apollodaniel.frostnap.core.storage

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The file could not be read. */
class CorruptFileException(cause: Throwable) : Exception("The file is not valid", cause)

/** Reads and writes one kind of file. A file of another version may have fields that this one does not know. */
class JsonFile<T>(private val serializer: KSerializer<T>) {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun encode(value: T): String = json.encodeToString(serializer, value)

    fun decode(text: String): T = try {
        json.decodeFromString(serializer, text)
    } catch (e: SerializationException) {
        throw CorruptFileException(e)
    }
}
