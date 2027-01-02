// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.logins

import io.github.joynix28.browser.pages.PageAddress

/** How much a page is the site that a login is for. */
enum class SiteMatch { None, SameSite, Exact }

/** Services that give their users a name under their own, so that the sites there have nothing to do with each other. */
private val sharedDomains = setOf(
    "appspot.com", "azurewebsites.net", "blogspot.com", "cloudfront.net", "firebaseapp.com", "fly.dev", "github.io", "gitlab.io",
    "glitch.me", "herokuapp.com", "netlify.app", "notion.site", "onrender.com", "pages.dev", "railway.app", "repl.co",
    "replit.app", "surge.sh", "vercel.app", "web.app", "webflow.io", "wixsite.com", "wordpress.com", "workers.dev",
)

/** Endings with two parts, under which anyone can have a name. */
private val secondLevels = setOf("ac", "asso", "co", "com", "edu", "gob", "gouv", "gov", "net", "nom", "ne", "or", "org")

/**
 * Whether a page of the origin [page] can have a login that was kept for the origin [saved].
 *
 * NB: A password never goes to a page without encryption, unless that is where it is from.
 */
fun matchSites(saved: String, page: String): SiteMatch {
    if (saved == page) return SiteMatch.Exact
    val savedAddress = PageAddress(saved)
    val pageAddress = PageAddress(page)
    val savedHost = savedAddress.host ?: return SiteMatch.None
    val pageHost = pageAddress.host ?: return SiteMatch.None
    if (pageAddress.scheme != "https" || savedAddress.port != pageAddress.port && savedAddress.scheme == "https") return SiteMatch.None
    if (savedHost == pageHost) return SiteMatch.Exact
    return if (siteOf(savedHost) == siteOf(pageHost)) SiteMatch.SameSite else SiteMatch.None
}

/** The part of a host that one owner has, such as "example.co.uk" for "login.example.co.uk". */
internal fun siteOf(host: String): String {
    val labels = host.lowercase().split('.')
    // An address of numbers is not in parts that belong to each other.
    if (labels.size <= 2 || labels.last().all(Char::isDigit) || ':' in host) return host.lowercase()
    val lastTwo = labels.takeLast(2).joinToString(".")
    val hasTwoPartEnding = lastTwo in sharedDomains || (labels.last().length == 2 && labels[labels.size - 2] in secondLevels)
    return labels.takeLast(if (hasTwoPartEnding) 3 else 2).joinToString(".")
}
