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
    Scripts("scripts"),
    OtherSitesScripts("scripts-of-others"),
    OtherSitesFrames("frames-of-others"),
    OtherSitesFonts("fonts-of-others"),
    Calls("calls"),
    WebSockets("websockets"),
    Pings("pings"),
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
    val blocked: Set<Technology> = emptySet(),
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

    /** Whether the engine refuses the page at this address because its connection is not encrypted. */
    fun refusesUnencrypted(site: String): Boolean = Technology.UnencryptedPages in blocked && site !in unencryptedSites

    /** The rules that these choices stand for, one in each line, as the engine reads them. */
    fun rules(): String = buildList {
        Technology.entries.filter(blocked::contains).forEach { add("${it.switch} off") }
        unencryptedSites.filter(::isSite).forEach { add("${Technology.UnencryptedPages.switch} on $it") }
        for ((site, mayRun) in scriptsOfSites) if (isSite(site)) add("${Technology.Scripts.switch} ${if (mayRun) "on" else "off"} $site")
    }.joinToString("\n")

    /** What the engine gets, which has rules for sites in the place of a blocker. Ads and trackers are up to the extensions. */
    fun toEngineSettings(): JsonObject = buildJsonObject {
        val rules = rules()
        put("enabled", rules.isNotEmpty())
        put("customFilters", rules)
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
