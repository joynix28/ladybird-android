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
            scriptsOfSites = mapOf("example.com\nscripts on evil.example" to true, "" to false, "a,b" to true),
            unencryptedSites = setOf("*", "a^\$important"),
        )
        assertEquals("", protection.rules())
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
            "unencrypted off", "scripts off", "calls off", "unencrypted on old.example", "scripts on example.com", "scripts off other.example",
        )
        assertEquals(expected, protection.rules().lines())
    }

    @Test
    fun `pages without encryption are refused only when asked to`() {
        assertFalse(Protection().refusesUnencrypted("example.com"))
        val strict = Protection().withBlocked(Technology.UnencryptedPages, isBlocked = true)
        assertTrue(strict.refusesUnencrypted("example.com"))
        assertFalse(strict.copy(unencryptedSites = setOf("example.com")).refusesUnencrypted("example.com"))
    }

    @Test
    fun `what an earlier version kept of its filters is left out`() {
        val kept = """{"isOn":true,"shields":["Ads"],"ownRules":"||ads.example^","blocked":["Calls"],"cookies":"None"}"""
        assertEquals(Protection(blocked = setOf(Technology.Calls), cookies = CookiePolicy.None), Protection.fromJson(kept))
    }

    @Test
    fun `the engine only blocks what sites may not use`() {
        assertEquals("false", Protection().toEngineSettings()["enabled"].toString())
        val strict = Protection(blocked = setOf(Technology.WebSockets)).toEngineSettings()
        assertEquals("true", strict["enabled"].toString())
        assertEquals("\"websockets off\"", strict["customFilters"].toString())
    }
}
