// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.settings

import io.github.joynix28.browser.BuildConfig
import io.github.joynix28.browser.engine.Permission
import io.github.joynix28.browser.privacy.PrivateLockSettings
import io.github.joynix28.browser.reader.ReaderLook
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

enum class Theme { System, Light, Dark }

/** Whether a link may open another application, such as one of a video site. */
enum class LinkOpening { Always, Ask, Never }

/** What may play on a page before the user asks for it. */
enum class Autoplay(val engineName: String) {
    Allow("allow-audio-and-video"),
    BlockSound("block-audio"),
    Block("block-audio-and-video"),
}

/** How long a tab that nobody looks at stays open. */
enum class TabLifetime(val days: Int?) { Forever(null), Day(1), Week(7), Month(30) }

/** How long the browser remembers where the user was. */
enum class HistoryLifetime(val days: Int?) { Forever(null), Year(365), Quarter(90), Month(30), Week(7), Day(1), Nothing(0) }

/** What the browser keeps of where the user was. */
enum class ClearableData { History, SiteData, CachedFiles, ClosedTabs, DownloadList }

/** What becomes of the file when the user takes a download off the list. */
enum class DownloadRemoval { Ask, DeleteFile, KeepFile }

/** A search engine that the user added. */
@Serializable
data class OwnSearchEngine(val title: String, val url: String)

/** What the browser tells sites that it is. */
enum class SiteIdentity {
    /** Itself, apart from the sites that are known to turn it away, see `WebCompat.json`. */
    Own,

    /** Itself and Firefox, to all sites. */
    Compatible,
}

/** What makes the pictures of pages. */
enum class Painting {
    Processor,

    /** The graphics chip, until the user says whether the pictures get to the screen. */
    Trying,

    /** The graphics chip, which has pages follow the finger more closely. */
    Graphics,
}

/** The number of the tour of the browser, which goes up when there is a new one. */
const val WELCOME_VERSION = 2

/** The choices of the user. */
data class BrowserSettings(
    val theme: Theme = Theme.System,
    val look: Look = Look(),
    val searchEngine: SearchEngine = SearchEngine.DuckDuckGo,
    /** The address of a search engine of the user's own, with `%s` where the query goes. */
    val ownSearchUrl: String = "",
    /** The search engines that the user added. */
    val ownSearchEngines: List<OwnSearchEngine> = emptyList(),
    /** What private tabs search with, if not with the same. */
    val privateSearchEngine: SearchEngine? = null,
    val showsSearchSuggestions: Boolean = false,
    val protection: Protection = Protection(),
    /** What sites do not even get to ask for. */
    val refusedPermissions: Set<Permission> = emptySet(),
    val linkOpening: LinkOpening = LinkOpening.Ask,
    /** What the browser forgets each time that it is closed. */
    val clearedOnExit: Set<ClearableData> = emptySet(),
    /** The sites whose data stays when that of the others goes. */
    val keptSites: Set<String> = emptySet(),
    val historyLifetime: HistoryLifetime = HistoryLifetime.Forever,
    /** Whether the browser refuses sites and files that lists warn of. */
    val warnsOfDangers: Boolean = true,
    val readingHelp: Set<ReadingHelp> = emptySet(),
    val sendsPrivacySignal: Boolean = true,
    val identity: SiteIdentity = SiteIdentity.Own,
    val prefersHttps: Boolean = true,
    val dnsProvider: DnsProvider = DnsProvider.System,
    /** The address of a resolver of the user's own, for [DnsProvider.Own]. */
    val ownDnsUrl: String = "",
    /** Whether films and series that are protected against copies may play. */
    val playsProtectedContent: Boolean = true,
    val blocksPopUps: Boolean = true,
    val autoplay: Autoplay = Autoplay.BlockSound,
    val zoomPercent: Int = 100,
    val darkensPages: Boolean = false,
    val requestsDesktopSites: Boolean = false,
    val restoresTabs: Boolean = true,
    val tabLifetime: TabLifetime = TabLifetime.Forever,
    /** The folder that downloads go to, or nothing for that of the device. */
    val downloadFolder: String = "",
    val downloadRemoval: DownloadRemoval = DownloadRemoval.Ask,
    /** Whether a PDF is shown as soon as it is downloaded. */
    val opensPdfs: Boolean = true,
    /** Whether another application takes care of downloads. */
    val downloadsElsewhere: Boolean = false,
    /** The languages that the user reads pages in, the preferred one first, or nothing for those of the device. */
    val pageLanguages: List<String> = emptyList(),
    val reader: ReaderLook = ReaderLook(),
    val savesPasswords: Boolean = true,
    val fillsPasswords: Boolean = true,
    /** The origins of which the user does not want the browser to keep the password. */
    val sitesWithoutPasswords: Set<String> = emptySet(),
    val hidesPrivateTabsInRecents: Boolean = true,
    /** Whether the browser looks for later versions of itself once a day. */
    val looksForUpdates: Boolean = true,
    /** Whether versions that are still being tried out count as well. */
    val getsBetas: Boolean = BuildConfig.IS_BETA,
    /** The last tour of the browser that the user took. One that is new is shown once more. */
    val seenWelcome: Int = 0,
    val painting: Painting = Painting.Processor,
    val proxy: ProxySettings = ProxySettings(),
    /** Whether the extensions that others made for Firefox can be found in the browser. */
    val hasExtensionCatalogue: Boolean = false,
    val privateLock: PrivateLockSettings = PrivateLockSettings(),
    /** What is kept of the code for private tabs, see [PinVault]. */
    val privatePin: String? = null,
) {
    val hasSeenWelcome: Boolean get() = seenWelcome >= WELCOME_VERSION

    /** Who looks up the addresses of sites, other than the device itself. */
    val dnsServer: DnsServer?
        get() = if (dnsProvider == DnsProvider.Own) DnsServer.parse(ownDnsUrl) else dnsProvider.server

    /** The address of what there is on the web for a query. */
    fun searchUrl(query: String, isPrivate: Boolean = false): String = privateSearchEngine?.takeIf { isPrivate }?.searchUrl(query)
        ?: searchEngine.searchUrl(query)
        ?: if (SearchEngine.isSearchUrl(ownSearchUrl)) {
            SearchEngine.fill(ownSearchUrl, query)
        } else {
            checkNotNull(SearchEngine.DuckDuckGo.searchUrl(query))
        }

    /**
     * These choices as the engine keeps them, in `Libraries/LibWebView/Rust/src/settings/json.rs`.
     *
     * @param dangerRules what [io.github.joynix28.browser.danger.Dangers] has to say.
     */
    fun toEngineSettings(dangerRules: List<String> = emptyList()): JsonObject = buildJsonObject {
        putJsonObject("searchEngine") {
            if (searchEngine.isKnownToEngine) put("engine", searchEngine.title)
            put("suggestions", showsSearchSuggestions)
        }
        // NB: Ads and trackers are up to the extensions. In the place of a blocker, the engine has rules for what sites may do.
        putJsonObject("contentBlockers") {
            val rules = (protection.rules() + readingHelp.map { "${it.switch} on" } + dangerRules).joinToString("\n")
            put("enabled", rules.isNotEmpty())
            put("customFilters", rules)
        }
        Permission.entries.forEach { permission ->
            putJsonObject(permission.engineName) { put("policy", if (permission in refusedPermissions) "block" else "ask") }
        }
        putJsonObject("configVariables") { put("privacy.cookies.policy", protection.cookies.ordinal) }
        putJsonObject("backgroundNetworking") {
            put("enabled", true)
            putJsonObject("features") { put("contentBlockerSubscriptionUpdates", false) }
        }
        put("globalPrivacyControl", sendsPrivacySignal)
        putJsonObject("dnsSettings") {
            val dnsServer = dnsServer
            if (dnsServer == null) {
                put("mode", "system")
                listOf("server", "port", "type", "path").forEach { put(it, JsonNull) }
            } else {
                put("mode", "custom")
                put("type", "https")
                put("server", dnsServer.host)
                put("port", dnsServer.port)
                put("path", dnsServer.path)
                put("dnssec", false)
            }
        }
        putJsonObject("autoplay") { put("policy", autoplay.engineName) }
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

/** What the browser says that it is to a site that is to send its page for computers. */
fun desktopUserAgent(mobileUserAgent: String): String = mobileUserAgent
    .replace(Regex("""\(Android [^;]*; Mobile"""), "(X11; Linux x86_64")
    // NB: On computers, Firefox gives the same date in all of its versions.
    .replace(Regex("""Gecko/\S+"""), "Gecko/20100101")
