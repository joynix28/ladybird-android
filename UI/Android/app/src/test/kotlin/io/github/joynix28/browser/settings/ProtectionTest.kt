package io.github.joynix28.browser.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectionTest {
    @Test
    fun `the first choice blocks advertising, trackers and dangerous sites`() {
        assertEquals(ProtectionLevel.Balanced, Protection().level)
        assertNull(Protection().withShield(Shield.Social, isUp = true).level)
    }

    @Test
    fun `what was written can be read again`() {
        val protection = Protection(
            shields = setOf(Shield.Ads),
            lists = mapOf("easyList" to false),
            ownLists = listOf("https://example.com/list.txt"),
            ownRules = "||ads.example^",
            trustedSites = setOf("example.com"),
            blocked = setOf(Technology.Scripts, Technology.Calls),
            scriptsOfSites = mapOf("example.org" to true),
            unencryptedSites = setOf("old.example"),
            cookies = CookiePolicy.None,
        )
        assertEquals(protection, Protection.fromJson(protection.toJson()))
    }

    @Test
    fun `what is no protection is not read as one`() {
        for (text in listOf("", "{", "[]", "3", "{\"shields\":7}")) assertNull(text, Protection.fromJson(text))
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
            scriptsOfSites = mapOf("example.com\n@@||evil.example^" to true, "" to false, "a,b" to true),
            unencryptedSites = setOf("*", "a^\$important"),
        )
        assertEquals("", protection.rules())
    }

    @Test
    fun `a rule is there once`() {
        val rule = "||example.com/advertising.png^"
        assertEquals(rule, Protection().withRule(rule).withRule(rule).ownRules)
    }

    @Test
    fun `a rule against an image goes by its path`() {
        assertEquals("||example.com/a/b.png^", Protection.ruleAgainst("https://example.com/a/b.png?size=3#top"))
        for (url in listOf("data:image/png;base64,AAAA", "about:blank", "https://example.com/*", "https://example.com/a|b", "blob:x")) {
            assertNull(url, Protection.ruleAgainst(url))
        }
    }

    @Test
    fun `a list comes over an encrypted connection`() {
        assertEquals("https://example.com/list.txt", Protection.listAddress(" https://example.com/list.txt "))
        for (text in listOf("http://example.com/list.txt", "example.com", "file:///etc/hosts", "https://", "two words")) {
            assertNull(text, Protection.listAddress(text))
        }
    }

    @Test
    fun `pages without encryption are refused only when asked to`() {
        assertFalse(Protection().refusesUnencrypted("example.com"))
        val strict = Protection().withBlocked(Technology.UnencryptedPages, isBlocked = true)
        assertTrue(strict.refusesUnencrypted("example.com"))
        assertFalse(strict.copy(unencryptedSites = setOf("example.com")).refusesUnencrypted("example.com"))
        assertFalse(strict.withTrusted("example.com", isTrusted = true).refusesUnencrypted("example.com"))
        assertFalse(strict.copy(isOn = false).refusesUnencrypted("example.com"))
    }

    @Test
    fun `every list has a name of its own and comes over an encrypted connection`() {
        assertEquals(FilterLists.all.size, FilterLists.all.distinctBy(FilterList::identifier).size)
        for (list in FilterLists.all) assertEquals(list.title, list.url, list.url?.let(Protection::listAddress))
    }
}
