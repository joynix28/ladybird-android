// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.settings

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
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
        val settings = BrowserSettings().toEngineSettings()
        assertEquals("true", settings.textAt("globalPrivacyControl"))
        assertEquals("false", settings.textAt("searchEngine", "suggestions"))
        assertEquals("never", settings.textAt("crashReportSending"))
        assertEquals("block-audio", settings.textAt("autoplay", "policy"))
    }

    /** NB: Ads and trackers are up to the extensions. */
    @Test
    fun `the engine gets the rules of the user, and those for dangerous sites`() {
        fun rules(settings: BrowserSettings, dangers: List<String> = emptyList()) =
            settings.toEngineSettings(dangers).let { it.textAt("contentBlockers", "enabled") to it.textAt("contentBlockers", "customFilters") }
        assertEquals("true" to "unencrypted-in-private off", rules(BrowserSettings()))
        val settings = BrowserSettings(protection = Protection().withHttpsOnly(HttpsOnly.Nowhere))
        assertEquals("false" to "", rules(settings))
        assertEquals("true" to "underlined-links on\ndangers /a/b", rules(settings.copy(readingHelp = setOf(ReadingHelp.UnderlinedLinks)), listOf("dangers /a/b")))
    }

    @Test
    fun `the DNS of the system needs no server`() {
        val settings = BrowserSettings(dnsProvider = DnsProvider.System).toEngineSettings()
        assertEquals("system", settings.textAt("dnsSettings", "mode"))
        assertEquals(JsonNull, settings.at("dnsSettings", "server"))
    }

    @Test
    fun `every other DNS is encrypted`() {
        for (provider in DnsProvider.entries - DnsProvider.System - DnsProvider.Own) {
            val settings = BrowserSettings(dnsProvider = provider).toEngineSettings()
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
                BrowserSettings(zoomPercent = percent).toEngineSettings().textAt("content", "defaultZoomLevelFactor")
            },
        )
    }

    @Test
    fun `the theme is one that the engine knows`() {
        val names = Theme.entries.map { BrowserSettings(theme = it).toEngineSettings().textAt("appearance", "websiteColorScheme") }
        assertEquals(listOf("system", "light", "dark"), names)
    }

    @Test
    fun `the settings are valid JSON`() {
        val settings = BrowserSettings().toEngineSettings()
        assertEquals(settings, Json.parseToJsonElement(settings.toString()))
    }
}

class UserAgentTest {
    private val own = "Mozilla/5.0 (Android 10; Mobile) Lagon/16"
    private val compatible = "Mozilla/5.0 (Android 10; Mobile; rv:162.0) Gecko/162.0 Firefox/162.0 Lagon/16"

    @Test
    fun `a desktop browser is none of a phone`() {
        assertEquals("Mozilla/5.0 (X11; Linux x86_64) Lagon/16", desktopUserAgent(own))
        assertEquals("Mozilla/5.0 (X11; Linux x86_64; rv:162.0) Gecko/20100101 Firefox/162.0 Lagon/16", desktopUserAgent(compatible))
    }

    @Test
    fun `a desktop browser stays one`() {
        for (name in listOf(own, compatible)) assertEquals(desktopUserAgent(name), desktopUserAgent(desktopUserAgent(name)))
    }
}
