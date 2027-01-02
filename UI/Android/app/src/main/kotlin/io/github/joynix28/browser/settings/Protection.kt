package io.github.joynix28.browser.settings

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** What pages may use, unless the user does not want them to. Each is turned off by rules of the engine. */
enum class Technology(vararg val rules: String) {
    /** Pages over a connection that anyone in between can read and change. */
    UnencryptedPages("|http://\$document", "@@$LOCAL_ADDRESSES\$document"),
    Scripts("*\$csp=$NO_SCRIPTS"),
    OtherSitesScripts("*\$script,third-party"),
    OtherSitesFrames("*\$subdocument,third-party"),
    OtherSitesFonts("*\$font,third-party"),
    Calls("*\$csp=webrtc 'block'"),
    WebSockets("*\$websocket"),
    Pings("*\$ping"),
}

private const val NO_SCRIPTS = "script-src 'none'"

/** Devices of the own network, which hardly ever have a certificate, as a regular expression. */
private const val LOCAL_ADDRESSES =
    "/^http:\\/\\/(localhost|127\\.|10\\.|192\\.168\\.|172\\.(1[6-9]|2[0-9]|3[01])\\.|\\[|[^.\\/]+(:|\\/|\$)|" +
        "[^\\/]+\\.(local|home|lan|internal)(:|\\/|\$))/"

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

    /** The rules that these choices stand for, as the engine reads them. */
    fun rules(): String = buildList {
        Technology.entries.filter(blocked::contains).forEach { addAll(it.rules) }
        for (site in unencryptedSites.filter(::isSite)) add("@@|http://$site^\$document")
        for ((site, mayRun) in scriptsOfSites) {
            if (!isSite(site)) continue
            val exception = if (mayRun) "@@" else ""
            add("$exception||$site^\$csp=$NO_SCRIPTS")
            // What other sites show on the page counts as part of it.
            add("$exception*\$csp=$NO_SCRIPTS,domain=$site")
        }
    }.joinToString("\n")

    /** What the blocker of the engine is to do, which the browser only uses for these rules. */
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
