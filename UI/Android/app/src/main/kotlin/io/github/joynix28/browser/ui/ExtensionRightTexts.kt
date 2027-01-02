// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.joynix28.browser.R

/** What the engine says that an extension may do, which it only does in English. */
private val rights: Map<String, Int> = mapOf(
    "Websites" to R.string.right_sites,
    "Browser and data" to R.string.right_browser,
    "Other" to R.string.right_other,
    "Not recognized by the browser" to R.string.right_unknown,
    "Read and change the current page when you use it" to R.string.right_active_tab,
    "Schedule tasks" to R.string.right_alarms,
    "Read and change your bookmarks" to R.string.right_bookmarks,
    "See your browser settings" to R.string.right_settings,
    "Clear your browsing data" to R.string.right_browsing_data,
    "Read your clipboard" to R.string.right_clipboard_read,
    "Write to your clipboard" to R.string.right_clipboard_write,
    "Add menu items" to R.string.right_menus,
    "Read and change cookies" to R.string.right_cookies,
    "Block content on websites" to R.string.right_block,
    "See what websites load" to R.string.right_see_loads,
    "See, block, and change what websites load" to R.string.right_change_loads,
    "Look up the addresses of websites" to R.string.right_dns,
    "Download files and manage your downloads" to R.string.right_downloads,
    "Read and change your history" to R.string.right_history,
    "Ask you to sign in to accounts" to R.string.right_identity,
    "Know when you’re away" to R.string.right_idle,
    "Manage your other extensions" to R.string.right_management,
    "Customize the menus of its own pages" to R.string.right_own_menus,
    "Exchange messages with other programs on your computer" to R.string.right_native,
    "Show notifications" to R.string.right_notifications,
    "Change your privacy settings" to R.string.right_privacy,
    "Change how the browser connects to the internet" to R.string.right_proxy,
    "Run scripts on websites" to R.string.right_scripting,
    "Run web searches" to R.string.right_search,
    "See and reopen recently closed tabs" to R.string.right_sessions,
    "Show a side panel" to R.string.right_side_panel,
    "Save its own data" to R.string.right_storage,
    "See your open tabs" to R.string.right_tabs,
    "Change the browser theme" to R.string.right_theme,
    "See your most visited sites" to R.string.right_top_sites,
    "Save unlimited data" to R.string.right_unlimited,
    "Run scripts that aren’t part of it on websites" to R.string.right_user_scripts,
    "See the pages you visit" to R.string.right_navigation,
    "Answer the sign-in prompts of websites" to R.string.right_sign_in,
    "Read and change every website you visit, including what you type" to R.string.right_all_sites,
    "Read and change your local files" to R.string.right_files,
    "Read and change your local files and other pages" to R.string.right_files_and_pages,
    "Read and change some pages on every website" to R.string.right_some_pages,
)

/** The same for what names a site, with what comes before and after the name. The first one that fits counts. */
private class NamedRight(val before: String, val after: String, @param:StringRes val text: Int)

private val namedRights = listOf(
    NamedRight("Read and change pages matching ", "", R.string.right_pages_matching),
    NamedRight("Read and change parts of all ", " sites", R.string.right_parts_of_domain),
    NamedRight("Read and change all ", " sites", R.string.right_domain),
    NamedRight("Read and change parts of ", "", R.string.right_parts_of_site),
    NamedRight("Read and change ", "", R.string.right_site),
)

@Composable
fun textOfRight(line: String): String {
    rights[line]?.let { return stringResource(it) }
    val right = namedRights.find { line.startsWith(it.before) && line.endsWith(it.after) } ?: return line
    return stringResource(right.text, line.removePrefix(right.before).removeSuffix(right.after))
}
