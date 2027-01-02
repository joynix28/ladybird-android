// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import io.github.joynix28.browser.data.Bookmark
import io.github.joynix28.browser.data.BookmarkDao
import io.github.joynix28.browser.data.HistoryDao
import io.github.joynix28.browser.data.HistoryEntry
import io.github.joynix28.browser.data.escapeForLike
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.settings.SearchEngine
import io.github.joynix28.browser.tabs.Tab
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** What the address bar offers for what the user has typed so far. */
sealed interface Suggestion {
    data class GoTo(val address: AddressInput.Address, val text: String) : Suggestion

    data class SearchFor(val query: String, val isTyped: Boolean) : Suggestion

    data class OpenTab(val tab: Tab) : Suggestion

    data class Page(val url: String, val title: String, val isBookmark: Boolean) : Suggestion
}

class Suggestions(
    private val history: HistoryDao,
    private val bookmarks: BookmarkDao,
    private val commands: EngineCommands,
    private val events: SharedFlow<EngineEvent>,
) {
    private var nextRequest = 1L

    /** What the browser knows itself. */
    suspend fun local(text: String, tabs: List<Tab>, isPrivate: Boolean): List<Suggestion> {
        val query = text.trim()
        if (query.isEmpty()) return emptyList()
        val pattern = escapeForLike(query)
        return combine(
            query = query,
            tabs = tabs.filter { it.isPrivate == isPrivate },
            bookmarks = bookmarks.search(pattern, MAXIMUM_BOOKMARKS),
            history = history.search(pattern, MAXIMUM_HISTORY),
        )
    }

    /**
     * What others search for, from the search engine.
     *
     * NB: This sends what the user types to the search engine before it is sent off, so the user has to turn it on, and
     *     it stays off for private tabs and for what looks like an address.
     */
    suspend fun fromSearchEngine(text: String, engine: SearchEngine): List<Suggestion.SearchFor> {
        val query = text.trim()
        if (query.length < 2 || !engine.hasSuggestions || AddressInput.parse(query) !is AddressInput.Search) return emptyList()
        val request = nextRequest++
        val reply = withTimeoutOrNull(TIMEOUT_IN_MILLISECONDS) {
            events
                .onSubscription { commands.fetchSearchSuggestions(request, engine.title, query, isPrivate = false) }
                .filterIsInstance<EngineEvent.SearchSuggestions>()
                .first { it.request == request }
        }
        return parseReply(reply?.body.orEmpty())
            .filterNot { it.equals(query, ignoreCase = true) }
            .take(MAXIMUM_SEARCHES)
            .map { Suggestion.SearchFor(it, isTyped = false) }
    }

    companion object {
        private const val MAXIMUM_BOOKMARKS = 4
        private const val MAXIMUM_HISTORY = 8
        private const val MAXIMUM_TABS = 2
        private const val MAXIMUM_PAGES = 6
        private const val MAXIMUM_SEARCHES = 5
        private const val TIMEOUT_IN_MILLISECONDS = 3_000L

        internal fun combine(
            query: String,
            tabs: List<Tab>,
            bookmarks: List<Bookmark>,
            history: List<HistoryEntry>,
        ): List<Suggestion> = buildList {
            when (val input = AddressInput.parse(query)) {
                is AddressInput.Address -> {
                    add(Suggestion.GoTo(input, query))
                    add(Suggestion.SearchFor(query, isTyped = true))
                }
                is AddressInput.Search -> add(Suggestion.SearchFor(input.query, isTyped = true))
                AddressInput.Nothing -> return@buildList
            }
            val matchingTabs = tabs.filter { !it.isNewTab && it.matches(query) }.take(MAXIMUM_TABS)
            matchingTabs.forEach { add(Suggestion.OpenTab(it)) }
            val shownUrls = matchingTabs.map(Tab::url).toMutableSet()
            val pages = bookmarks.map { Suggestion.Page(it.url, it.title, isBookmark = true) } +
                history.map { Suggestion.Page(it.url, it.title, isBookmark = false) }
            addAll(pages.filter { shownUrls.add(it.url) }.take(MAXIMUM_PAGES))
        }

        private fun Tab.matches(query: String) =
            title.contains(query, ignoreCase = true) || url.contains(query, ignoreCase = true)

        /** The reply is `["what was typed", ["suggestion", …], …]`, or a list of objects with a `phrase`. */
        internal fun parseReply(body: String): List<String> = try {
            val reply = Json.parseToJsonElement(body) as? JsonArray
            (reply?.getOrNull(1) as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content }
        } catch (_: SerializationException) {
            emptyList()
        }
    }
}
