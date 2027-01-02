// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.data

/**
 * The file in which browsers hand over bookmarks to each other, as Netscape once wrote it: HTML with a list in a list for
 * each folder, and hardly any end tags.
 */
object BookmarkFile {
    sealed interface Entry

    /** @param addedAt in milliseconds since 1970. */
    data class Page(val url: String, val title: String, val addedAt: Long? = null) : Entry

    data class Folder(val name: String, val entries: List<Entry>) : Entry

    private const val MAXIMUM_DEPTH = 32
    private const val MAXIMUM_PAGES = 50_000

    private val tagPattern = Regex("""<(/?)(a|h3|dl)\b([^>]*)>""", RegexOption.IGNORE_CASE)
    private val attributePattern = Regex("""([a-z_-]+)\s*=\s*("([^"]*)"|'([^']*)'|[^\s>]+)""", RegexOption.IGNORE_CASE)
    private val markupPattern = Regex("<[^>]*>")
    private val entityPattern = Regex("""&(#x[0-9a-f]+|#\d+|amp|lt|gt|quot|apos|nbsp);""", RegexOption.IGNORE_CASE)

    private class OpenFolder(val name: String) {
        val entries = mutableListOf<Entry>()
    }

    /** Reads what it can. Only pages of the web count, as the others would do nothing here, or something that nobody expects. */
    fun parse(text: String): List<Entry> {
        val folders = ArrayDeque(listOf(OpenFolder("")))
        var nextName: String? = null
        var count = 0

        fun close() {
            val folder = folders.removeLast()
            if (folder.entries.isNotEmpty()) folders.last().entries += Folder(folder.name, folder.entries)
        }

        for (tag in tagPattern.findAll(text)) {
            val (slash, name, attributes) = tag.destructured
            val isEnd = slash.isNotEmpty()
            when (name.lowercase()) {
                "h3" -> if (!isEnd) nextName = textAfter(text, tag, "</h3")
                "dl" -> when {
                    isEnd -> if (folders.size > 1) close()
                    // The first list is the file itself, and has no name before it.
                    folders.size <= MAXIMUM_DEPTH -> {
                        folders += OpenFolder(nextName.orEmpty())
                        nextName = null
                    }
                }
                "a" -> if (!isEnd && count < MAXIMUM_PAGES) {
                    val values = attributePattern.findAll(attributes).associate { match ->
                        match.groupValues[1].lowercase() to match.groupValues.drop(3).firstOrNull(String::isNotEmpty).orEmpty()
                            .ifEmpty { match.groupValues[2].trim('"', '\'') }
                    }
                    val url = decode(values["href"].orEmpty()).trim()
                    if (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)) {
                        val title = textAfter(text, tag, "</a").ifBlank { url }
                        folders.last().entries += Page(url, title, values["add_date"]?.toLongOrNull()?.times(1000))
                        ++count
                    }
                }
            }
        }
        while (folders.size > 1) close()
        return folders.single().entries.flatMap { if (it is Folder && it.name.isEmpty()) it.entries else listOf(it) }
    }

    private fun textAfter(text: String, tag: MatchResult, end: String): String {
        val start = tag.range.last + 1
        val stop = text.indexOf(end, start, ignoreCase = true).takeIf { it >= 0 } ?: return ""
        return decode(text.substring(start, stop).replace(markupPattern, "")).trim()
    }

    private fun decode(text: String): String = entityPattern.replace(text) { match ->
        val name = match.groupValues[1].lowercase()
        when {
            name.startsWith("#x") -> characterOf(name.drop(2).toIntOrNull(16))
            name.startsWith("#") -> characterOf(name.drop(1).toIntOrNull())
            else -> when (name) {
                "amp" -> "&"
                "lt" -> "<"
                "gt" -> ">"
                "quot" -> "\""
                "apos" -> "'"
                else -> " "
            }
        }
    }

    private fun characterOf(code: Int?): String =
        if (code != null && code > 0 && Character.isValidCodePoint(code)) String(Character.toChars(code)) else ""

    private fun encode(text: String): String =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun write(title: String, entries: List<Entry>): String = buildString {
        appendLine("<!DOCTYPE NETSCAPE-Bookmark-file-1>")
        appendLine("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">")
        appendLine("<TITLE>${encode(title)}</TITLE>")
        appendLine("<H1>${encode(title)}</H1>")
        append(entries, depth = 0)
    }

    private fun StringBuilder.append(entries: List<Entry>, depth: Int) {
        val space = "    ".repeat(depth)
        appendLine("$space<DL><p>")
        for (entry in entries) {
            when (entry) {
                is Page -> {
                    val date = entry.addedAt?.let { " ADD_DATE=\"${it / 1000}\"" }.orEmpty()
                    appendLine("$space    <DT><A HREF=\"${encode(entry.url)}\"$date>${encode(entry.title)}</A>")
                }
                is Folder -> {
                    appendLine("$space    <DT><H3>${encode(entry.name)}</H3>")
                    append(entry.entries, depth + 1)
                }
            }
        }
        appendLine("$space</DL><p>")
    }

    /** What is in a folder, or in none, with everything below. */
    fun entriesOf(bookmarks: List<Bookmark>, folders: List<BookmarkFolder>, parent: Long? = null, depth: Int = 0): List<Entry> {
        if (depth > MAXIMUM_DEPTH) return emptyList()
        return folders.filter { it.parent == parent }.map { Folder(it.name, entriesOf(bookmarks, folders, it.id, depth + 1)) } +
            bookmarks.filter { it.folder == parent }.map { Page(it.url, it.title, it.createdAt) }
    }
}
