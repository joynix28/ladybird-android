// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.settings

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsTest {
    @Test
    fun `a server is read from its address`() {
        val addresses = mapOf(
            "dns.example.org" to DnsServer("dns.example.org"),
            " https://dns.example.org/ " to DnsServer("dns.example.org"),
            "https://dns.example.org/profile/query" to DnsServer("dns.example.org", "/profile/query"),
            "https://dns.example.org:8443/dns-query" to DnsServer("dns.example.org", port = 8443),
        )
        addresses.forEach { (text, server) -> assertEquals(text, server, DnsServer.parse(text)) }
    }

    @Test
    fun `what is no address of a server is refused`() =
        listOf("", " ", "dns", "http://dns.example.org", "https://user@dns.example.org", "https://dns.example.org/?dns=1", "dns example.org")
            .forEach { assertNull(it, DnsServer.parse(it)) }

    @Test
    fun `the address of a server is the one that is asked`() {
        assertEquals("https://dns.example.org/dns-query", DnsServer("dns.example.org").url)
        assertEquals("https://dns.example.org:8443/q", DnsServer("dns.example.org", "/q", 8443).url)
    }

    @Test
    fun `every server that is offered has an address`() {
        (DnsProvider.entries - DnsProvider.System - DnsProvider.Own).forEach { provider ->
            val server = checkNotNull(provider.server) { provider.name }
            assertEquals(provider.name, server.host, DnsServer.parse(server.url)?.host)
            assertTrue(provider.name, !provider.title.isNullOrEmpty())
        }
    }

    @Test
    fun `a question is written as the servers read it`() {
        val expected = byteArrayOf(0, 0, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0, 1, 'a'.code.toByte(), 2, 'f'.code.toByte(), 'r'.code.toByte(), 0, 0, 1, 0, 1)
        assertArrayEquals(expected, DnsCheck.question("a.fr"))
    }

    @Test
    fun `only an answer with a record counts`() {
        val answer = byteArrayOf(0, 0, 0x81.toByte(), 0x80.toByte(), 0, 1, 0, 2, 0, 0, 0, 0)
        assertTrue(DnsCheck.hasAnswer(answer))
        assertFalse("without a record", DnsCheck.hasAnswer(answer.copyOf().also { it[7] = 0 }))
        assertFalse("with an error", DnsCheck.hasAnswer(answer.copyOf().also { it[3] = 0x83.toByte() }))
        assertFalse("a question", DnsCheck.hasAnswer(answer.copyOf().also { it[2] = 1 }))
        assertFalse("cut short", DnsCheck.hasAnswer(answer.copyOf(6)))
    }

    @Test
    fun `a server of the user's own goes to the engine`() {
        val settings = BrowserSettings(dnsProvider = DnsProvider.Own, ownDnsUrl = "https://dns.example.org/mine")
        assertEquals(DnsServer("dns.example.org", "/mine"), settings.dnsServer)
        assertNull(settings.copy(ownDnsUrl = "nothing").dnsServer)
    }
}
