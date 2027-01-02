package io.github.joynix28.browser.ui

import android.app.role.RoleManager
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.joynix28.browser.BuildConfig
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.DnsProvider
import io.github.joynix28.browser.settings.SearchEngine
import io.github.joynix28.browser.settings.Tone
import io.github.joynix28.browser.ui.theme.LocalWater
import io.github.joynix28.browser.ui.water.WaterSurface
import io.github.joynix28.browser.ui.water.rememberWaterState
import io.github.joynix28.browser.ui.water.ripplesIn
import io.github.joynix28.browser.updates.Update

/** A place in the settings, and what people may look for to get there. */
private class Place(
    @param:StringRes val title: Int,
    @param:DrawableRes val icon: Int,
    val tone: Tone,
    val screen: Screen,
    val tag: String,
    vararg val contents: Int,
)

private val GENERAL = listOf(
    Place(
        R.string.settings_customize, R.drawable.ic_brush, Tone.Lagoon, Screen.Settings(SettingsPage.Customize), "customize",
        R.string.customize_water, R.string.customize_theme, R.string.customize_black, R.string.customize_moving, R.string.customize_toolbar,
        R.string.customize_shortcut, R.string.customize_whole_address, R.string.customize_gestures, R.string.gesture_reload, R.string.gesture_hide,
        R.string.gesture_tabs, R.string.customize_icon,
    ),
    Place(
        R.string.settings_search, R.drawable.ic_search, Tone.Sea, Screen.Settings(SettingsPage.Search), "search",
        R.string.search_add, R.string.search_private, R.string.search_suggestions,
    ),
    Place(
        R.string.settings_home, R.drawable.ic_home, Tone.Coral, Screen.Settings(SettingsPage.Home), "home",
        R.string.home_greeting, R.string.home_shortcuts, R.string.home_clock, R.string.home_picture, R.string.home_button,
    ),
    Place(
        R.string.settings_tabs, R.drawable.ic_tab, Tone.Violet, Screen.Settings(SettingsPage.Tabs), "tabs",
        R.string.tabs_layout, R.string.tabs_lifetime, R.string.tabs_restore, R.string.tabs_hide_private,
    ),
    Place(
        R.string.settings_accessibility, R.drawable.ic_accessibility, Tone.Kelp, Screen.Settings(SettingsPage.Accessibility), "accessibility",
        R.string.accessibility_size, R.string.accessibility_buttons,
    ),
    Place(
        R.string.settings_languages, R.drawable.ic_language, Tone.Sand, Screen.Settings(SettingsPage.Languages), "languages",
        R.string.languages_browser, R.string.languages_pages,
    ),
)

private val PRIVACY = listOf(
    Place(
        R.string.protection, R.drawable.ic_shield, Tone.Kelp, Screen.Protection, "protection",
        R.string.protection_blockers, R.string.protection_technologies, R.string.protection_connection,
    ),
    Place(R.string.extensions, R.drawable.ic_extension, Tone.Violet, Screen.Extensions, "extensions"),
    Place(
        R.string.settings_sites, R.drawable.ic_sliders, Tone.Sea, Screen.Settings(SettingsPage.Sites), "sites",
        R.string.permission_camera, R.string.permission_microphone, R.string.permission_location, R.string.permission_notifications,
        R.string.sites_autoplay, R.string.sites_cookies, R.string.sites_popups, R.string.sites_protected, R.string.sites_desktop,
    ),
    Place(R.string.passwords, R.drawable.ic_key, Tone.Coral, Screen.Passwords, "passwords"),
    Place(R.string.settings_dns, R.drawable.ic_dns, Tone.Lagoon, Screen.Settings(SettingsPage.Dns), "dns", R.string.dns_own, R.string.dns_check),
)

private val FILES = listOf(
    Place(
        R.string.downloads, R.drawable.ic_download, Tone.Sea, Screen.Settings(SettingsPage.Downloads), "downloads",
        R.string.downloads_folder, R.string.downloads_removal,
    ),
    Place(R.string.settings_links, R.drawable.ic_open_in_new, Tone.Sand, Screen.Settings(SettingsPage.Links), "links"),
)

private val ABOUT = listOf(
    Place(R.string.settings_welcome, R.drawable.ic_waves, Tone.Lagoon, Screen.Welcome, "welcome"),
    Place(R.string.settings_licenses, R.drawable.ic_document, Tone.Sand, Screen.Settings(SettingsPage.Licenses), "licenses"),
    Place(R.string.settings_log, R.drawable.ic_log, Tone.Coral, Screen.Settings(SettingsPage.Log), "log"),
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
        ChoiceRow(stringResource(place.title), Modifier.testTag("settings_${place.tag}"), place.icon, place.tone, detailOf(place)) {
            actions.open(place.screen)
        }
    }

    ListPage(stringResource(R.string.settings), actions::goBack, Modifier.testTag("settings")) {
        free("query") { SettingsSearch(query) { query = it } }
        if (query.isNotBlank()) {
            gap()
            items(found) { (place, text) ->
                ChoiceRow(text, icon = place.icon, tone = place.tone, detail = stringResource(place.title).takeIf { it != text }) { actions.open(place.screen) }
            }
            if (found.isEmpty()) free { EmptyPage(R.drawable.ic_search, stringResource(R.string.settings_nothing), stringResource(R.string.settings_nothing_text)) }
            return@ListPage
        }
        gap()
        free("browser") { AboutCard(update) { actions.open(Screen.Updates) } }
        title(R.string.settings_general)
        places(GENERAL)
        item {
            ChoiceRow(
                stringResource(R.string.settings_default_browser),
                icon = R.drawable.ic_globe,
                tone = Tone.Lagoon,
                detail = stringResource(if (isDefault) R.string.is_on else R.string.is_off),
            ) { context.openSettings(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS) }
        }
        title(R.string.settings_privacy)
        places(PRIVACY)
        title(R.string.settings_files)
        places(FILES)
        title(R.string.settings_about)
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
    Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("settings_query"),
    placeholder = { Text(stringResource(R.string.settings_find)) },
    leadingIcon = { BrowserIcon(R.drawable.ic_search, null) },
    trailingIcon = if (query.isNotEmpty()) {
        { IconButton({ onChange("") }) { BrowserIcon(R.drawable.ic_close, stringResource(R.string.action_clear)) } }
    } else {
        null
    },
    singleLine = true,
    shape = CircleShape,
    colors = TextFieldDefaults.colors(
        focusedContainerColor = cardColor,
        unfocusedContainerColor = cardColor,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
    ),
)

/** The browser itself: its version, and the one that is there to have. */
@Composable
private fun AboutCard(update: Update?, onOpen: () -> Unit) {
    val water = rememberWaterState()
    val isUpdate = update != null
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(132.dp).clip(MaterialTheme.shapes.extraLarge).ripplesIn(water)
            .clickable(onClick = onOpen).testTag("settings_updates"),
    ) {
        WaterSurface(Modifier.matchParentSize(), water)
        Row(
            Modifier.fillMaxSize().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(painterResource(R.drawable.ic_logo), null, Modifier.size(52.dp), Color.White)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.app_name), color = Color.White, style = MaterialTheme.typography.headlineMediumEmphasized)
                Text(
                    if (update != null) update.title else BuildConfig.VERSION_NAME,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLargeEmphasized,
                )
            }
            Text(
                stringResource(if (isUpdate) R.string.updates_get else R.string.updates),
                Modifier.background(Color.White, CircleShape).padding(horizontal = 16.dp, vertical = 10.dp),
                color = LocalWater.current.deep,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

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

