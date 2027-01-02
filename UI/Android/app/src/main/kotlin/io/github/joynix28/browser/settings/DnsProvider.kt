// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.settings

import java.net.URI
import java.net.URISyntaxException

/** A server that looks up the addresses of sites over HTTPS. */
data class DnsServer(val host: String, val path: String = "/dns-query", val port: Int = 443) {
    val url: String get() = if (port == 443) "https://$host$path" else "https://$host:$port$path"

    companion object {
        /** Reads the address of a server that the user gave, such as "dns.example.org" or "https://dns.example.org/query". */
        fun parse(text: String): DnsServer? {
            val address = text.trim().ifEmpty { return null }
            return try {
                val uri = URI(if ("://" in address) address else "https://$address")
                val host = uri.host?.takeIf { '.' in it || ':' in it } ?: return null
                if (uri.scheme != "https" || uri.userInfo != null || uri.query != null) return null
                DnsServer(host, uri.rawPath.orEmpty().trimEnd('/').ifEmpty { "/dns-query" }, uri.port.takeIf { it > 0 } ?: 443)
            } catch (_: URISyntaxException) {
                null
            }
        }
    }
}

/** What a server keeps the user from, besides telling the addresses. */
enum class DnsFilter { None, Malware, Ads, Family }

/** Who looks up the addresses of sites. */
enum class DnsProvider(val title: String?, val server: DnsServer?, val filter: DnsFilter = DnsFilter.None, val country: String? = null) {
    /** The server of the network that the device is in. */
    System(null, null),
    Quad9("Quad9", DnsServer("dns.quad9.net"), DnsFilter.Malware, "CH"),
    Quad9Open("Quad9", DnsServer("dns10.quad9.net"), DnsFilter.None, "CH"),
    Dns4Eu("DNS4EU", DnsServer("protective.joindns4.eu"), DnsFilter.Malware, "CZ"),
    Dns4EuAds("DNS4EU", DnsServer("noads.joindns4.eu"), DnsFilter.Ads, "CZ"),
    Dns4EuFamily("DNS4EU", DnsServer("child.joindns4.eu"), DnsFilter.Family, "CZ"),
    Fdn("FDN", DnsServer("ns0.fdn.fr"), DnsFilter.None, "FR"),
    Mullvad("Mullvad", DnsServer("dns.mullvad.net"), DnsFilter.None, "SE"),
    MullvadAds("Mullvad", DnsServer("adblock.dns.mullvad.net"), DnsFilter.Ads, "SE"),
    AdGuard("AdGuard", DnsServer("dns.adguard-dns.com"), DnsFilter.Ads, "CY"),
    AdGuardFamily("AdGuard", DnsServer("family.adguard-dns.com"), DnsFilter.Family, "CY"),
    Cloudflare("Cloudflare", DnsServer("cloudflare-dns.com"), DnsFilter.None, "US"),
    CloudflareSecurity("Cloudflare", DnsServer("security.cloudflare-dns.com"), DnsFilter.Malware, "US"),
    CloudflareFamily("Cloudflare", DnsServer("family.cloudflare-dns.com"), DnsFilter.Family, "US"),
    Google("Google", DnsServer("dns.google"), DnsFilter.None, "US"),
    OpenDns("OpenDNS", DnsServer("doh.opendns.com"), DnsFilter.Malware, "US"),
    ControlD("Control D", DnsServer("freedns.controld.com", "/p2"), DnsFilter.Ads, "CA"),
    CleanBrowsing("CleanBrowsing", DnsServer("doh.cleanbrowsing.org", "/doh/security-filter/"), DnsFilter.Malware, "US"),

    /** The one whose address the user gave, [BrowserSettings.ownDnsUrl]. */
    Own(null, null),
}
