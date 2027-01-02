// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchAddressTest {
    @Test
    fun `a query cannot add anything to the address`() {
        val url = checkNotNull(SearchEngine.DuckDuckGo.searchUrl("a&b=c#d é"))
        assertEquals("https://duckduckgo.com/?q=a%26b%3Dc%23d+%C3%A9", url)
    }

    @Test
    fun `an address of one's own needs a place for the query`() {
        assertTrue(SearchEngine.isSearchUrl("https://example.com/search?q=%s"))
        for (url in listOf("https://example.com/", "http://example.com/?q=%s", "%s", "javascript:alert(%s)", "https:///?q=%s", "https://exa mple/%s")) {
            assertFalse(url, SearchEngine.isSearchUrl(url))
        }
    }

    @Test
    fun `an address that cannot be searched with is not used`() {
        val settings = BrowserSettings(searchEngine = SearchEngine.Own, ownSearchUrl = "https://example.com/?find=%s")
        assertEquals("https://example.com/?find=a+b", settings.searchUrl("a b"))
        assertEquals(SearchEngine.DuckDuckGo.searchUrl("a"), settings.copy(ownSearchUrl = "nothing").searchUrl("a"))
    }

    @Test
    fun `suggestions come from search engines that the engine knows`() {
        assertTrue(SearchEngine.entries.filter(SearchEngine::hasSuggestions).all(SearchEngine::isKnownToEngine))
    }
}
