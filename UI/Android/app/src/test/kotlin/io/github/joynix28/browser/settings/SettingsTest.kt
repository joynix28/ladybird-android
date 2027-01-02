package io.github.joynix28.browser.settings

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.net.URI
import java.net.URLDecoder

/** That a search engine gets the words as the user typed them. */
@RunWith(Parameterized::class)
class SearchEngineTest(private val engine: SearchEngine, private val query: String) {
    @Test
    fun `the words arrive as they were typed`() {
        val parameters = URI(engine.searchUrl(query)).rawQuery.split('&').map { URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        assertTrue(parameters.toString(), query.trim() in parameters)
    }

    @Test
    fun `the connection is secure`() = assertEquals("https", URI(engine.searchUrl(query)).scheme)

    companion object {
        private val queries = listOf(
            "weather", "two words", "  spaces around  ", "a&b=c", "100% sure", "c++", "c#", "what?", "a/b\\c",
            "été à la mer", "日本語", "🙂", "\"exact\"", "<script>alert(1)</script>", "%s", "a+b",
        )

        @JvmStatic
        @Parameterized.Parameters(name = "{0}: {1}")
        fun cases(): List<Array<Any>> = (SearchEngine.entries - SearchEngine.Own).flatMap { engine -> queries.map { arrayOf(engine, it) } }
    }
}

class EngineSettingsTest {
    private fun JsonObject.at(vararg path: String) = path.dropLast(1).fold(this) { json, key -> json.getValue(key).jsonObject }
        .getValue(path.last())

    private fun JsonObject.textAt(vararg path: String) = at(*path).jsonPrimitive.content

    @Test
    fun `privacy is on by default`() {
        val settings = BrowserSettings().toEngineSettings(listOf("fr", "en"))
        assertEquals("true", settings.textAt("contentBlockers", "enabled"))
        assertEquals("true", settings.textAt("globalPrivacyControl"))
        assertEquals("false", settings.textAt("searchEngine", "suggestions"))
        assertEquals("never", settings.textAt("crashReportSending"))
        assertEquals("block-audio", settings.textAt("autoplay", "policy"))
    }

    private fun BrowserSettings.blocks(list: String): Boolean =
        toEngineSettings(listOf("fr", "en")).textAt("contentBlockers", "builtInLists", list).toBoolean()

    private fun BrowserSettings.subscriptions(): Map<String, Boolean> =
        toEngineSettings(listOf("fr", "en")).at("contentBlockers", "customSubscriptions").jsonArray.associate {
            assertEquals("https", URI(it.jsonObject.textAt("url")).scheme)
            it.jsonObject.textAt("identifier") to it.jsonObject.textAt("enabled").toBoolean()
        }

    @Test
    fun `advertising is blocked in the languages of the user`() {
        val settings = BrowserSettings()
        assertTrue(settings.blocks("easyList"))
        assertTrue(settings.blocks("easyPrivacy"))
        assertTrue(settings.blocks("listeFR"))
        assertFalse(settings.blocks("easyListGermany"))
        assertFalse(settings.blocks("easyListCookie"))
        assertTrue(settings.subscriptions().getValue("ublock-filters"))
    }

    @Test
    fun `dangerous sites are blocked with advertising or without`() {
        val settings = BrowserSettings(protection = Protection(shields = setOf(Shield.DangerousSites)))
        assertEquals("true", settings.toEngineSettings(listOf("fr")).textAt("contentBlockers", "enabled"))
        assertFalse(settings.blocks("easyList"))
        assertFalse(settings.blocks("listeFR"))
        assertFalse(settings.subscriptions().getValue("ublock-filters"))
        for (list in listOf("malware", "phishing", "ublock-badware")) assertTrue(settings.subscriptions().getValue(list))
    }

    @Test
    fun `nothing is blocked once all of it is turned off`() {
        val settings = BrowserSettings(protection = Protection(isOn = false))
        assertEquals("false", settings.toEngineSettings(emptyList()).textAt("contentBlockers", "enabled"))
        assertFalse(settings.subscriptions().values.any { it })
    }

    @Test
    fun `cookie notices are hidden only when asked to`() {
        assertTrue(BrowserSettings(protection = Protection().withShield(Shield.CookieNotices, isUp = true)).blocks("easyListCookie"))
    }

    @Test
    fun `the lists are updated every day`() {
        val settings = BrowserSettings().toEngineSettings(emptyList())
        assertEquals("true", settings.textAt("backgroundNetworking", "enabled"))
        assertEquals("true", settings.textAt("backgroundNetworking", "features", "contentBlockerSubscriptionUpdates"))
    }

    @Test
    fun `the DNS of the system needs no server`() {
        val settings = BrowserSettings(dnsProvider = DnsProvider.System).toEngineSettings(listOf("fr", "en"))
        assertEquals("system", settings.textAt("dnsSettings", "mode"))
        assertEquals(JsonNull, settings.at("dnsSettings", "server"))
    }

    @Test
    fun `every other DNS is encrypted`() {
        for (provider in DnsProvider.entries - DnsProvider.System - DnsProvider.Own) {
            val settings = BrowserSettings(dnsProvider = provider).toEngineSettings(listOf("fr", "en"))
            assertEquals("custom", settings.textAt("dnsSettings", "mode"))
            assertEquals("https", settings.textAt("dnsSettings", "type"))
            assertEquals(provider.server?.host, settings.textAt("dnsSettings", "server"))
            assertTrue(settings.textAt("dnsSettings", "path").startsWith("/"))
        }
    }

    @Test
    fun `the zoom is a factor`() {
        val expected = mapOf(50 to "0.5", 100 to "1.0", 150 to "1.5", 200 to "2.0")
        assertEquals(
            expected,
            expected.mapValues { (percent, _) ->
                BrowserSettings(zoomPercent = percent).toEngineSettings(listOf("fr", "en")).textAt("content", "defaultZoomLevelFactor")
            },
        )
    }

    @Test
    fun `the theme is one that the engine knows`() {
        val names = Theme.entries.map { BrowserSettings(theme = it).toEngineSettings(listOf("fr", "en")).textAt("appearance", "websiteColorScheme") }
        assertEquals(listOf("system", "light", "dark"), names)
    }

    @Test
    fun `the settings are valid JSON`() {
        val settings = BrowserSettings().toEngineSettings(listOf("fr", "en"))
        assertEquals(settings, Json.parseToJsonElement(settings.toString()))
    }
}

class UserAgentTest {
    private val mobile = "Mozilla/5.0 (Linux; Android 10; K) Ladybird/1.0 AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/159.0.0.0 Mobile Safari/537.36"

    @Test
    fun `a desktop browser is none of a phone`() {
        assertEquals(
            "Mozilla/5.0 (X11; Linux x86_64) Ladybird/1.0 AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Safari/537.36",
            desktopUserAgent(mobile),
        )
    }

    @Test
    fun `a desktop browser stays one`() = assertEquals(desktopUserAgent(mobile), desktopUserAgent(desktopUserAgent(mobile)))
}
