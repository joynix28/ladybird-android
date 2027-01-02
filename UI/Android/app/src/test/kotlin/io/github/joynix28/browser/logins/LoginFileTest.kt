// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.logins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginFileTest {
    private val ada = LoginFile.Entry("https://example.org", "ada", "secret")

    @Test
    fun `files of other browsers are read`() {
        val files = mapOf(
            "Chrome" to "name,url,username,password,note\nexample.org,https://example.org/login,ada,secret,\n",
            "Firefox" to "\"url\",\"username\",\"password\",\"httpRealm\",\"formActionOrigin\"\n\"https://example.org\",\"ada\",\"secret\",,\n",
            "Safari" to "Title,URL,Username,Password,Notes,OTPAuth\nexample.org,https://example.org/,ada,secret,,\n",
        )
        files.forEach { (browser, text) -> assertEquals(browser, listOf(ada), LoginFile.parse(text)) }
    }

    @Test
    fun `what is no list of logins has none`() =
        listOf("", "hello", "a,b,c\n1,2,3\n").forEach { assertEquals(it, emptyList<LoginFile.Entry>(), LoginFile.parse(it)) }

    @Test
    fun `an address becomes its origin`() {
        val origins = mapOf(
            "https://Example.org/login?a=1" to "https://example.org",
            "example.org" to "https://example.org",
            "http://192.168.1.1/admin" to "http://192.168.1.1",
            "https://example.org:8443/" to "https://example.org:8443",
        )
        origins.forEach { (address, origin) -> assertEquals(address, origin, LoginFile.originOf(address)) }
        assertNull(LoginFile.originOf("android://app"))
    }

    @Test
    fun `sites are told apart`() {
        assertEquals(SiteMatch.Exact, matchSites("https://example.org", "https://example.org"))
        assertEquals(SiteMatch.SameSite, matchSites("https://login.example.org", "https://www.example.org"))
        assertEquals(SiteMatch.None, matchSites("https://example.org", "https://example.org.evil.test"))
        assertEquals("never without encryption", SiteMatch.None, matchSites("https://example.org", "http://example.org"))
        assertEquals("not among the users of a host", SiteMatch.None, matchSites("https://ada.github.io", "https://bob.github.io"))
    }

    @Test
    fun `passwords that are made are long and mixed`() = repeat(50) {
        val password = PasswordMaker.make()
        assertTrue(password.length >= 16)
        assertTrue(password.any(Char::isDigit) && password.any(Char::isUpperCase) && password.any(Char::isLowerCase))
        assertNotEquals(password, PasswordMaker.make())
    }
}
