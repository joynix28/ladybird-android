package io.github.joynix28.browser.settings

import io.github.joynix28.browser.BuildConfig
import io.github.joynix28.browser.engine.Permission
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

enum class Theme { System, Light, Dark }

/** Who looks up the addresses of sites. All but the system do so over an encrypted connection. */
enum class DnsProvider(val title: String?, val host: String?, val path: String = "/dns-query") {
    System(null, null),
    Quad9("Quad9", "dns.quad9.net"),
    Dns0("DNS0.EU", "dns0.eu", "/"),
    Cloudflare("Cloudflare", "cloudflare-dns.com"),
    Mullvad("Mullvad", "dns.mullvad.net"),
}

/** The choices of the user. */
data class BrowserSettings(
    val theme: Theme = Theme.System,
    val look: Look = Look(),
    val searchEngine: SearchEngine = SearchEngine.DuckDuckGo,
    /** The address of a search engine of the user's own, with `%s` where the query goes. */
    val ownSearchUrl: String = "",
    val showsSearchSuggestions: Boolean = false,
    val protection: Protection = Protection(),
    /** What sites do not even get to ask for. */
    val refusedPermissions: Set<Permission> = emptySet(),
    val opensApplications: Boolean = true,
    val clearsSiteDataOnExit: Boolean = false,
    val sendsPrivacySignal: Boolean = true,
    val prefersHttps: Boolean = true,
    val dnsProvider: DnsProvider = DnsProvider.System,
    val blocksPopUps: Boolean = true,
    val blocksAutoplay: Boolean = true,
    val zoomPercent: Int = 100,
    val darkensPages: Boolean = false,
    val requestsDesktopSites: Boolean = false,
    val restoresTabs: Boolean = true,
    val clearsHistoryOnExit: Boolean = false,
    val hidesPrivateTabsInRecents: Boolean = true,
    /** Whether the browser looks for later versions of itself once a day. */
    val looksForUpdates: Boolean = true,
    /** Whether versions that are still being tried out count as well. */
    val getsBetas: Boolean = BuildConfig.VERSION_NAME.contains("dev"),
    val hasSeenWelcome: Boolean = false,
) {
    /** The address of what there is on the web for a query. */
    fun searchUrl(query: String): String = searchEngine.searchUrl(query)
        ?: if (SearchEngine.isSearchUrl(ownSearchUrl)) {
            SearchEngine.fill(ownSearchUrl, query)
        } else {
            checkNotNull(SearchEngine.DuckDuckGo.searchUrl(query))
        }

    /**
     * These choices as the engine keeps them, in `Libraries/LibWebView/Rust/src/settings/json.rs`.
     *
     * @param userLanguages the codes of the languages that the user reads.
     */
    fun toEngineSettings(userLanguages: Collection<String>): JsonObject = buildJsonObject {
        putJsonObject("searchEngine") {
            if (searchEngine.isKnownToEngine) put("engine", searchEngine.title)
            put("suggestions", showsSearchSuggestions)
        }
        put("contentBlockers", FilterLists.toEngineSettings(protection, userLanguages))
        Permission.entries.forEach { permission ->
            putJsonObject(permission.engineName) { put("policy", if (permission in refusedPermissions) "block" else "ask") }
        }
        putJsonObject("configVariables") { put("privacy.cookies.policy", protection.cookies.ordinal) }
        putJsonObject("backgroundNetworking") {
            put("enabled", true)
            putJsonObject("features") { put("contentBlockerSubscriptionUpdates", true) }
        }
        put("globalPrivacyControl", sendsPrivacySignal)
        putJsonObject("dnsSettings") {
            if (dnsProvider.host == null) {
                put("mode", "system")
                listOf("server", "port", "type", "path").forEach { put(it, JsonNull) }
            } else {
                put("mode", "custom")
                put("type", "https")
                put("server", dnsProvider.host)
                put("port", 443)
                put("path", dnsProvider.path)
                put("dnssec", false)
            }
        }
        putJsonObject("autoplay") { put("policy", if (blocksAutoplay) "block-audio" else "allow-audio-and-video") }
        putJsonObject("content") {
            put("defaultZoomLevelFactor", zoomPercent / 100.0)
            put("enableForceDark", darkensPages)
        }
        putJsonObject("appearance") {
            put("alwaysShowScrollbars", false)
            put("interfaceTheme", theme.name.lowercase())
            put("websiteColorScheme", theme.name.lowercase())
        }
        putJsonObject("tabs") {
            // A process per site rather than per address takes less memory, which a phone has less of.
            put("tabProcesses", "perSite")
            put("keepSpareWebContentProcess", false)
        }
        // The engine has nothing to say to its developers on behalf of someone else's application.
        put("crashReportSending", "never")
        put("firstRunComplete", true)
    }
}

/**
 * The identification of the browser for sites that only make a page for a phone unless told otherwise. It is the one of
 * the engine on Linux.
 */
fun desktopUserAgent(mobileUserAgent: String): String =
    mobileUserAgent.replace(Regex("""\(Linux; Android [^)]*\)"""), "(X11; Linux x86_64)").replace(" Mobile ", " ")
