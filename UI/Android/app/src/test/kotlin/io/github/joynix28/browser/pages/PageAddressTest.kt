// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import io.github.joynix28.browser.pages.PageAddress.Connection
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.net.URI

/** What the address bar shows of an address, which is what the user goes by to trust a page. */
@RunWith(Parameterized::class)
class PageAddressTest(
    private val url: String,
    private val host: String?,
    private val site: String,
    private val connection: Connection,
) {
    @Test
    fun host() = assertEquals(host, PageAddress(url).host)

    @Test
    fun site() = assertEquals(site, PageAddress(url).site)

    @Test
    fun connection() = assertEquals(connection, PageAddress(url).connection)

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any?>> = listOf(
            arrayOf("https://example.com/", "example.com", "example.com", Connection.Secure),
            arrayOf("https://www.example.com/path?query#part", "www.example.com", "example.com", Connection.Secure),
            arrayOf("https://www.com/", "www.com", "com", Connection.Secure),
            arrayOf("https://example.com:8443/", "example.com", "example.com", Connection.Secure),
            arrayOf("HTTPS://example.com/", "example.com", "example.com", Connection.Secure),
            arrayOf("http://example.com/", "example.com", "example.com", Connection.Insecure),
            arrayOf("http://192.168.1.1/", "192.168.1.1", "192.168.1.1", Connection.Insecure),
            arrayOf("http://localhost:8000/", "localhost", "localhost", Connection.Local),
            arrayOf("http://127.0.0.1/", "127.0.0.1", "127.0.0.1", Connection.Local),
            arrayOf("http://[::1]:3000/", "[::1]", "[::1]", Connection.Local),
            arrayOf("https://[2001:db8::1]/", "[2001:db8::1]", "[2001:db8::1]", Connection.Secure),
            // Names that only look like the device itself
            arrayOf("http://localhost.example.com/", "localhost.example.com", "localhost.example.com", Connection.Insecure),
            // What is before the @ is not the site
            arrayOf("https://bank.example@evil.example/", "evil.example", "evil.example", Connection.Secure),
            arrayOf("https://bank.example:password@evil.example/", "evil.example", "evil.example", Connection.Secure),
            arrayOf("https://evil.example/https://bank.example/", "evil.example", "evil.example", Connection.Secure),
            arrayOf("https://evil.example?@bank.example/", "evil.example", "evil.example", Connection.Secure),
            arrayOf("https://evil.example#@bank.example/", "evil.example", "evil.example", Connection.Secure),
            // Hosts that URI does not take
            arrayOf("https://my_host.example.com/", "my_host.example.com", "my_host.example.com", Connection.Secure),
            arrayOf("https://example.com/a b", "example.com", "example.com", Connection.Secure),
            arrayOf("https://example.com/{id}", "example.com", "example.com", Connection.Secure),
            arrayOf("https://example.com/?a=|b", "example.com", "example.com", Connection.Secure),
            arrayOf("https://xn--bcher-kva.example/", "xn--bcher-kva.example", "xn--bcher-kva.example", Connection.Secure),
            // Files of the device
            arrayOf("file:///data/opened/1/My%20report.pdf", null, "My report.pdf", Connection.Local),
            // Pages without a server
            arrayOf("about:version", null, "about:version", Connection.Browser),
            arrayOf("about:blank", null, "about:blank", Connection.Browser),
            arrayOf("data:text/html,<p>hello</p>", null, "data:", Connection.Browser),
            arrayOf("", null, "", Connection.Browser),
        )
    }
}

class NewTabAddressTest {
    @Test
    fun `an empty page is a new tab`() {
        assertEquals(listOf(true, true, true), listOf("", "about:blank", "about:newtab").map { PageAddress(it).isNewTab })
    }

    @Test
    fun `other pages are not new tabs`() {
        val urls = listOf("about:version", "https://example.com/", "about:blank#part", "data:,")
        assertEquals(List(urls.size) { false }, urls.map { PageAddress(it).isNewTab })
    }
}

@RunWith(Parameterized::class)
class LocalNetworkTest(private val url: String, private val isLocal: Boolean) {
    @Test
    fun `devices at home are told from sites`() = assertEquals(isLocal, PageAddress(url).isOnLocalNetwork)

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> = listOf(
            "http://192.168.1.1/", "https://192.168.0.254:8443/", "http://10.0.0.5/", "http://172.16.0.1/", "http://172.31.9.9/",
            "http://169.254.1.1/", "http://printer.local/", "http://nas/", "http://nas.home.arpa/", "http://[fe80::1]/",
            "http://[fd12:3456::1]/",
        ).map { arrayOf<Any>(it, true) } + listOf(
            "https://example.com/", "http://8.8.8.8/", "http://172.15.0.1/", "http://172.32.0.1/", "http://192.169.1.1/",
            "http://localhost:8000/", "http://127.0.0.1/", "http://[::1]/", "http://[2001:db8::1]/", "about:blank",
            "file:///data/file.html", "https://local.example.com/", "https://10.example.com/", "",
        ).map { arrayOf<Any>(it, false) }
    }
}
