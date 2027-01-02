// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectionTest {
    @Test
    fun `what was written can be read again`() {
        val protection = Protection(
            blocked = setOf(Technology.Scripts, Technology.Calls),
            scriptsOfSites = mapOf("example.org" to true),
            unencryptedSites = setOf("old.example"),
            cookies = CookiePolicy.None,
        )
        assertEquals(protection, Protection.fromJson(protection.toJson()))
    }

    @Test
    fun `what is no protection is not read as one`() {
        for (text in listOf("", "{", "[]", "3", "{\"blocked\":7}")) assertNull(text, Protection.fromJson(text))
    }

    @Test
    fun `a site follows the others unless it was told otherwise`() {
        val open = Protection()
        assertTrue(open.mayRunScripts("example.com"))
        val closed = open.withScripts("example.com", mayRun = false)
        assertFalse(closed.mayRunScripts("example.com"))
        assertTrue(closed.mayRunScripts("example.org"))
        assertEquals(open, closed.withScripts("example.com", mayRun = true))
    }

    @Test
    fun `the name of a site cannot write a rule of its own`() {
        val protection = Protection(
            blocked = emptySet(),
            scriptsOfSites = mapOf("example.com\nscripts on evil.example" to true, "" to false, "a,b" to true),
            unencryptedSites = setOf("*", "a^\$important"),
        )
        assertEquals(emptyList<String>(), protection.rules())
    }

    /** What `Libraries/LibFetch/Rust/src/site_rules.rs` reads. */
    @Test
    fun `each choice is a rule in a line of its own`() {
        val protection = Protection(
            blocked = setOf(Technology.Scripts, Technology.Calls, Technology.UnencryptedPages),
            scriptsOfSites = mapOf("example.com" to true, "other.example" to false),
            unencryptedSites = setOf("old.example"),
        )
        val expected = listOf(
            "unencrypted off", "scripts off", "calls off", "unencrypted on old.example", "unencrypted-in-private on old.example",
            "scripts on example.com", "scripts off other.example",
        )
        assertEquals(expected, protection.rules())
    }

    @Test
    fun `pages without encryption are refused where the user wants that`() {
        assertEquals(HttpsOnly.PrivateTabs, Protection().httpsOnly)
        for (choice in HttpsOnly.entries) {
            val protection = Protection().withHttpsOnly(choice)
            assertEquals(choice, protection.httpsOnly)
            assertEquals(choice == HttpsOnly.Everywhere, protection.refusesUnencrypted("example.com", isPrivate = false))
            assertEquals(choice != HttpsOnly.Nowhere, protection.refusesUnencrypted("example.com", isPrivate = true))
        }
        val strict = Protection().withHttpsOnly(HttpsOnly.Everywhere).copy(unencryptedSites = setOf("example.com"))
        assertFalse(strict.refusesUnencrypted("example.com", isPrivate = false))
        assertFalse(strict.refusesUnencrypted("old.example.com", isPrivate = true))
        assertTrue(strict.refusesUnencrypted("notexample.com", isPrivate = false))
    }

    @Test
    fun `what an earlier version kept of its filters is left out`() {
        val kept = """{"isOn":true,"shields":["Ads"],"ownRules":"||ads.example^","blocked":["Calls"],"cookies":"None"}"""
        assertEquals(Protection(blocked = setOf(Technology.Calls), cookies = CookiePolicy.None), Protection.fromJson(kept))
    }
}
