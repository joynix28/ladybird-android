// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.settings

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * What pages may use, unless the user does not want them to.
 *
 * @param switch what `Libraries/LibFetch/Rust/src/site_rules.rs` calls it.
 */
enum class Technology(val switch: String) {
    /** Pages over a connection that anyone in between can read and change, except for devices of the own network. */
    UnencryptedPages("unencrypted"),

    /** The same, in private tabs alone. */
    UnencryptedPrivatePages("unencrypted-in-private"),
    Scripts("scripts"),
    OtherSitesScripts("scripts-of-others"),
    OtherSitesFrames("frames-of-others"),
    OtherSitesFonts("fonts-of-others"),
    Calls("calls"),
    WebSockets("websockets"),
    Pings("pings"),
}

/** Where pages have to be encrypted. */
enum class HttpsOnly(val refused: Technology?) {
    Everywhere(Technology.UnencryptedPages),
    PrivateTabs(Technology.UnencryptedPrivatePages),
    Nowhere(null),
}

/** What makes every site easier to read. */
enum class ReadingHelp(val switch: String) {
    UnderlinedLinks("underlined-links"),
    SpacedText("spaced-text"),
    SystemFont("system-font"),

    /** Nothing moves by itself. */
    Stillness("stillness"),
}

/** In the order of `WebView::CookiePolicy`. */
enum class CookiePolicy {
    /** Every site may keep some. One that is part of other sites gets new ones on each, so that it cannot tell who visits them. */
    KeptApart,

    /** Only the site that is open. */
    OpenSite,
    None,
}

/** What sites may do. Ads and trackers are up to the extensions. */
@Serializable
data class Protection(
    val blocked: Set<Technology> = setOf(Technology.UnencryptedPrivatePages),
    /** The sites that may run scripts although others may not, or the other way round. */
    val scriptsOfSites: Map<String, Boolean> = emptyMap(),
    /** The sites that the user opens without encryption although others are not. */
    val unencryptedSites: Set<String> = emptySet(),
    val cookies: CookiePolicy = CookiePolicy.KeptApart,
) {
    fun withBlocked(technology: Technology, isBlocked: Boolean): Protection =
        copy(blocked = if (isBlocked) blocked + technology else blocked - technology)

    fun mayRunScripts(site: String): Boolean = scriptsOfSites[site] ?: (Technology.Scripts !in blocked)

    fun withScripts(site: String, mayRun: Boolean): Protection {
        val isAsOthers = mayRun == (Technology.Scripts !in blocked)
        return copy(scriptsOfSites = if (isAsOthers) scriptsOfSites - site else scriptsOfSites + (site to mayRun))
    }

    val httpsOnly: HttpsOnly get() = HttpsOnly.entries.first { it.refused == null || it.refused in blocked }

    fun withHttpsOnly(choice: HttpsOnly): Protection = copy(blocked = blocked - HttpsOnly.entries.mapNotNull(HttpsOnly::refused).toSet() + setOfNotNull(choice.refused))

    /** Whether the engine refuses the page of a site because its connection is not encrypted. */
    fun refusesUnencrypted(site: String, isPrivate: Boolean): Boolean {
        val isRefused = Technology.UnencryptedPages in blocked || isPrivate && Technology.UnencryptedPrivatePages in blocked
        // What goes for a site goes for everything that is a part of it, as in the engine.
        return isRefused && generateSequence(site) { it.substringAfter('.', "").ifEmpty { null } }.none(unencryptedSites::contains)
    }

    /** The rules that these choices stand for, as the engine reads them. */
    fun rules(): List<String> = buildList {
        Technology.entries.filter(blocked::contains).forEach { add("${it.switch} off") }
        for (site in unencryptedSites.filter(::isSite)) {
            add("${Technology.UnencryptedPages.switch} on $site")
            add("${Technology.UnencryptedPrivatePages.switch} on $site")
        }
        for ((site, mayRun) in scriptsOfSites) if (isSite(site)) add("${Technology.Scripts.switch} ${if (mayRun) "on" else "off"} $site")
    }

    fun toJson(): String = json.encodeToString(this)

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

        /** Reads what [toJson] wrote, or returns null if it is anything else. */
        fun fromJson(text: String): Protection? = try {
            json.decodeFromString<Protection>(text)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

        /** Whether the name of a site can be part of a rule without changing what the rule says. */
        private fun isSite(name: String): Boolean = name.isNotEmpty() && name.all { it.isLetterOrDigit() || it in ".-_" }
    }
}
