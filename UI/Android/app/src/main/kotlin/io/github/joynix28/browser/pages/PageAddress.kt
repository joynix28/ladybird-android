// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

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

    /** Whether this is a page that a site has, rather than one of the device or of the browser. */
    val isOfWeb: Boolean get() = scheme == "https" || scheme == "http"

    /** The host as the engine writes it: in lowercase, and in ASCII, so that no letter passes for another. */
    val host: String? = uri?.host ?: authority(url)

    /** The port that the address names, or else the one that its scheme goes by. */
    val port: Int = uri?.port?.takeIf { it > 0 } ?: if (scheme == "http") HTTP_PORT else HTTPS_PORT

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
        scheme == "file" -> uri?.path?.substringAfterLast('/')?.takeIf(String::isNotEmpty) ?: url
        else -> url
    }

    /** Whether the site is a device in the same network, such as a router, a printer or a NAS. */
    val isOnLocalNetwork: Boolean = (scheme == "http" || scheme == "https") && host != null && isLocalNetworkHost(host)

    val isIpAddress: Boolean get() = host != null && (ipv4Pattern.matches(host) || host.startsWith("["))

    val isNewTab: Boolean = url.isEmpty() || url == "about:blank" || url == NEW_TAB

    companion object {
        const val NEW_TAB = "about:newtab"
        private const val HTTP_PORT = 80
        private const val HTTPS_PORT = 443

        private val ipv4Pattern = Regex("""^(\d{1,3})\.(\d{1,3})\.\d{1,3}\.\d{1,3}$""")

        /** IPv6 addresses that are only used within a network: fc00::/7 and fe80::/10. */
        private val localIpv6Pattern = Regex("""^\[(f[cd]|fe[89ab])[0-9a-f]{0,2}:.*]$""")

        private fun isLocalNetworkHost(host: String): Boolean {
            ipv4Pattern.matchEntire(host)?.let { match ->
                val (first, second) = match.destructured.toList().map(String::toInt)
                return first == 10 || (first == 192 && second == 168) || (first == 172 && second in 16..31) ||
                    (first == 169 && second == 254)
            }
            if (host.startsWith("[")) return localIpv6Pattern.matches(host)
            return host != "localhost" && ('.' !in host || host.endsWith(".local") || host.endsWith(".home.arpa"))
        }

        /** The host of an address that [URI] does not take, such as one with an underscore in its host. */
        private fun authority(url: String): String? {
            val rest = url.substringAfter("://", "").takeIf(String::isNotEmpty) ?: return null
            val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')
            val host = if (authority.startsWith("[")) authority.substringBefore(']') + "]" else authority.substringBefore(':')
            return host.lowercase().takeIf(String::isNotEmpty)
        }
    }
}
