package io.github.apollodaniel.frostnap

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.w3c.dom.Element

/**
 * Every text exists in English and in Brazilian Portuguese, with the same placeholders. Lint finds one that has no
 * translation, but not one that is empty.
 */
class TranslationsTest {
    private val placeholder = Regex("""%(\d+\$)?[sd]""")

    /** The quantities that each language needs, because Android fails or falls back without them. */
    private val languages = mapOf("values" to setOf("one", "other"), "values-pt-rBR" to setOf("one", "many", "other"))

    /** By name, and by name and quantity for the plurals. */
    private fun texts(folder: String): Map<String, String> = File("src/main/res/$folder").listFiles { it.extension == "xml" }!!
        .flatMap { file ->
            val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)

            fun elements(tag: String) = document.getElementsByTagName(tag).let { nodes ->
                (0 until nodes.length).map { nodes.item(it) as Element }
            }
            val plurals = elements("item").filter { it.hasAttribute("quantity") }
                .map { "${(it.parentNode as Element).getAttribute("name")}/${it.getAttribute("quantity")}" to it.textContent }
            plurals + elements("string").filter { it.getAttribute("translatable") != "false" }
                .map { it.getAttribute("name") to it.textContent }
        }.toMap()

    private fun names(texts: Map<String, String>) = texts.keys.map { it.substringBefore("/") }.toSet()

    @Test
    fun `no text is missing in either language`() {
        val (english, portuguese) = languages.keys.map { names(texts(it)) }
        assertEquals(emptySet<String>(), english - portuguese, "Missing in Brazilian Portuguese")
        assertEquals(emptySet<String>(), portuguese - english, "Missing in English")
    }

    @Test
    fun `no text is empty`() {
        languages.keys.forEach { folder ->
            assertEquals(emptySet<String>(), texts(folder).filterValues { it.isBlank() }.keys, "Empty in $folder")
        }
    }

    @Test
    fun `every plural has the quantities of its language`() {
        languages.forEach { (folder, quantities) ->
            texts(folder).keys.filter { "/" in it }.groupBy({ it.substringBefore("/") }, { it.substringAfter("/") })
                .forEach { (name, present) -> assertEquals(quantities, present.toSet(), "$name in $folder") }
        }
    }

    @Test
    fun `the placeholders are the same`() {
        fun marks(text: String) = placeholder.findAll(text).map { it.value }.sorted().toList()
        val english = texts("values")
        texts("values-pt-rBR").forEach { (name, text) ->
            val original = english[name] ?: english["${name.substringBefore("/")}/other"] ?: return@forEach
            assertEquals(marks(original), marks(text), name)
        }
    }
}
