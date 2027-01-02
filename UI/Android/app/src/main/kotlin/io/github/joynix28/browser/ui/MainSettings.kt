// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.app.role.RoleManager
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.joynix28.browser.BuildConfig
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.DnsProvider
import io.github.joynix28.browser.settings.SearchEngine
import io.github.joynix28.browser.updates.Update

/** A place in the settings, and what people may look for to get there. */
private class Place(
    @param:StringRes val title: Int,
    @param:DrawableRes val icon: Int,
    val screen: Screen,
    val tag: String,
    vararg val contents: Int,
)

private val GENERAL = listOf(
    Place(
        R.string.settings_customize, R.drawable.ic_palette, Screen.Settings(SettingsPage.Customize), "customize",
        R.string.customize_water, R.string.customize_theme, R.string.customize_black, R.string.customize_moving, R.string.customize_toolbar,
        R.string.customize_corners, R.string.customize_floating, R.string.customize_whole_address, R.string.customize_gestures, R.string.gesture_reload, R.string.gesture_hide,
        R.string.gesture_tabs, R.string.customize_icon,
    ),
    Place(
        R.string.settings_buttons, R.drawable.ic_buttons, Screen.Settings(SettingsPage.Buttons), "buttons",
        R.string.buttons_size, R.string.labels_names, R.string.home_button, R.string.action_menu,
    ),
    Place(
        R.string.settings_search, R.drawable.ic_search, Screen.Settings(SettingsPage.Search), "search",
        R.string.search_add, R.string.search_private, R.string.search_suggestions,
    ),
    Place(
        R.string.settings_home, R.drawable.ic_home, Screen.Settings(SettingsPage.Home), "home",
        R.string.home_page, R.string.home_page_address, R.string.home_button, R.string.home_greeting, R.string.home_name, R.string.home_clock,
        R.string.home_picture_choose, R.string.home_shortcuts, R.string.home_library_row, R.string.home_last_page,
    ),
    Place(
        R.string.settings_tabs, R.drawable.ic_tab, Screen.Settings(SettingsPage.Tabs), "tabs",
        R.string.tabs_layout, R.string.tabs_lifetime, R.string.tabs_restore,
    ),
    Place(
        R.string.settings_accessibility, R.drawable.ic_accessibility, Screen.Settings(SettingsPage.Accessibility), "accessibility",
        R.string.accessibility_size, R.string.accessibility_buttons, R.string.reading_links, R.string.reading_spaced, R.string.reading_font,
        R.string.reading_still, R.string.accessibility_dark,
    ),
    Place(
        R.string.settings_languages, R.drawable.ic_language, Screen.Settings(SettingsPage.Languages), "languages",
        R.string.languages_browser, R.string.languages_pages,
    ),
)

private val PRIVACY = listOf(
    Place(
        R.string.protection, R.drawable.ic_shield, Screen.Protection, "protection",
        R.string.protection_blockers, R.string.protection_technologies, R.string.protection_connection, R.string.https_only,
    ),
    Place(R.string.extensions, R.drawable.ic_extension, Screen.Extensions, "extensions"),
    Place(
        R.string.dangers, R.drawable.ic_danger, Screen.Settings(SettingsPage.Dangers), "dangers",
        R.string.dangers_warn, R.string.dangers_lists,
    ),
    Place(
        R.string.settings_data, R.drawable.ic_history, Screen.Settings(SettingsPage.Data), "data",
        R.string.data_clear_now, R.string.data_history, R.string.data_on_exit, R.string.sites_kept,
    ),
    Place(
        R.string.settings_sites, R.drawable.ic_sliders, Screen.Settings(SettingsPage.Sites), "sites",
        R.string.permission_camera, R.string.permission_microphone, R.string.permission_location, R.string.permission_notifications,
        R.string.sites_autoplay, R.string.sites_cookies, R.string.sites_popups, R.string.sites_protected, R.string.sites_desktop,
    ),
    Place(R.string.passwords_and_passkeys, R.drawable.ic_key, Screen.Passwords, "passwords"),
    Place(R.string.transfer, R.drawable.ic_transfer, Screen.Transfer, "transfer"),
    Place(
        R.string.settings_private, R.drawable.ic_private, Screen.Settings(SettingsPage.PrivateTabs), "private",
        R.string.lock_kind, R.string.lock_pin, R.string.lock_takes_fingerprint, R.string.tabs_hide_private, R.string.private_notification,
    ),
    Place(R.string.settings_dns, R.drawable.ic_dns, Screen.Settings(SettingsPage.Dns), "dns", R.string.dns_own, R.string.dns_check),
    Place(
        R.string.settings_proxy, R.drawable.ic_proxy, Screen.Settings(SettingsPage.Proxy), "proxy",
        R.string.proxy_own, R.string.proxy_script, R.string.proxy_exceptions,
    ),
)

private val FILES = listOf(
    Place(
        R.string.downloads, R.drawable.ic_download, Screen.Settings(SettingsPage.Downloads), "downloads",
        R.string.downloads_folder, R.string.downloads_removal,
    ),
    Place(R.string.settings_links, R.drawable.ic_open_in_new, Screen.Settings(SettingsPage.Links), "links"),
)

private val ABOUT = listOf(
    Place(R.string.settings_welcome, R.drawable.ic_waves, Screen.Welcome, "welcome"),
    Place(
        R.string.settings_trials, R.drawable.ic_trial, Screen.Settings(SettingsPage.Trials), "trials",
        R.string.trial_painting, R.string.trial_catalogue,
    ),
    Place(R.string.settings_licenses, R.drawable.ic_document, Screen.Settings(SettingsPage.Licenses), "licenses"),
    Place(R.string.settings_log, R.drawable.ic_log, Screen.Settings(SettingsPage.Log), "log"),
)

/** All settings, with a field to find one by its name. */
@Composable
fun MainSettings(settings: BrowserSettings, update: Update?, actions: SettingsActions) {
    val context = LocalContext.current
    val isDefault = rememberIsDefaultBrowser()
    var query by rememberSaveable { mutableStateOf("") }
    val found = if (query.isBlank()) emptyList() else find(query.trim())
    val searchTitle = settings.searchTitle
    val dnsTitle = settings.dnsTitle()
    val linkTitle = stringResource(settings.linkOpening.label)

    fun detailOf(place: Place): String? = when (place.tag) {
        "search" -> searchTitle
        "dns" -> dnsTitle
        "links" -> linkTitle
        else -> null
    }

    fun GroupedList.places(places: List<Place>) = items(places, key = { it.tag }) { place ->
        ChoiceRow(stringResource(place.title), Modifier.testTag("settings_${place.tag}"), place.icon, detailOf(place)) {
            actions.open(place.screen)
        }
    }

    ListPage(stringResource(R.string.settings), actions::goBack, Modifier.testTag("settings")) {
        item("query") { SettingsSearch(query) { query = it } }
        if (query.isNotBlank()) {
            gap()
            items(found) { (place, text) ->
                ChoiceRow(text, icon = place.icon, detail = stringResource(place.title).takeIf { it != text }) { actions.open(place.screen) }
            }
            if (found.isEmpty()) item { EmptyPage(R.drawable.ic_search, stringResource(R.string.settings_nothing), stringResource(R.string.settings_nothing_text)) }
            return@ListPage
        }
        if (update != null) item("update") { UpdateRow(update.title) { actions.open(Screen.Updates) } }
        title(R.string.settings_general)
        places(GENERAL)
        item {
            ChoiceRow(
                stringResource(R.string.settings_default_browser),
                icon = R.drawable.ic_default_browser,
                detail = stringResource(if (isDefault) R.string.is_on else R.string.is_off),
            ) { context.openSettings(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS) }
        }
        title(R.string.settings_privacy)
        places(PRIVACY)
        title(R.string.settings_files)
        places(FILES)
        title(R.string.settings_about)
        item("version") {
            ChoiceRow(
                stringResource(R.string.app_name),
                Modifier.testTag("settings_updates"),
                R.drawable.ic_logo,
                detail = versionTitle(BuildConfig.VERSION_NAME),
            ) { actions.open(Screen.Updates) }
        }
        places(ABOUT)
    }
}

/** The places whose name, or the name of something in them, has all words of a query. */
@Composable
private fun find(query: String): List<Pair<Place, String>> {
    val words = query.split(' ').filter(String::isNotEmpty)
    fun matches(text: String) = words.all { text.contains(it, ignoreCase = true) }
    return (GENERAL + PRIVACY + FILES + ABOUT).flatMap { place ->
        val title = stringResource(place.title)
        val contents = place.contents.map { stringResource(it) }.filter(::matches)
        (if (matches(title)) listOf(title) else emptyList()).plus(contents).distinct().map { place to it }
    }
}

@Composable
private fun SettingsSearch(query: String, onChange: (String) -> Unit) = TextField(
    query,
    onChange,
    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp).testTag("settings_query"),
    placeholder = { Text(stringResource(R.string.settings_find)) },
    leadingIcon = { BrowserIcon(R.drawable.ic_search, null) },
    trailingIcon = if (query.isNotEmpty()) {
        { IconButton({ onChange("") }) { BrowserIcon(R.drawable.ic_close, stringResource(R.string.action_clear)) } }
    } else {
        null
    },
    singleLine = true,
    shape = MaterialTheme.shapes.large,
    colors = TextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
    ),
)

/** The version that is there to have. */
@Composable
private fun UpdateRow(title: String, onOpen: () -> Unit) = ChoiceRow(
    stringResource(R.string.update_available, title),
    Modifier.testTag("settings_update"),
    R.drawable.ic_update,
    trailing = { Text(stringResource(R.string.updates_get), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) },
    onClick = onOpen,
)

private val BrowserSettings.searchTitle: String
    get() = if (searchEngine == SearchEngine.Own) {
        ownSearchEngines.find { it.url == ownSearchUrl }?.title ?: ownSearchUrl
    } else {
        searchEngine.title
    }

@Composable
private fun BrowserSettings.dnsTitle(): String = when (dnsProvider) {
    DnsProvider.System -> stringResource(R.string.dns_system)
    DnsProvider.Own -> dnsServer?.host ?: stringResource(R.string.dns_own)
    else -> dnsProvider.title.orEmpty()
}

/** Whether links of other applications open in this browser. */
@Composable
private fun rememberIsDefaultBrowser(): Boolean {
    val context = LocalContext.current
    var isDefault by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        isDefault = context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_BROWSER)
        onPauseOrDispose {}
    }
    return isDefault
}

