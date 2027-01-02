// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.settings

import java.net.URI
import java.net.URISyntaxException
import java.net.URLEncoder

/** What makes a search engine different from the others. */
enum class SearchTrait { OwnIndex, NoProfile, GoodCause, Family, Answers, Paid, Free }

/**
 * A site to search the web with.
 *
 * The engine knows some of them by their names, and fetches their suggestions, in
 * `Libraries/LibWebView/Rust/src/settings/mod.rs`. It is told of the others.
 *
 * @param country where the company is, by its code.
 * @param suggestionsUrl where the engine asks for suggestions, unless it knows that by itself.
 */
enum class SearchEngine(
    val title: String,
    private val queryUrl: String?,
    val country: String? = null,
    val traits: Set<SearchTrait> = emptySet(),
    val isKnownToEngine: Boolean = false,
    val hasSuggestions: Boolean = isKnownToEngine,
) {
    DuckDuckGo("DuckDuckGo", "https://duckduckgo.com/?q=%s", "US", setOf(SearchTrait.NoProfile), isKnownToEngine = true),
    Google("Google", "https://www.google.com/search?q=%s", "US", setOf(SearchTrait.OwnIndex), isKnownToEngine = true),
    Bing("Bing", "https://www.bing.com/search?q=%s", "US", setOf(SearchTrait.OwnIndex), isKnownToEngine = true),
    Qwant("Qwant", "https://www.qwant.com/?q=%s&t=web", "FR", setOf(SearchTrait.NoProfile), isKnownToEngine = true),
    Startpage("Startpage", "https://startpage.com/search?q=%s", "NL", setOf(SearchTrait.NoProfile), isKnownToEngine = true),
    Ecosia("Ecosia", "https://ecosia.org/search?q=%s", "DE", setOf(SearchTrait.GoodCause), isKnownToEngine = true),
    Brave(
        "Brave",
        "https://search.brave.com/search?q=%s",
        "US",
        setOf(SearchTrait.NoProfile, SearchTrait.OwnIndex),
        isKnownToEngine = true,
    ),
    Lilo("Lilo", "https://search.lilo.org/?q=%s", "FR", setOf(SearchTrait.GoodCause)),
    Mojeek(
        "Mojeek",
        "https://www.mojeek.com/search?q=%s",
        "GB",
        setOf(SearchTrait.NoProfile, SearchTrait.OwnIndex),
        isKnownToEngine = true,
        hasSuggestions = false,
    ),
    Swisscows("Swisscows", "https://swisscows.com/web?query=%s", "CH", setOf(SearchTrait.NoProfile, SearchTrait.Family)),
    Yahoo("Yahoo", "https://search.yahoo.com/search?p=%s", "US", isKnownToEngine = true),
    Kagi("Kagi", "https://kagi.com/search?q=%s", "US", setOf(SearchTrait.NoProfile, SearchTrait.Paid), isKnownToEngine = true),
    Marginalia(
        "Marginalia",
        "https://marginalia-search.com/search?query=%s",
        "SE",
        setOf(SearchTrait.NoProfile, SearchTrait.OwnIndex),
    ),
    Etools("eTools.ch", "https://www.etools.ch/searchSubmit.do?query=%s", "CH", setOf(SearchTrait.NoProfile)),
    Presearch("Presearch", "https://presearch.com/search?q=%s", null, setOf(SearchTrait.NoProfile)),
    Wikipedia("Wikipedia", "https://www.wikipedia.org/search-redirect.php?family=wikipedia&search=%s", null, setOf(SearchTrait.Free)),
    WolframAlpha("Wolfram Alpha", "https://www.wolframalpha.com/input?i=%s", "US", setOf(SearchTrait.Answers)),
    Perplexity("Perplexity", "https://www.perplexity.ai/search?q=%s", "US", setOf(SearchTrait.Answers)),
    Seznam("Seznam", "https://search.seznam.cz/?q=%s", "CZ", setOf(SearchTrait.OwnIndex)),
    Naver("Naver", "https://search.naver.com/search.naver?query=%s", "KR", setOf(SearchTrait.OwnIndex)),
    Daum("Daum", "https://search.daum.net/search?q=%s", "KR"),
    YahooJapan("Yahoo! Japan", "https://search.yahoo.co.jp/search?p=%s", "JP"),
    Baidu("Baidu", "https://www.baidu.com/s?wd=%s", "CN", setOf(SearchTrait.OwnIndex)),
    Sogou("Sogou", "https://www.sogou.com/web?query=%s", "CN", setOf(SearchTrait.OwnIndex)),
    CocCoc("Cốc Cốc", "https://coccoc.com/search?query=%s", "VN", setOf(SearchTrait.OwnIndex)),
    Yandex("Yandex", "https://yandex.com/search/?text=%s", "RU", setOf(SearchTrait.OwnIndex), isKnownToEngine = true),

    /** The one whose address the user gave, [BrowserSettings.ownSearchUrl]. */
    Own("", null),
    ;

    /** The address of the results, or null for a search engine of the user's own, whose address the settings have. */
    fun searchUrl(query: String): String? = queryUrl?.let { fill(it, query) }

    /** The host that the search engine is at, and has its icon on. */
    val host: String? = queryUrl?.let { URI(it.replace("%s", "")).host }

    companion object {
        /** An address with the query where it has `%s`. */
        fun fill(url: String, query: String): String = url.replace("%s", URLEncoder.encode(query.trim(), "UTF-8"))

        /** Whether an address that the user gave can be searched with. */
        fun isSearchUrl(url: String): Boolean = url.contains("%s") && try {
            val uri = URI(url.trim().replace("%s", "query"))
            uri.scheme == "https" && !uri.host.isNullOrEmpty()
        } catch (_: URISyntaxException) {
            false
        }
    }
}
