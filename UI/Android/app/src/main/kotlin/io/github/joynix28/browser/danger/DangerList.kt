// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.danger

/** A list of addresses that set traps, which others keep up to date and anyone may use. */
enum class DangerList(val title: String, val url: String, val page: String, val license: String) {
    /** Sites that take the place of a bank, a shop or a service to get at passwords. */
    Phishing(
        "Phishing.Database",
        "https://phish.co.za/latest/phishing-domains-ACTIVE.txt",
        "https://github.com/Phishing-Database/Phishing.Database",
        "MIT",
    ),

    /** Sites that hand out harmful files. */
    Malware(
        "URLhaus Filter",
        "https://malware-filter.gitlab.io/malware-filter/urlhaus-filter-domains-online.txt",
        "https://gitlab.com/malware-filter/urlhaus-filter",
        "CC0-1.0, MIT",
    ),
    ;

    companion object {
        private val host = Regex("""[a-z0-9][a-z0-9._-]{0,252}""")

        /**
         * Hosts that many people share, where one of them setting a trap is no reason to warn of all. Lists have some of these by
         * mistake.
         */
        private val sharedHosts = setOf(
            "google.com", "www.google.com", "sites.google.com", "docs.google.com", "drive.google.com", "forms.gle", "script.google.com",
            "accounts.google.com", "storage.googleapis.com", "firebasestorage.googleapis.com", "youtube.com", "www.youtube.com", "blogspot.com",
            "web.app", "firebaseapp.com", "github.com", "github.io", "raw.githubusercontent.com", "gitlab.com", "gitlab.io", "pages.dev",
            "workers.dev", "r2.dev", "vercel.app", "netlify.app", "herokuapp.com", "onrender.com", "azurewebsites.net", "windows.net",
            "cloudfront.net", "amazonaws.com", "s3.amazonaws.com", "myshopify.com", "wordpress.com", "wixsite.com", "weebly.com",
            "webflow.io", "notion.site", "notion.so", "canva.com", "www.canva.com", "linktr.ee", "medium.com", "reddit.com", "www.reddit.com",
            "facebook.com", "www.facebook.com", "instagram.com", "www.instagram.com", "x.com", "twitter.com", "t.co", "t.me", "telegram.me",
            "discord.com", "discord.gg", "cdn.discordapp.com", "media.discordapp.net", "whatsapp.com", "wa.me", "linkedin.com", "www.linkedin.com",
            "microsoft.com", "www.microsoft.com", "office.com", "forms.office.com", "sharepoint.com", "onedrive.live.com", "1drv.ms",
            "dropbox.com", "www.dropbox.com", "dl.dropboxusercontent.com", "mega.nz", "mediafire.com", "www.mediafire.com", "archive.org",
            "apple.com", "www.apple.com", "icloud.com", "www.icloud.com", "paypal.com", "www.paypal.com", "amazon.com", "www.amazon.com",
            "bit.ly", "tinyurl.com", "is.gd", "goo.gl", "qrco.de", "wikipedia.org", "duckduckgo.com", "bing.com", "www.bing.com", "qwant.com",
        )

        /** The hosts in the lines of a list, without remarks and whatever else is no host. */
        internal fun hostsIn(lines: Sequence<String>): Sequence<String> =
            lines.map { it.trim().lowercase() }.filter { it.matches(host) && '.' in it && it !in sharedHosts }
    }
}
