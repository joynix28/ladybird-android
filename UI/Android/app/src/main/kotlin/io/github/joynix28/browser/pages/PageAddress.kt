package io.github.joynix28.browser.pages

import java.net.URI
import java.net.URISyntaxException

/** The address of a page, taken apart for what the browser shows of it. */
data class PageAddress(val url: String) {
    private val uri: URI? = try {
        URI(url)
    } catch (_: URISyntaxException) {
        null
    }

    val scheme: String = url.substringBefore(':', "").lowercase()

    /** The host as the engine writes it: in lowercase, and in ASCII, so that no letter passes for another. */
    val host: String? = uri?.host ?: authority(url)

    enum class Connection { Secure, Insecure, Local, Browser }

    val connection: Connection = when (scheme) {
        "https" -> Connection.Secure
        "http" -> if (host == "localhost" || host == "127.0.0.1" || host == "[::1]") Connection.Local else Connection.Insecure
        "file" -> Connection.Local
        else -> Connection.Browser
    }

    /** What the address bar shows while nobody types into it: the site alone, which is what matters for trust. */
    val site: String = when {
        scheme == "http" || scheme == "https" -> host?.removePrefix("www.") ?: url
        scheme == "data" -> "data:"
        else -> url
    }

    val isNewTab: Boolean = url.isEmpty() || url == "about:blank" || url == "about:newtab"

    private companion object {
        /** The host of an address that [URI] does not take, such as one with an underscore in its host. */
        fun authority(url: String): String? {
            val rest = url.substringAfter("://", "").takeIf(String::isNotEmpty) ?: return null
            val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')
            val host = if (authority.startsWith("[")) authority.substringBefore(']') + "]" else authority.substringBefore(':')
            return host.lowercase().takeIf(String::isNotEmpty)
        }
    }
}
