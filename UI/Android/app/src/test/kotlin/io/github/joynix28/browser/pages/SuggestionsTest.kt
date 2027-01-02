// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import io.github.joynix28.browser.data.Bookmark
import io.github.joynix28.browser.data.HistoryEntry
import io.github.joynix28.browser.engine.PageState
import io.github.joynix28.browser.tabs.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionsTest {
    private fun tab(id: Long, url: String, title: String) =
        Tab(id, isPrivate = false, page = PageState(url = url, displayedUrl = url, title = title))

    private fun bookmark(url: String, title: String = "") = Bookmark(url = url, title = title, createdAt = 0)

    private fun visit(url: String, title: String = "") = HistoryEntry(url, title, visitCount = 1, lastVisit = 0)

    private fun suggest(
        query: String,
        tabs: List<Tab> = emptyList(),
        bookmarks: List<Bookmark> = emptyList(),
        history: List<HistoryEntry> = emptyList(),
    ) = Suggestions.combine(query, tabs, bookmarks, history)

    @Test
    fun `words are searched for first`() {
        assertEquals(Suggestion.SearchFor("two words", isTyped = true), suggest("two words").single())
    }

    @Test
    fun `an address is opened first, and can be searched for too`() {
        val suggestions = suggest("example.com")
        assertEquals("https://example.com", (suggestions[0] as Suggestion.GoTo).address.url)
        assertEquals(Suggestion.SearchFor("example.com", isTyped = true), suggestions[1])
        assertEquals(2, suggestions.size)
    }

    @Test
    fun `nothing is suggested for nothing`() = assertTrue(suggest("").isEmpty())

    @Test
    fun `an open tab is found by its title and by its address`() {
        val tabs = listOf(tab(1, "https://news.example/", "Headlines"), tab(2, "https://other.example/", "Other"))
        assertEquals(listOf(1L), suggest("headl", tabs).filterIsInstance<Suggestion.OpenTab>().map { it.tab.id })
        assertEquals(listOf(1L), suggest("news", tabs).filterIsInstance<Suggestion.OpenTab>().map { it.tab.id })
        assertEquals(emptyList<Long>(), suggest("nothing", tabs).filterIsInstance<Suggestion.OpenTab>().map { it.tab.id })
    }

    @Test
    fun `a new tab is not suggested`() {
        val tabs = listOf(tab(1, "", "New tab"))
        assertFalse(suggest("new", tabs).any { it is Suggestion.OpenTab })
    }

    @Test
    fun `a page is suggested once`() {
        val url = "https://example.com/page"
        val suggestions = suggest("page", listOf(tab(1, url, "Page")), listOf(bookmark(url)), listOf(visit(url)))
        assertEquals(1, suggestions.count { it is Suggestion.OpenTab })
        assertEquals(0, suggestions.count { it is Suggestion.Page })
    }

    @Test
    fun `bookmarks come before the history`() {
        val pages = suggest(
            "example",
            bookmarks = listOf(bookmark("https://example.com/bookmark")),
            history = listOf(visit("https://example.com/visited")),
        ).filterIsInstance<Suggestion.Page>()
        assertEquals(listOf(true, false), pages.map(Suggestion.Page::isBookmark))
    }

    @Test
    fun `there are only so many pages`() {
        val history = List(20) { visit("https://example.com/$it") }
        assertEquals(6, suggest("example", history = history).count { it is Suggestion.Page })
    }

    @Test
    fun `the replies of search engines are read`() {
        assertEquals(listOf("one", "two"), Suggestions.parseReply("""["o",["one","two"]]"""))
        assertEquals(listOf("one"), Suggestions.parseReply("""["o",["one"],["about one"],{"key":"value"}]"""))
        assertEquals(listOf("été à la mer"), Suggestions.parseReply("""["été",["été à la mer"]]"""))
    }

    @Test
    fun `replies that are not what they should be give no suggestions`() {
        val replies = listOf(
            "", " ", "null", "true", "1", "\"text\"", "{}", "[]", "[\"o\"]", "[\"o\",null]", "[\"o\",{}]", "[\"o\",\"one\"]",
            "[\"o\",[1,2]]", "[\"o\",[null]]", "[\"o\",[[\"one\"]]]", "<html></html>", "[\"o\",[\"one\"", "{\"a\":",
        )
        assertEquals(List(replies.size) { emptyList<String>() }, replies.map(Suggestions::parseReply))
    }
}
