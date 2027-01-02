// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.logins

import io.github.joynix28.browser.data.Login
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PasswordCheckTest {
    private fun login(origin: String, password: String, userName: String = "ada@example.com") =
        OpenLogin(Login(id = origin.hashCode().toLong(), origin = origin, userName = userName, sealedPassword = "", createdAt = 0), password)

    @Test
    fun `what people take most is easy to guess`() {
        for (password in listOf("123456", "azerty", "motdepasse", "Password1!", "aaaaaaaaaaaa", "qwertyuiop123", "Soleil2024", "abcdefghijkl", "ada12345")) {
            assertTrue(password, PasswordCheck.isWeak(login("https://example.com", password).login, password))
        }
    }

    @Test
    fun `the name of the site is easy to guess`() {
        assertTrue(PasswordCheck.isWeak(login("https://marmiton.org", "Marmiton2024").login, "Marmiton2024"))
    }

    @Test
    fun `what the browser makes is not`() {
        repeat(50) {
            val password = PasswordMaker.make()
            assertFalse(password, PasswordCheck.isWeak(login("https://example.com", password).login, password))
        }
        assertFalse(PasswordCheck.isWeak(login("https://example.com", "cheval agrafe batterie correct").login, "cheval agrafe batterie correct"))
    }

    @Test
    fun `a password for two sites is reused, and one for two pages of a site is not`() {
        val strong = PasswordMaker.make()
        val other = PasswordMaker.make()
        val first = login("https://example.com", strong)
        val second = login("https://example.org", strong)
        val third = login("https://accounts.example.net", other)
        val fourth = login("https://www.example.net", other)
        assertEquals(mapOf(first to setOf(PasswordFlaw.Reused), second to setOf(PasswordFlaw.Reused)), PasswordCheck.flawsOf(listOf(first, second, third, fourth)))
    }

    @Test
    fun `a service only gets the start of a digest`() = runTest {
        // SHA-1 of "secret" is E5E9FA1BA31ECD1AE84F75CAAA474F3A663F05F4.
        val addresses = mutableListOf<String>()
        val answer = "0018A45C4D1DEF81644B54AB7F969B88D65:1\r\nA1BA31ECD1AE84F75CAAA474F3A663F05F4:231\r\n00D4F6E8FA6EECAD2A3AA415EEC418D38EC:0"
        val leaks = LeakedPasswords { url, _ ->
            addresses += url
            (if (url.endsWith("E5E9F")) answer else "").encodeToByteArray()
        }
        assertEquals(setOf("secret"), leaks.among(setOf("secret", "another one")))
        assertEquals(2, addresses.size)
        assertTrue("https://api.pwnedpasswords.com/range/E5E9F" in addresses)
        assertTrue(addresses.all { it.substringAfterLast('/').length == 5 })
    }

    @Test
    fun `padding is not a leak`() = runTest {
        val leaks = LeakedPasswords { _, _ -> "A1BA31ECD1AE84F75CAAA474F3A663F05F4:0".encodeToByteArray() }
        assertEquals(emptySet<String>(), leaks.among(setOf("secret")))
    }

    @Test
    fun `the gate shuts once the user is done, and waits for a file`() = runTest {
        var time = 1000L
        val gate = PasswordGate(backgroundScope) { time }
        gate.enter()
        gate.open()
        // One screen takes the place of another.
        gate.enter()
        gate.leave()
        advanceTimeBy(5_000)
        assertTrue(gate.isOpen.value)
        gate.expectReturn()
        gate.handleBackground()
        time += 60_000
        gate.handleForeground()
        assertTrue(gate.isOpen.value)
        gate.handleBackground()
        assertFalse(gate.isOpen.value)
        gate.handleForeground()
        gate.open()
        gate.leave()
        advanceTimeBy(5_000)
        assertFalse(gate.isOpen.value)
    }
}
