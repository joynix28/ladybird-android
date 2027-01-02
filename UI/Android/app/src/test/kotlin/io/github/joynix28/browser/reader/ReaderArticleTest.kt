// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.reader

import io.github.joynix28.browser.engine.PageNode
import io.github.joynix28.browser.reader.ReaderArticle.Block
import io.github.joynix28.browser.reader.ReaderArticle.Span
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderArticleTest {
    /** A node as it is written here, which [flatten] numbers as the engine does. */
    private class Element(
        val role: String,
        val name: String = "",
        val display: String = "",
        val level: Int = 0,
        val url: String = "",
        val children: List<Element> = emptyList(),
    )

    private fun text(content: String) = Element("text", content)

    private fun block(role: String, vararg children: Element) = Element(role, display = "block", children = children.toList())

    private fun paragraph(content: String) = block("paragraph", text(content))

    private fun heading(level: Int, content: String) =
        Element("heading", display = "block", level = level, children = listOf(text(content)))

    private fun link(content: String, url: String) = Element("link", url = url, children = listOf(text(content)))

    private fun flatten(root: Element): List<PageNode> {
        val nodes = mutableListOf<PageNode>()
        var nextId = 1L
        fun add(element: Element, parent: Long): Long {
            val id = nextId++
            val index = nodes.size
            val node = PageNode(
                id, parent, emptyList(), element.role, element.name, element.display, 0, 0, 0, 0, element.level, element.url,
                "", "", false, false, false, false, 0, 0, "",
            )
            nodes += node
            nodes[index] = node.copy(children = element.children.map { add(it, id) })
            return id
        }
        add(root, -1)
        return nodes
    }

    private val longText = List(100) { "word" }.joinToString(" ")

    private fun article(vararg children: Element, title: String = "Title") =
        ReaderArticle.from(flatten(block("document", block("main", *children, paragraph(longText)))), title)!!

    private fun blocks(vararg children: Element): List<Block> = article(*children).blocks.dropLast(1)

    @Test
    fun `a page without text is no article`() {
        assertNull(ReaderArticle.from(emptyList(), "Title"))
        assertNull(ReaderArticle.from(flatten(block("document", paragraph("Only a few words"))), "Title"))
    }

    @Test
    fun `headings and paragraphs are kept in their order`() {
        assertEquals(
            listOf(Block.Heading(2, "First"), Block.Paragraph(listOf(Span("Some text"))), Block.Heading(3, "Second")),
            blocks(heading(2, "First"), paragraph("Some text"), heading(3, "Second")),
        )
    }

    @Test
    fun `the title is not repeated`() {
        assertEquals(emptyList<Block>(), article(heading(1, "News today"), title = "News today - Example").blocks.dropLast(1))
    }

    @Test
    fun `what is around the text is left out`() {
        val surroundings = listOf(
            "navigation", "banner", "contentinfo", "complementary", "search", "form", "button", "menu", "dialog", "tablist",
            "textbox", "combobox", "iframe",
        )
        for (role in surroundings) assertEquals(role, emptyList<Block>(), blocks(block(role, paragraph("Something else"))))
    }

    @Test
    fun `links keep where they go`() {
        val spans = (blocks(block("paragraph", text("See "), link("this", "https://a.example/"), text(" page"))).single() as Block.Paragraph).spans
        assertEquals(listOf(Span("See "), Span("this", "https://a.example/"), Span(" page")), spans)
    }

    @Test
    fun `links that run a program are only text`() {
        val spans = (blocks(block("paragraph", link("Click", "javascript:alert(1)"))).single() as Block.Paragraph).spans
        assertEquals(listOf(Span("Click")), spans)
    }

    @Test
    fun `white space is made one space`() {
        assertEquals(listOf(Block.Paragraph(listOf(Span("one two three")))), blocks(paragraph("  one\n   two \t three ")))
    }

    @Test
    fun `lists keep their numbers and their depth`() {
        fun item(marker: String, vararg children: Element) =
            Element("listitem", display = "list-item", children = listOf(Element("listmarker", marker)) + children)
        val list = block(
            "list",
            item("1.", text("One"), block("list", item("•", text("Inside")))),
            item("2.", text("Two")),
        )
        assertEquals(
            listOf(
                Block.ListItem(listOf(Span("One")), 0, 1),
                Block.ListItem(listOf(Span("Inside")), 1, null),
                Block.ListItem(listOf(Span("Two")), 0, 2),
            ),
            blocks(list),
        )
    }

    @Test
    fun `pictures are described if the page describes them`() {
        assertEquals(listOf(Block.Picture("A cat on a roof")), blocks(Element("image", "A cat on a roof")))
        assertEquals(emptyList<Block>(), blocks(Element("image", "")))
    }

    @Test
    fun `quotes are kept apart`() {
        assertEquals(listOf(Block.Quote(listOf(Span("To be")))), blocks(block("blockquote", paragraph("To be"))))
    }

    @Test
    fun `the only article of a page is its text`() {
        val page = block(
            "document",
            paragraph("Before the article"),
            block("article", heading(1, "Story"), paragraph(longText)),
            paragraph("After the article"),
        )
        val article = ReaderArticle.from(flatten(page), "")!!
        assertEquals("Story", article.title)
        assertTrue(article.blocks.none { it is Block.Paragraph && it.spans.any { span -> "article" in span.text } })
    }

    @Test
    fun `the time to read is at least a minute`() {
        assertEquals(1, article().minutesToRead)
        assertEquals(5, ReaderArticle("", null, List(10) { Block.Paragraph(listOf(Span(longText))) }).minutesToRead)
    }

    @Test
    fun `a page that is made to be deep does no harm`() {
        val deep = (1..5_000).fold(paragraph("The bottom")) { child, _ -> block("generic", child) }
        // NB: flatten() goes as deep as the page itself, which needs a larger stack than the code under test has to do with.
        var nodes = emptyList<PageNode>()
        Thread(null, { nodes = flatten(block("document", deep, paragraph(longText))) }, "deep", 1L shl 28).apply { start() }.join()
        assertNotNull(ReaderArticle.from(nodes, "Title"))
    }

    @Test(timeout = 20_000)
    fun `nodes that hold each other many times over do no harm`() {
        val nodes = flatten(block("document", block("main", paragraph(longText)), block("generic", paragraph("More"))))
        val ids = nodes.map(PageNode::id)
        ReaderArticle.from(nodes.map { it.copy(children = ids + ids + ids) }, "Title")
        ReaderArticle.from(nodes.map { it.copy(parentId = 1, children = ids + ids) }, "Title")
        ReaderArticle.from(nodes.map { it.copy(parentId = it.id, children = listOf(it.id, it.id)) }, "Title")
    }
}
