package io.github.joynix28.browser.settings

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * The lists of what the engine does not load. It downloads the ones that are in use by itself, and again every day.
 *
 * The lists of uBlock Origin and those that it turns on are among them, so that pages look the same as with it.
 */
object FilterLists {
    private class Subscription(val identifier: String, val url: String)

    private const val UBLOCK_ORIGIN = "https://ublockorigin.github.io/uAssetsCDN/filters"

    /** The lists that the engine knows by a name, in `Libraries/LibWebView/Rust/src/settings/content_blocker_lists.rs`. */
    private val advertising = listOf("easyList", "easyPrivacy")

    /** Lists for the sites of a language, by its code. */
    private val languages = mapOf(
        "ar" to "listeAR",
        "bg" to "bulgarianList",
        "cs" to "easyListCzechAndSlovak",
        "da" to "nordicFilters",
        "de" to "easyListGermany",
        "es" to "easyListSpanish",
        "fi" to "nordicFilters",
        "fr" to "listeFR",
        "he" to "easyListHebrew",
        "hi" to "indianList",
        "id" to "abpindo",
        "it" to "easyListItaly",
        "ko" to "koreanList",
        "lt" to "easyListLithuania",
        "lv" to "latvianList",
        "ms" to "abpindo",
        "nb" to "nordicFilters",
        "nl" to "easyListDutch",
        "pl" to "easyListPolish",
        "pt" to "easyListPortuguese",
        "ro" to "roList",
        "ru" to "ruAdList",
        "sk" to "easyListCzechAndSlovak",
        "sv" to "nordicFilters",
        "uk" to "ruAdList",
        "vi" to "abpvn",
        "zh" to "easyListChina",
    )

    private const val COOKIE_NOTICES = "easyListCookie"

    private val ublockOrigin = listOf(
        Subscription("ublock-filters", "$UBLOCK_ORIGIN/filters.min.txt"),
        Subscription("ublock-privacy", "$UBLOCK_ORIGIN/privacy.min.txt"),
        Subscription("ublock-quick-fixes", "$UBLOCK_ORIGIN/quick-fixes.min.txt"),
        Subscription("ublock-unbreak", "$UBLOCK_ORIGIN/unbreak.min.txt"),
    )

    /** Sites that spread malware, steal passwords or mislead. */
    private val dangerousSites = listOf(
        Subscription("ublock-badware", "$UBLOCK_ORIGIN/badware.min.txt"),
        Subscription("malware", "https://malware-filter.gitlab.io/malware-filter/urlhaus-filter-online.txt"),
        Subscription("phishing", "https://malware-filter.gitlab.io/malware-filter/phishing-filter.txt"),
    )

    /** What the engine is to block, for someone who reads the languages with these codes. */
    fun toEngineSettings(settings: BrowserSettings, userLanguages: Collection<String>): JsonObject = buildJsonObject {
        put("enabled", settings.blocksTrackers || settings.blocksDangerousSites || settings.hidesCookieNotices)
        putJsonObject("builtInLists") {
            advertising.forEach { put(it, settings.blocksTrackers) }
            val used = languages.filterKeys(userLanguages::contains).values
            languages.values.toSet().forEach { put(it, settings.blocksTrackers && it in used) }
            put(COOKIE_NOTICES, settings.hidesCookieNotices)
        }
        putJsonArray("customSubscriptions") {
            fun add(subscriptions: List<Subscription>, isEnabled: Boolean) = subscriptions.forEach { subscription ->
                addJsonObject {
                    put("identifier", subscription.identifier)
                    put("url", subscription.url)
                    put("enabled", isEnabled)
                }
            }
            add(ublockOrigin, settings.blocksTrackers)
            add(dangerousSites, settings.blocksDangerousSites)
        }
    }
}
