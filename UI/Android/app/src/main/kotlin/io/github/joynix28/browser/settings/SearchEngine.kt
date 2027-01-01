package io.github.joynix28.browser.settings

import java.net.URLEncoder

/**
 * A site to search the web with. The engine knows the same ones by their names, and fetches their suggestions, in
 * `Libraries/LibWebView/Rust/src/settings/mod.rs`.
 */
enum class SearchEngine(val title: String, private val queryUrl: String, val hasSuggestions: Boolean = true) {
    DuckDuckGo("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    Qwant("Qwant", "https://www.qwant.com/?q=%s&t=web"),
    Ecosia("Ecosia", "https://ecosia.org/search?q=%s"),
    Startpage("Startpage", "https://startpage.com/search?q=%s"),
    Brave("Brave", "https://search.brave.com/search?q=%s"),
    Google("Google", "https://www.google.com/search?q=%s"),
    Bing("Bing", "https://www.bing.com/search?q=%s"),
    Mojeek("Mojeek", "https://www.mojeek.com/search?q=%s", hasSuggestions = false),
    ;

    fun searchUrl(query: String): String = queryUrl.replace("%s", URLEncoder.encode(query.trim(), "UTF-8"))
}
