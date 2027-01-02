// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.reader

import io.github.joynix28.browser.engine.PageNode

/** The text of a page without what is around it, for reading. */
data class ReaderArticle(val title: String, val language: String?, val blocks: List<Block>) {
    sealed interface Block {
        data class Heading(val level: Int, val text: String) : Block

        data class Paragraph(val spans: List<Span>) : Block

        data class ListItem(val spans: List<Span>, val depth: Int, val number: Int?) : Block

        data class Quote(val spans: List<Span>) : Block

        data class Code(val text: String) : Block

        /** What the page says about a picture, as the picture itself stays in the page. */
        data class Picture(val description: String) : Block
    }

    data class Span(val text: String, val link: String? = null)

    val wordCount: Int
        get() = blocks.sumOf { block ->
            when (block) {
                is Block.Heading -> countWords(block.text)
                is Block.Paragraph -> block.spans.sumOf { countWords(it.text) }
                is Block.ListItem -> block.spans.sumOf { countWords(it.text) }
                is Block.Quote -> block.spans.sumOf { countWords(it.text) }
                is Block.Code -> countWords(block.text)
                is Block.Picture -> 0
            }
        }

    val minutesToRead: Int
        get() = ((wordCount + WORDS_PER_MINUTE - 1) / WORDS_PER_MINUTE).coerceAtLeast(1)

    companion object {
        private const val WORDS_PER_MINUTE = 220

        /** Fewer words than this are a page with little to read, such as a list of links. */
        private const val MINIMUM_WORDS = 80

        private val spaces = Regex("""\s+""")

        internal fun countWords(text: String): Int = text.trim().split(spaces).count(String::isNotEmpty)

        /** Parts of a page that are not the text of it. */
        private val ignoredRoles = setOf(
            "navigation", "banner", "contentinfo", "complementary", "search", "form", "button", "menu", "menubar",
            "toolbar", "dialog", "alertdialog", "tablist", "tab", "textbox", "searchbox", "combobox", "listbox",
            "checkbox", "radio", "slider", "switch", "progressbar", "tooltip", "advertisement", "video", "audio",
            "iframe",
        )
        private val blockRoles = setOf("paragraph", "p", "caption", "figcaption", "definition", "term", "note")
        private val quoteRoles = setOf("blockquote")
        private val codeRoles = setOf("code", "pre")
        private val textRoles = setOf("text", "statictext", "text leaf", "#text")

        /**
         * Makes an article of the nodes of a page, or returns null if the page has too little text for one.
         *
         * The nodes are those that screen readers get, so a page that works for them works here as well.
         */
        fun from(nodes: List<PageNode>, pageTitle: String): ReaderArticle? {
            if (nodes.isEmpty()) return null
            val tree = Tree(nodes)
            val root = tree.contentRoot() ?: return null
            val blocks = BlockBuilder(tree).build(root)
            val article = ReaderArticle(
                title = pageTitle.ifBlank { (blocks.firstOrNull { it is Block.Heading } as? Block.Heading)?.text.orEmpty() },
                language = nodes.firstOrNull { it.language.isNotEmpty() }?.language,
                // The title is above the text already.
                blocks = blocks.dropWhile { it is Block.Heading && pageTitle.startsWith(it.text, ignoreCase = true) },
            )
            return article.takeIf { it.wordCount >= MINIMUM_WORDS }
        }
    }

    private class Tree(nodes: List<PageNode>) {
        private val byId = nodes.associateBy(PageNode::id)
        private val root = nodes.first()

        // NB: A page that took over its process could send nodes that hold each other many times over, which would take
        //     forever to go through. Every node has one parent, so none is reached twice this way.
        fun childrenOf(node: PageNode): List<PageNode> =
            node.children.distinct().mapNotNull(byId::get).filter { it.parentId == node.id }

        /** The node with the text of the page: what the page calls so, or else the one that holds the most paragraphs. */
        fun contentRoot(): PageNode? {
            val nodes = depthFirst(root).toList()
            val articles = nodes.filter { it.role == "article" }
            // A page that lists several articles is no article itself.
            articles.singleOrNull()?.let { return it }
            val main = nodes.firstOrNull { it.role == "main" }
            return main ?: articles.maxByOrNull(::textLength) ?: root
        }

        private fun depthFirst(node: PageNode, depth: Int = 0): Sequence<PageNode> = sequence {
            if (depth > MAXIMUM_DEPTH) return@sequence
            yield(node)
            for (child in childrenOf(node)) yieldAll(depthFirst(child, depth + 1))
        }

        private fun textLength(node: PageNode): Int =
            depthFirst(node).filter { it.role.lowercase() in textRoles }.sumOf { it.name.length }
    }

    private class BlockBuilder(private val tree: Tree) {
        private val blocks = mutableListOf<Block>()
        private val spans = mutableListOf<Span>()

        fun build(root: PageNode): List<Block> {
            visit(root, depth = 0)
            finishParagraph()
            return blocks
        }

        private fun visit(node: PageNode, depth: Int) {
            if (depth > MAXIMUM_DEPTH) return
            val role = node.role.lowercase()
            when {
                role in ignoredRoles -> {}
                role == "heading" -> {
                    finishParagraph()
                    val text = textOf(node)
                    if (text.isNotEmpty()) blocks += Block.Heading(node.headingLevel.coerceIn(1, 6), text)
                }
                role == "image" || role == "img" -> {
                    if (node.name.isNotBlank() && countWords(node.name) >= 2) {
                        finishParagraph()
                        blocks += Block.Picture(clean(node.name))
                    }
                }
                role == "list" -> visitList(node, depth)
                role in quoteRoles -> {
                    finishParagraph()
                    val quoted = spansOf(node)
                    if (quoted.isNotEmpty()) blocks += Block.Quote(quoted)
                }
                role in codeRoles && node.display in blockDisplays -> {
                    finishParagraph()
                    val text = rawTextOf(node)
                    if (text.isNotBlank()) blocks += Block.Code(text.trimEnd())
                }
                role in textRoles -> append(node.name, link = null)
                role == "link" -> append(textOf(node), node.url.takeIf(::isWebAddress))
                role in blockRoles -> {
                    finishParagraph()
                    tree.childrenOf(node).forEach { visit(it, depth + 1) }
                    finishParagraph()
                }
                else -> {
                    val isBlock = node.display in blockDisplays
                    if (isBlock) finishParagraph()
                    tree.childrenOf(node).forEach { visit(it, depth + 1) }
                    if (isBlock) finishParagraph()
                }
            }
        }

        private fun visitList(list: PageNode, depth: Int, listDepth: Int = 0) {
            if (depth > MAXIMUM_DEPTH) return
            finishParagraph()
            tree.childrenOf(list).filter { it.role.lowercase() == "listitem" }.forEachIndexed { index, item ->
                val children = tree.childrenOf(item)
                val marker = children.firstOrNull()?.takeIf { it.role.lowercase() in setOf("listmarker", "marker") }
                val isNumbered = marker?.name?.any(Char::isDigit) ?: false
                val nested = children.filter { it.role.lowercase() == "list" }
                val itemSpans = children.filter { it != marker && it !in nested }.flatMap(::spansOf)
                if (itemSpans.isNotEmpty()) {
                    blocks += Block.ListItem(merge(itemSpans), listDepth, if (isNumbered) index + 1 else null)
                }
                nested.forEach { visitList(it, depth + 1, listDepth + 1) }
            }
        }

        private fun append(text: String, link: String?) {
            if (text.isNotEmpty()) spans += Span(text.replace(spaces, " "), link)
        }

        private fun finishParagraph() {
            val merged = merge(spans)
            spans.clear()
            if (merged.isNotEmpty()) blocks += Block.Paragraph(merged)
        }

        private fun spansOf(node: PageNode): List<Span> {
            val result = mutableListOf<Span>()
            fun collect(node: PageNode, link: String?, depth: Int) {
                if (depth > MAXIMUM_DEPTH) return
                val role = node.role.lowercase()
                if (role in ignoredRoles) return
                if (role in textRoles) {
                    if (node.name.isNotEmpty()) result += Span(node.name.replace(spaces, " "), link)
                    return
                }
                val target = if (role == "link") node.url.takeIf(::isWebAddress) else link
                tree.childrenOf(node).forEach { collect(it, target, depth + 1) }
            }
            collect(node, null, 0)
            return merge(result)
        }

        private fun textOf(node: PageNode): String =
            clean(spansOf(node).joinToString("") { it.text }.ifBlank { node.name })

        private fun rawTextOf(node: PageNode, depth: Int = 0): String {
            if (depth > MAXIMUM_DEPTH) return ""
            if (node.role.lowercase() in textRoles) return node.name
            return tree.childrenOf(node).joinToString("") { rawTextOf(it, depth + 1) }
        }

        /** Joins the spans next to each other that go to the same place, without white space at either end. */
        private fun merge(spans: List<Span>): List<Span> {
            val merged = mutableListOf<Span>()
            for (span in spans) {
                val last = merged.lastOrNull()
                var text = span.text
                if (last == null || last.text.endsWith(' ')) text = text.trimStart()
                if (text.isEmpty()) continue
                if (last != null && last.link == span.link) {
                    merged[merged.lastIndex] = last.copy(text = last.text + text)
                } else {
                    merged += span.copy(text = text)
                }
            }
            merged.lastOrNull()?.let { last ->
                val text = last.text.trimEnd()
                if (text.isEmpty()) merged.removeAt(merged.lastIndex) else merged[merged.lastIndex] = last.copy(text = text)
            }
            return merged
        }
    }
}

/** Nodes this far down are only reached on pages that are made to be deep. */
private const val MAXIMUM_DEPTH = 200

private val blockDisplays = setOf("block", "flex", "grid", "table", "list-item", "flow-root")

private val whiteSpace = Regex("""\s+""")

private fun clean(text: String): String = text.replace(whiteSpace, " ").trim()

private fun isWebAddress(url: String): Boolean = url.startsWith("https://") || url.startsWith("http://")
