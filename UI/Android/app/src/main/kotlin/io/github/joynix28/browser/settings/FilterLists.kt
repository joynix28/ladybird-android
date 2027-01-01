package io.github.joynix28.browser.settings

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * A list of what the engine does not load or show. People on the web keep it up to date.
 *
 * @param url where the list is, unless the engine knows it by its name, in
 *     `Libraries/LibWebView/Rust/src/settings/content_blocker_lists.rs`.
 * @param isRecommended whether the list is in use along with its shield, unless the user decides otherwise.
 * @param languages the codes of the languages whose sites the list is about, if it is not about all sites.
 */
class FilterList(
    val identifier: String,
    val title: String,
    val shield: Shield,
    val url: String? = null,
    val isRecommended: Boolean = true,
    val languages: Set<String> = emptySet(),
) {
    fun isUsed(protection: Protection, userLanguages: Collection<String>): Boolean = protection.lists[identifier]
        ?: (shield in protection.shields && isRecommended && (languages.isEmpty() || languages.any(userLanguages::contains)))
}

/**
 * The lists that there are to choose from. The engine downloads the ones that are in use by itself, and again every day.
 *
 * The lists of uBlock Origin and those that it turns on are among them, so that pages look the same as with it.
 */
object FilterLists {
    private const val UBLOCK_ORIGIN = "https://ublockorigin.github.io/uAssetsCDN/filters"
    private const val EASYLIST = "https://ublockorigin.github.io/uAssetsCDN/thirdparties"
    private const val ADGUARD = "https://filters.adtidy.org/extension/ublock/filters"
    private const val MALWARE_FILTER = "https://malware-filter.gitlab.io"

    private fun language(identifier: String, title: String, vararg languages: String) =
        FilterList(identifier, title, Shield.Ads, languages = languages.toSet())

    val all: List<FilterList> = listOf(
        FilterList("easyList", "EasyList", Shield.Ads),
        FilterList("ublock-filters", "uBlock filters", Shield.Ads, "$UBLOCK_ORIGIN/filters.min.txt"),
        FilterList("ublock-quick-fixes", "uBlock filters – Quick fixes", Shield.Ads, "$UBLOCK_ORIGIN/quick-fixes.min.txt"),
        FilterList("ublock-unbreak", "uBlock filters – Unbreak", Shield.Ads, "$UBLOCK_ORIGIN/unbreak.min.txt"),
        FilterList("adguard-mobile", "AdGuard – Mobile Ads", Shield.Ads, "$ADGUARD/11.txt"),
        FilterList("adblockWarningRemoval", "Adblock Warning Removal List", Shield.Ads),
        FilterList("adguard-generic", "AdGuard – Ads", Shield.Ads, "$ADGUARD/2_without_easylist.txt", isRecommended = false),
        language("listeFR", "Liste FR", "fr"),
        language("listeAR", "Liste AR", "ar"),
        language("abpindo", "ABPindo", "id", "ms"),
        language("abpvn", "ABPVN List", "vi"),
        language("bulgarianList", "Bulgarian list", "bg"),
        language("nordicFilters", "Dandelion Sprout's Nordic Filters", "da", "fi", "nb", "sv"),
        language("easyListChina", "EasyList China", "zh"),
        language("easyListCzechAndSlovak", "EasyList Czech and Slovak", "cs", "sk"),
        language("easyListDutch", "EasyList Dutch", "nl"),
        language("easyListGermany", "EasyList Germany", "de"),
        language("easyListHebrew", "EasyList Hebrew", "he"),
        language("easyListItaly", "EasyList Italy", "it"),
        language("easyListLithuania", "EasyList Lithuania", "lt"),
        language("easyListPolish", "EasyList Polish", "pl"),
        language("easyListPortuguese", "EasyList Portuguese", "pt"),
        language("easyListSpanish", "EasyList Spanish", "es"),
        language("indianList", "IndianList", "hi"),
        language("koreanList", "KoreanList", "ko"),
        language("latvianList", "Latvian List", "lv"),
        language("roList", "ROList", "ro"),
        language("ruAdList", "RU AdList", "ru", "uk"),

        FilterList("easyPrivacy", "EasyPrivacy", Shield.Trackers),
        FilterList("ublock-privacy", "uBlock filters – Privacy", Shield.Trackers, "$UBLOCK_ORIGIN/privacy.min.txt"),
        FilterList(
            "url-tracking",
            "AdGuard/uBO – URL Tracking Protection",
            Shield.Trackers,
            "$UBLOCK_ORIGIN/privacy-removeparam.txt",
        ),
        FilterList(
            "block-lan",
            "Block Outsider Intrusion into LAN",
            Shield.Trackers,
            "$UBLOCK_ORIGIN/lan-block.txt",
            isRecommended = false,
        ),

        FilterList("easyListCookie", "EasyList – Cookie Notices", Shield.CookieNotices),
        FilterList("ublock-cookies", "uBlock filters – Cookie Notices", Shield.CookieNotices, "$UBLOCK_ORIGIN/annoyances-cookies.txt"),
        FilterList("adguard-cookies", "AdGuard – Cookie Notices", Shield.CookieNotices, "$ADGUARD/18.txt", isRecommended = false),

        FilterList("fanboySocial", "EasyList – Social Widgets", Shield.Social),
        FilterList("adguard-social", "AdGuard – Social Widgets", Shield.Social, "$ADGUARD/4.txt", isRecommended = false),
        FilterList(
            "anti-facebook",
            "Fanboy – Anti-Facebook",
            Shield.Social,
            "https://secure.fanboy.co.nz/fanboy-antifacebook.txt",
            isRecommended = false,
        ),

        FilterList("ublock-annoyances", "uBlock filters – Annoyances", Shield.Annoyances, "$UBLOCK_ORIGIN/annoyances.min.txt"),
        FilterList("easylist-annoyances", "EasyList – Other Annoyances", Shield.Annoyances, "$EASYLIST/easylist-annoyances.txt"),
        FilterList("easylist-newsletters", "EasyList – Newsletter Notices", Shield.Annoyances, "$EASYLIST/easylist-newsletters.txt"),
        FilterList("easylist-notifications", "EasyList – Notifications", Shield.Annoyances, "$EASYLIST/easylist-notifications.txt"),
        FilterList("adguard-app-banners", "AdGuard – Mobile App Banners", Shield.Annoyances, "$ADGUARD/20.txt"),
        FilterList("adguard-popups", "AdGuard – Popup Overlays", Shield.Annoyances, "$ADGUARD/19.txt", isRecommended = false),
        FilterList("easylist-chat", "EasyList – Chat Widgets", Shield.Annoyances, "$EASYLIST/easylist-chat.txt", isRecommended = false),
        FilterList("easylist-ai", "EasyList – AI Widgets", Shield.Annoyances, "$EASYLIST/easylist-ai.txt", isRecommended = false),

        FilterList("ublock-badware", "uBlock filters – Badware risks", Shield.DangerousSites, "$UBLOCK_ORIGIN/badware.min.txt"),
        FilterList(
            "malware",
            "Online Malicious URL Blocklist",
            Shield.DangerousSites,
            "$MALWARE_FILTER/urlhaus-filter/urlhaus-filter-agh-online.txt",
        ),
        FilterList("phishing", "Phishing URL Blocklist", Shield.DangerousSites, "$MALWARE_FILTER/phishing-filter/phishing-filter-agh.txt"),
    )

    /** What the engine is to block, for someone who reads the languages with these codes. */
    fun toEngineSettings(protection: Protection, userLanguages: Collection<String>): JsonObject = buildJsonObject {
        val rules = protection.rules()
        val used = all.filter { protection.isOn && it.isUsed(protection, userLanguages) }.toSet()
        put("enabled", protection.isOn && (used.isNotEmpty() || protection.ownLists.isNotEmpty() || rules.isNotEmpty()))
        putJsonObject("builtInLists") {
            all.filter { it.url == null }.forEach { put(it.identifier, it in used) }
        }
        putJsonArray("customSubscriptions") {
            fun add(identifier: String, url: String, isEnabled: Boolean) = addJsonObject {
                put("identifier", identifier)
                put("url", url)
                put("enabled", isEnabled)
            }
            all.forEach { list -> list.url?.let { add(list.identifier, it, list in used) } }
            protection.ownLists.forEach { url -> add("own-${url.hashCode().toUInt().toString(16)}", url, protection.isOn) }
        }
        putJsonArray("disabledSites") { protection.trustedSites.forEach(::add) }
        put("customFilters", rules)
    }
}
