package io.github.joynix28.browser.settings

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.URISyntaxException

/** A kind of thing on pages that the user can be kept from. */
enum class Shield { Ads, Trackers, CookieNotices, Social, Annoyances, DangerousSites }

/** What the user is kept from, in one choice. */
enum class ProtectionLevel(val shields: Set<Shield>) {
    Light(setOf(Shield.Trackers, Shield.DangerousSites)),
    Balanced(setOf(Shield.Ads, Shield.Trackers, Shield.DangerousSites)),
    Strong(Shield.entries.toSet()),
}

/** What pages may use, unless the user does not want them to. Each is turned off by rules of the blocker. */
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

/** What the user is kept from, and what sites may do. */
@Serializable
data class Protection(
    val isOn: Boolean = true,
    val shields: Set<Shield> = ProtectionLevel.Balanced.shields,
    /** The lists that the user turned on or off. The others follow the shields. */
    val lists: Map<String, Boolean> = emptyMap(),
    /** The addresses of lists that the user added. */
    val ownLists: List<String> = emptyList(),
    /** Rules that the user wrote, one per line. */
    val ownRules: String = "",
    /** The sites on which nothing is blocked. */
    val trustedSites: Set<String> = emptySet(),
    val blocked: Set<Technology> = emptySet(),
    /** The sites that may run scripts although others may not, or the other way round. */
    val scriptsOfSites: Map<String, Boolean> = emptyMap(),
    /** The sites that the user opens without encryption although others are not. */
    val unencryptedSites: Set<String> = emptySet(),
    val cookies: CookiePolicy = CookiePolicy.KeptApart,
) {
    val level: ProtectionLevel?
        get() = ProtectionLevel.entries.find { it.shields == shields }

    fun isTrusted(site: String): Boolean = site in trustedSites

    fun withTrusted(site: String, isTrusted: Boolean): Protection =
        copy(trustedSites = if (isTrusted) trustedSites + site else trustedSites - site)

    fun withShield(shield: Shield, isUp: Boolean): Protection =
        copy(shields = if (isUp) shields + shield else shields - shield)

    fun withBlocked(technology: Technology, isBlocked: Boolean): Protection =
        copy(blocked = if (isBlocked) blocked + technology else blocked - technology)

    fun mayRunScripts(site: String): Boolean = scriptsOfSites[site] ?: (Technology.Scripts !in blocked)

    fun withScripts(site: String, mayRun: Boolean): Protection {
        val isAsOthers = mayRun == (Technology.Scripts !in blocked)
        return copy(scriptsOfSites = if (isAsOthers) scriptsOfSites - site else scriptsOfSites + (site to mayRun))
    }

    /** Whether the engine refuses the page at this address because its connection is not encrypted. */
    fun refusesUnencrypted(site: String): Boolean =
        isOn && Technology.UnencryptedPages in blocked && site !in unencryptedSites && site !in trustedSites

    fun withRule(rule: String): Protection {
        val rules = ownRules.lines().filter(String::isNotBlank)
        return if (rule in rules) this else copy(ownRules = (rules + rule).joinToString("\n").take(MAXIMUM_RULES_LENGTH))
    }

    /** The rules that these choices stand for, as the blocker reads them. */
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
        addAll(ownRules.lines().map(String::trim).filter(String::isNotEmpty))
    }.joinToString("\n")

    fun toJson(): String = json.encodeToString(this)

    companion object {
        const val MAXIMUM_RULES_LENGTH = 200_000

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

        /**
         * A rule against one thing that a page shows, whatever comes after the path of its address, or null if the address
         * would say something else as a rule.
         */
        fun ruleAgainst(url: String): String? {
            val address = url.substringBefore('#').substringBefore('?')
            val isWeb = address.startsWith("https://") || address.startsWith("http://")
            return "||${address.substringAfter("://")}^".takeIf { isWeb && address.none { it in "*^|\$, \"" } }
        }

        /** The address of a list as the user typed it, or null if there can be none. Lists decide what pages show, so no one may change them on the way. */
        fun listAddress(text: String): String? {
            val address = text.trim()
            val uri = try {
                URI(address)
            } catch (_: URISyntaxException) {
                return null
            }
            return address.takeIf { uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrEmpty() }
        }
    }
}
