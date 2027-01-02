// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import java.net.IDN
import java.util.Locale

/** What the user typed into the address bar: the address of a page, or words to search for. */
sealed interface AddressInput {
    /** [canFallBackToHttp] holds for an address without a scheme, whose site may not have HTTPS. */
    data class Address(val url: String, val canFallBackToHttp: Boolean = false) : AddressInput

    data class Search(val query: String) : AddressInput

    data object Nothing : AddressInput

    companion object {
        /** The schemes that the browser opens. Others, such as `javascript:`, would let pasted text run as a program. */
        private val schemes = setOf("http", "https", "about", "data", "view-source")

        /** Schemes that go before the address of a person, which has the form of a name and a password before a host. */
        private val addressSchemes = setOf("acct", "mailto", "sip", "sips", "xmpp")
        private val schemePattern = Regex("""^([a-zA-Z][a-zA-Z0-9+.-]*):(.*)$""", RegexOption.DOT_MATCHES_ALL)
        private val portPattern = Regex("""^\d{1,5}([/?#].*)?$""", RegexOption.DOT_MATCHES_ALL)
        private val hostPattern = Regex(
            """^(?:[^\s/?#@:]+(?::[^\s/?#@]*)?@)?([^\s/?#@:]+|\[[0-9a-fA-F:.]+])(?::(\d{1,5}))?([/?#].*)?$""",
            RegexOption.DOT_MATCHES_ALL,
        )
        private val ipv4Pattern = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
        private val topLevelDomainPattern = Regex("""^(?:[a-z]{2,63}|xn--[a-z0-9-]{1,59})$""")

        fun parse(text: String): AddressInput {
            val input = text.trim()
            if (input.isEmpty()) return Nothing

            schemePattern.matchEntire(input)?.let { match ->
                val (writtenScheme, rest) = match.destructured
                val scheme = writtenScheme.lowercase(Locale.ROOT)
                if (scheme in schemes) return if (isComplete(scheme, rest)) Address(input) else Search(input)
                // "localhost:8080" and "name:password@example.com" have the form of a scheme and of what follows it.
                val isPassword = '@' in rest.substringBefore('/') && scheme !in addressSchemes
                if (!isPassword && !portPattern.matches(rest)) return Search(input)
            }

            if (input.any(Char::isWhitespace)) return Search(input)
            val match = hostPattern.matchEntire(input) ?: return Search(input)
            val (host, port, path) = match.destructured
            if (port.isNotEmpty() && port.toInt() !in 1..65535) return Search(input)
            // A single word is the name of a device on the network if it has a port, or if a slash ends it.
            if (!isHost(host, canBeSingleWord = port.isNotEmpty() || path == "/")) return Search(input)
            val isLocal = isLocalHost(host)
            return Address("${if (isLocal) "http" else "https"}://$input", canFallBackToHttp = !isLocal)
        }

        private fun isComplete(scheme: String, rest: String): Boolean {
            if (scheme != "http" && scheme != "https") return true
            return rest.startsWith("//") && rest.length > 2 && rest.none(Char::isWhitespace)
        }

        private fun isHost(host: String, canBeSingleWord: Boolean): Boolean {
            if (host.startsWith("[")) return true
            if (isLocalHost(host)) return true
            if (ipv4Pattern.matches(host)) return host.split('.').all { it.toInt() <= 255 }
            val labels = host.removeSuffix(".").split('.')
            if (labels.any(String::isEmpty)) return false
            if (labels.size == 1) {
                // A number alone is an address of four bytes to the engine, such as 10 for 0.0.0.10.
                return canBeSingleWord && host.all { it.isLetterOrDigit() || it == '-' } && host.any(Char::isLetter)
            }
            val asciiHost = toAscii(host) ?: return false
            return topLevelDomainPattern.matches(asciiHost.removeSuffix(".").substringAfterLast('.'))
        }

        private fun toAscii(host: String): String? = try {
            IDN.toASCII(host, IDN.ALLOW_UNASSIGNED).lowercase(Locale.ROOT)
        } catch (_: IllegalArgumentException) {
            null
        }

        private fun isLocalHost(host: String): Boolean {
            val name = host.lowercase(Locale.ROOT).removeSuffix(".")
            if (name == "localhost" || name.endsWith(".localhost") || name == "[::1]") return true
            if (!ipv4Pattern.matches(name)) return false
            val parts = name.split('.').map { it.toInt() }
            return when {
                parts.any { it > 255 } -> false
                parts[0] == 127 || parts[0] == 10 -> true
                parts[0] == 192 && parts[1] == 168 -> true
                parts[0] == 172 && parts[1] in 16..31 -> true
                else -> false
            }
        }
    }
}
