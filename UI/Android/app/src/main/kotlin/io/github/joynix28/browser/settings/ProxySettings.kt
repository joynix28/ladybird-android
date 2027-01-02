// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.settings

import kotlinx.serialization.Serializable
import java.net.URI
import java.net.URISyntaxException

enum class ProxyMode {
    /** What the network asks for, such as at work. */
    Phone,

    /** None, whatever the network asks for. */
    None,

    /** [ProxySettings.address] */
    Own,

    /** A script that says which one it is for each site, at [ProxySettings.scriptUrl]. */
    Script,
}

/** The server that the connections of the browser go through, if any. */
@Serializable
data class ProxySettings(
    val mode: ProxyMode = ProxyMode.Phone,
    val address: String = "",
    val scriptUrl: String = "",
    /** The hosts that the browser connects to directly, with a comma in between. */
    val exceptions: String = "",
) {
    companion object {
        private val SCHEMES = setOf("http", "https", "socks4", "socks4a", "socks5", "socks5h")

        /** The address as the engine takes it, or null if it is not one. One without a scheme is that of an HTTP proxy. */
        fun parse(text: String): String? {
            val address = text.trim().ifEmpty { return null }.let { if ("://" in it) it else "http://$it" }
            return try {
                val uri = URI(address)
                val isComplete = uri.scheme?.lowercase() in SCHEMES && !uri.host.isNullOrEmpty() && uri.port in 1..65535
                address.trimEnd('/').takeIf { isComplete && uri.path.orEmpty() in setOf("", "/") && uri.query == null }
            } catch (_: URISyntaxException) {
                null
            }
        }

        fun isScript(text: String): Boolean = try {
            val uri = URI(text.trim())
            uri.scheme in setOf("http", "https") && !uri.host.isNullOrEmpty()
        } catch (_: URISyntaxException) {
            false
        }
    }
}
