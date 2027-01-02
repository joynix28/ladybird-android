// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** The texts of the browser, in the languages that it speaks. */
class StringsTest {
    private val resources = File("src/main/res")

    private fun texts(directory: String): Map<String, String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(resources, "$directory/strings.xml"))
        fun elements(name: String) = document.getElementsByTagName(name).let { nodes -> List(nodes.length) { nodes.item(it) as Element } }
        return elements("string").filter { it.getAttribute("translatable") != "false" }
            .associate { it.getAttribute("name") to it.textContent } +
            elements("plurals").associate { it.getAttribute("name") to it.textContent.trim() }
    }

    private val english = texts("values")
    private val french = texts("values-fr")

    private fun placeholders(text: String) = Regex("""%\d+\$[a-z]""").findAll(text).map { it.value }.toSortedSet()

    @Test
    fun `every text is there in French`() = assertEquals(english.keys, french.keys)

    @Test
    fun `no text is empty`() = assertTrue((english + french).values.none(String::isBlank))

    @Test
    fun `a text names the same things in both languages`() {
        assertEquals(english.mapValues { placeholders(it.value) }, french.mapValues { placeholders(it.value) })
    }

    @Test
    fun `every placeholder has a number`() {
        val unnumbered = (english + french).filterValues { Regex("""%[a-z]""").containsMatchIn(it) }
        assertEquals(emptyMap<String, String>(), unnumbered)
    }

    @Test
    fun `French texts say what was done rather than what the user did`() {
        val addressing = french.filterValues { Regex("""\b(vous|votre|vos|veuillez)\b""", RegexOption.IGNORE_CASE).containsMatchIn(it) }
        assertEquals(emptyMap<String, String>(), addressing)
    }

    @Test
    fun `French punctuation has its space`() {
        val wrong = french.filterValues { Regex("""[^\s ][?!;]""").containsMatchIn(it) }
        assertEquals(emptyMap<String, String>(), wrong)
    }

    @Test
    fun `apostrophes are typographic`() {
        assertEquals(emptyMap<String, String>(), (english + french).filterValues { '\'' in it })
    }
}
