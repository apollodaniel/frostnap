package io.github.apollodaniel.frostnap

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.w3c.dom.Element

/** Every text exists in English and in Brazilian Portuguese, with the same placeholders. */
class TranslationsTest {
    private val placeholder = Regex("""%(\d+\$)?[sd]""")

    private fun texts(folder: String): Map<String, String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$folder/strings.xml"))

        fun elements(tag: String) = document.getElementsByTagName(tag).let { nodes ->
            (0 until nodes.length).map { nodes.item(it) as Element }
        }
        // Each language has its own set of quantities, but all of them have this one.
        val plurals = elements("item").filter { it.getAttribute("quantity") == "other" }
            .associate { (it.parentNode as Element).getAttribute("name") to it.textContent }
        return plurals + elements("string").filter { it.getAttribute("translatable") != "false" }
            .associate { it.getAttribute("name") to it.textContent }
    }

    @Test
    fun `both languages have the same texts and placeholders`() {
        val english = texts("values")
        val portuguese = texts("values-pt-rBR")
        assertEquals(english.keys, portuguese.keys)
        english.forEach { (name, text) ->
            fun marks(value: String) = placeholder.findAll(value).map { it.value }.sorted().toList()
            assertEquals(marks(text), marks(portuguese.getValue(name)), name)
        }
    }
}
