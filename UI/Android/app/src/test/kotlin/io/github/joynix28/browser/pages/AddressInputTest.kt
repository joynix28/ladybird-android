// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Whether what the user types is opened as an address, or searched for. */
@RunWith(Parameterized::class)
class AddressInputTest(private val input: String, private val expected: AddressInput) {
    @Test
    fun parse() = assertEquals(expected, AddressInput.parse(input))

    companion object {
        private fun secure(input: String) = input to AddressInput.Address("https://$input", canFallBackToHttp = true)

        private fun local(input: String) = input to AddressInput.Address("http://$input")

        private fun asIs(input: String) = input to AddressInput.Address(input)

        private fun search(input: String) = input to AddressInput.Search(input.trim())

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> = listOf(
            // Hosts
            secure("example.com"),
            secure("www.example.com"),
            secure("example.com."),
            secure("EXAMPLE.com"),
            secure("sub.domain.example.co.uk"),
            secure("a-b.example.fr"),
            secure("bücher.example"),
            secure("éducation.gouv.fr"),
            secure("例え.テスト"),
            secure("xn--r8jz45g.xn--zckzah"),
            secure("пример.рф"),
            secure("example.com/path"),
            secure("example.com/path/with/more?query=1&other=2#part"),
            secure("example.com?query=a"),
            secure("example.com#part"),
            secure("example.com/a,b;c=d"),
            secure("example.com/é"),
            secure("example.com:8443"),
            secure("example.com:8443/path"),
            secure("example.com:1/"),
            secure("example.com:65535"),
            secure("user@example.com"),
            secure("user:password@example.com/path"),
            secure("1.1.1.1"),
            secure("8.8.8.8/dns-query"),
            secure("255.255.255.255"),
            secure("[2001:db8::1]"),
            secure("[2001:db8::1]:8080/path"),
            secure("raspberry:8080"),
            secure("raspberry/"),
            secure("nas:5000/files"),
            secure("t.co/abc"),
            secure("3.14.example"),
            // The device itself, and the network at home
            local("localhost"),
            local("localhost:8000"),
            local("localhost/path"),
            local("app.localhost:3000"),
            local("LOCALHOST"),
            local("127.0.0.1"),
            local("127.0.0.1:8080/status"),
            local("127.1.2.3"),
            local("10.0.0.1"),
            local("192.168.1.1"),
            local("192.168.1.254:80/login"),
            local("172.16.0.1"),
            local("172.31.255.255"),
            local("[::1]"),
            local("[::1]:3000"),
            secure("172.15.0.1"),
            secure("172.32.0.1"),
            secure("192.169.1.1"),
            secure("11.0.0.1"),
            // Addresses with a scheme
            asIs("https://example.com"),
            asIs("http://example.com"),
            asIs("HTTPS://example.com"),
            asIs("http://localhost:8080/"),
            asIs("https://example.com/a?b=c#d"),
            asIs("https://raspberry"),
            asIs("about:blank"),
            asIs("about:version"),
            asIs("data:text/plain,hello"),
            asIs("data:text/html,<p>two words</p>"),
            asIs("view-source:https://example.com/"),
            // Schemes that the browser does not open
            search("javascript:alert(1)"),
            search("JavaScript:alert(document.cookie)"),
            search("javascript:void 0"),
            search("vbscript:msgbox"),
            search("file:///data/data/app/secret"),
            search("content://contacts/people"),
            search("intent://scan/#Intent;scheme=zxing;end"),
            search("chrome://settings"),
            search("blob:https://example.com/id"),
            search("resource://internal"),
            search("mailto:someone@example.com"),
            search("sip:someone@example.com"),
            search("javascript:alert('@')"),
            search("tel:+33123456789"),
            search("market://details?id=app"),
            // Words
            search("weather"),
            search("météo paris"),
            search("how to cook rice"),
            search("what is example.com"),
            search("example.com is down"),
            search("c++"),
            search("c#"),
            search(".net"),
            search("node.js tutorial"),
            search("what?"),
            search("1+1"),
            search("3.14"),
            search("1.2.3"),
            search("2027"),
            search("10:30"),
            search("name:@"),
            search("note: buy milk"),
            search("error: cannot open file"),
            search("std::vector"),
            search("a..b"),
            search("..."),
            search("."),
            search("/"),
            search("?"),
            search("#"),
            search("@someone"),
            search("someone@"),
            search("-"),
            search("example."),
            search("example.1"),
            search("hello.c0m"),
            search("🙂"),
            search("日本語"),
            search("\"exact words\""),
            search("site:example.com words"),
            // Addresses that are not valid
            search("256.1.1.1"),
            search("1.1.1.999"),
            search("example.com:0"),
            search("example.com:65536"),
            search("example.com:99999"),
            search("http://"),
            search("https://"),
            search("http:example"),
            search("https:/example.com"),
            search("https://example.com/two words"),
            // Spaces around it do not count
            "  example.com  " to AddressInput.Address("https://example.com", canFallBackToHttp = true),
            "\texample.com\n" to AddressInput.Address("https://example.com", canFallBackToHttp = true),
            "  two words  " to AddressInput.Search("two words"),
            "  https://example.com/  " to AddressInput.Address("https://example.com/"),
            "" to AddressInput.Nothing,
            " " to AddressInput.Nothing,
            "\n\t " to AddressInput.Nothing,
        ).map { (input, expected) -> arrayOf(input, expected) }
    }
}
