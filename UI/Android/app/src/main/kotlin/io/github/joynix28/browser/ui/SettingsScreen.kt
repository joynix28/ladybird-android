// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.LocaleList
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.Permission
import io.github.joynix28.browser.settings.Autoplay
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.ButtonSize
import io.github.joynix28.browser.settings.CookiePolicy
import io.github.joynix28.browser.settings.DownloadRemoval
import io.github.joynix28.browser.settings.LinkOpening
import io.github.joynix28.browser.settings.OwnSearchEngine
import io.github.joynix28.browser.settings.ReadingHelp
import io.github.joynix28.browser.settings.SearchEngine
import io.github.joynix28.browser.settings.SettingsRepository
import io.github.joynix28.browser.settings.TabLifetime
import io.github.joynix28.browser.settings.TabsLayout
import kotlinx.coroutines.launch
import java.net.URI
import java.util.Locale
import kotlin.math.roundToInt

/** Where the settings lead to. */
interface SettingsActions {
    fun open(screen: Screen)

    fun openUrl(url: String)

    fun change(change: (BrowserSettings) -> BrowserSettings)

    fun goBack()

    /** Goes back to the page. */
    fun leave()
}

/** One part of the settings. */
@Composable
fun SettingsScreen(browser: Browser, settings: BrowserSettings, page: SettingsPage, actions: SettingsActions) = when (page) {
    SettingsPage.Main -> {
        val update by browser.updater.state.collectAsStateWithLifecycle()
        MainSettings(settings, update.offered, actions)
    }
    SettingsPage.Search -> SearchSettings(settings, actions)
    SettingsPage.Tabs -> TabSettings(settings, actions)
    SettingsPage.Home -> HomeSettings(browser, settings, actions)
    SettingsPage.Customize -> CustomizeScreen(settings, actions)
    SettingsPage.Buttons -> ButtonSettings(settings, actions)
    SettingsPage.Accessibility -> AccessibilitySettings(settings, actions)
    SettingsPage.Languages -> LanguageSettings(settings, actions)
    SettingsPage.Sites -> SiteSettings(settings, actions)
    SettingsPage.Data -> DataSettings(settings, actions, browser::clearNow)
    SettingsPage.Dangers -> DangerSettings(settings, browser.dangers.state.collectAsStateWithLifecycle().value, actions)
    SettingsPage.Dns -> DnsSettings(settings, actions)
    SettingsPage.Proxy -> ProxyScreen(settings, actions)
    SettingsPage.PrivateTabs -> PrivateTabSettings(settings, actions)
    SettingsPage.Trials -> TrialSettings(settings, actions)
    SettingsPage.Downloads -> DownloadSettings(settings, actions)
    SettingsPage.Links -> LinkSettings(settings, actions)
    SettingsPage.Log -> LogScreen(browser, actions::goBack)
    SettingsPage.Licenses -> LicensesScreen(actions::openUrl, actions::goBack)
}

internal fun Context.openSettings(action: String, build: Intent.() -> Unit = {}) {
    try {
        startActivity(Intent(action).apply(build))
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}

// --- Search

@Composable
private fun SearchSettings(settings: BrowserSettings, actions: SettingsActions) {
    var isAdding by rememberSaveable { mutableStateOf(false) }
    ListPage(stringResource(R.string.settings_search), actions::goBack) {
        title(R.string.search_regular)
        items(SearchEngine.entries.filter { it != SearchEngine.Own }, key = { "regular-${it.name}" }) { engine ->
            EngineRow(engine, settings.searchEngine == engine, "engine_${engine.name}") {
                actions.change { it.copy(searchEngine = engine) }
            }
        }
        items(settings.ownSearchEngines, key = { "own-${it.url}" }) { engine ->
            RadioRow(
                title = engine.title,
                isSelected = settings.searchEngine == SearchEngine.Own && settings.ownSearchUrl == engine.url,
                onSelect = { actions.change { it.copy(searchEngine = SearchEngine.Own, ownSearchUrl = engine.url) } },
                detail = URI(engine.url.replace("%s", "")).host,
                leading = { BrowserIcon(R.drawable.ic_search, null) },
                trailing = {
                    IconButton({
                        actions.change { current ->
                            val isInUse = current.searchEngine == SearchEngine.Own && current.ownSearchUrl == engine.url
                            current.copy(
                                ownSearchEngines = current.ownSearchEngines - engine,
                                searchEngine = if (isInUse) SearchEngine.DuckDuckGo else current.searchEngine,
                            )
                        }
                    }) { BrowserIcon(R.drawable.ic_delete, stringResource(R.string.action_delete)) }
                },
            )
        }
        item {
            ChoiceRow(stringResource(R.string.search_add), Modifier.testTag("engine_add"), R.drawable.ic_add) { isAdding = true }
        }
        title(R.string.search_private)
        item {
            RadioRow(stringResource(R.string.search_private_same), settings.privateSearchEngine == null, {
                actions.change { it.copy(privateSearchEngine = null) }
            })
        }
        items(SearchEngine.entries.filter { it != SearchEngine.Own }, key = { "private-${it.name}" }) { engine ->
            EngineRow(engine, settings.privateSearchEngine == engine, "private_engine_${engine.name}") {
                actions.change { it.copy(privateSearchEngine = engine) }
            }
        }
        title(R.string.search_field)
        item {
            SwitchRow(stringResource(R.string.search_suggestions), settings.showsSearchSuggestions, { isOn ->
                actions.change { it.copy(showsSearchSuggestions = isOn) }
            }, detail = stringResource(R.string.search_suggestions_text))
        }
    }
    if (isAdding) {
        OwnEngineDialog(onDismiss = { isAdding = false }) { engine ->
            isAdding = false
            actions.change {
                it.copy(
                    ownSearchEngines = it.ownSearchEngines.filter { other -> other.url != engine.url } + engine,
                    searchEngine = SearchEngine.Own,
                    ownSearchUrl = engine.url,
                )
            }
        }
    }
}

fun nameOfCountry(code: String): String = Locale.Builder().setRegion(code).build().displayCountry

/** A search engine, with its sign and what sets it apart. */
@Composable
fun EngineRow(engine: SearchEngine, isSelected: Boolean, tag: String, onSelect: () -> Unit) = RadioRow(
    title = engine.title,
    isSelected = isSelected,
    onSelect = onSelect,
    modifier = Modifier.testTag(tag),
    detail = (engine.traits.map { stringResource(it.label) } + listOfNotNull(engine.country?.let(::nameOfCountry))).joinToString(", "),
    leading = { EngineLogo(engine) },
)

@Composable
private fun OwnEngineDialog(onDismiss: () -> Unit, onSave: (OwnSearchEngine) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("https://") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.search_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.search_own_name)) }, singleLine = true)
                OutlinedTextField(
                    url,
                    { url = it },
                    label = { Text(stringResource(R.string.search_own_address)) },
                    supportingText = { Text(stringResource(R.string.search_own_help, "%s")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
        },
        confirmButton = {
            TextButton(
                { onSave(OwnSearchEngine(title.trim(), url.trim())) },
                enabled = title.isNotBlank() && SearchEngine.isSearchUrl(url),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

// --- Tabs

@Composable
private fun TabSettings(settings: BrowserSettings, actions: SettingsActions) = ListPage(stringResource(R.string.settings_tabs), actions::goBack) {
    title(R.string.tabs_layout)
    item {
        RadioRow(stringResource(R.string.tabs_layout_grid), settings.look.tabsLayout == TabsLayout.Grid, {
            actions.change { it.copy(look = it.look.copy(tabsLayout = TabsLayout.Grid)) }
        })
    }
    item {
        RadioRow(stringResource(R.string.tabs_layout_list), settings.look.tabsLayout == TabsLayout.List, {
            actions.change { it.copy(look = it.look.copy(tabsLayout = TabsLayout.List)) }
        })
    }
    title(R.string.tabs_lifetime)
    items(TabLifetime.entries) { lifetime ->
        val label = when (lifetime) {
            TabLifetime.Forever -> R.string.tabs_lifetime_forever
            TabLifetime.Day -> R.string.tabs_lifetime_day
            TabLifetime.Week -> R.string.tabs_lifetime_week
            TabLifetime.Month -> R.string.tabs_lifetime_month
        }
        RadioRow(stringResource(label), settings.tabLifetime == lifetime, { actions.change { it.copy(tabLifetime = lifetime) } })
    }
    gap()
    item {
        SwitchRow(stringResource(R.string.tabs_restore), settings.restoresTabs, { isOn -> actions.change { it.copy(restoresTabs = isOn) } })
    }
}

// --- Accessibility

@Composable
private fun AccessibilitySettings(settings: BrowserSettings, actions: SettingsActions) {
    val context = LocalContext.current
    ListPage(stringResource(R.string.settings_accessibility), actions::goBack) {
        title(R.string.accessibility_size)
        item { ZoomSetting(settings.zoomPercent) { percent -> actions.change { it.copy(zoomPercent = percent) } } }
        title(R.string.accessibility_pages)
        item {
            SwitchRow(stringResource(R.string.accessibility_dark), settings.darkensPages, { isOn ->
                actions.change { it.copy(darkensPages = isOn) }
            }, detail = stringResource(R.string.accessibility_dark_text))
        }
        items(ReadingHelp.entries, key = { it.name }) { help ->
            SwitchRow(
                stringResource(help.label),
                help in settings.readingHelp,
                { isOn -> actions.change { it.copy(readingHelp = if (isOn) it.readingHelp + help else it.readingHelp - help) } },
                Modifier.testTag("reading_${help.name}"),
            )
        }
        title(R.string.accessibility_browser)
        item {
            SwitchRow(stringResource(R.string.accessibility_buttons), settings.look.buttonSize == ButtonSize.Large, { isOn ->
                actions.change { it.copy(look = it.look.copy(buttonSize = if (isOn) ButtonSize.Large else ButtonSize.Normal)) }
            })
        }
        gap()
        item {
            ChoiceRow(
                stringResource(R.string.accessibility_device),
                icon = R.drawable.ic_open_in_new,
                detail = stringResource(R.string.accessibility_device_text),
            ) { context.openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
        }
    }
}

@get:StringRes
private val ReadingHelp.label: Int
    get() = when (this) {
        ReadingHelp.UnderlinedLinks -> R.string.reading_links
        ReadingHelp.SpacedText -> R.string.reading_spaced
        ReadingHelp.SystemFont -> R.string.reading_font
        ReadingHelp.Stillness -> R.string.reading_still
    }

/** How large pages are, with text that shows it. */
@Composable
private fun ZoomSetting(percent: Int, onChange: (Int) -> Unit) {
    var value by remember(percent) { mutableFloatStateOf(percent.toFloat()) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            stringResource(R.string.accessibility_sample),
            Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = (16 * value / 100).sp,
                lineHeight = (23 * value / 100).sp,
            ),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            ValueSlider(
                value,
                SettingsRepository.ZOOM_RANGE.first.toFloat()..SettingsRepository.ZOOM_RANGE.last.toFloat(),
                stringResource(R.string.accessibility_size),
                { value = it },
                Modifier.weight(1f),
                onDone = { onChange((value / 10).roundToInt() * 10) },
            )
            Text("${(value / 10).roundToInt() * 10} %", Modifier.padding(start = 16.dp).widthIn(min = 52.dp), style = MaterialTheme.typography.labelLarge)
        }
    }
}

// --- Languages

@Composable
private fun LanguageSettings(settings: BrowserSettings, actions: SettingsActions) {
    val context = LocalContext.current
    var isAdding by rememberSaveable { mutableStateOf(false) }
    val deviceLanguages = remember { LocaleList.getAdjustedDefault().let { list -> (0 until list.size()).map { list[it].toLanguageTag() } } }
    val languages = settings.pageLanguages.ifEmpty { deviceLanguages }
    fun set(languages: List<String>) = actions.change { it.copy(pageLanguages = languages.distinct()) }
    ListPage(stringResource(R.string.settings_languages), actions::goBack) {
        title(R.string.languages_browser)
        item {
            ChoiceRow(
                stringResource(R.string.languages_browser_change),
                icon = R.drawable.ic_language,
                detail = LocalLocale.current.platformLocale.let { it.getDisplayLanguage(it) },
            ) {
                context.openSettings(Settings.ACTION_APP_LOCALE_SETTINGS) { data = Uri.fromParts("package", context.packageName, null) }
            }
        }
        title(R.string.languages_pages)
        item {
            Text(
                stringResource(R.string.languages_pages_text),
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(languages, key = { it }) { tag ->
            val index = languages.indexOf(tag)
            ChoiceRow(
                Locale.forLanguageTag(tag).let { it.getDisplayName(it) }.replaceFirstChar(Char::titlecase),
                detail = Locale.forLanguageTag(tag).displayName,
                trailing = {
                    Row {
                        if (index > 0) {
                            IconButton({ set(listOf(tag) + (languages - tag)) }) {
                                BrowserIcon(R.drawable.ic_arrow_up, stringResource(R.string.languages_first))
                            }
                        }
                        if (languages.size > 1) {
                            IconButton({ set(languages - tag) }) { BrowserIcon(R.drawable.ic_close, stringResource(R.string.action_delete)) }
                        }
                    }
                },
            )
        }
        item { ChoiceRow(stringResource(R.string.languages_add), icon = R.drawable.ic_add) { isAdding = true } }
        if (settings.pageLanguages.isNotEmpty()) {
            item { ChoiceRow(stringResource(R.string.languages_reset), icon = R.drawable.ic_reset) { set(emptyList()) } }
        }
    }
    if (isAdding) {
        LanguageDialog(except = languages, onDismiss = { isAdding = false }) { tag ->
            set(languages + tag)
            isAdding = false
        }
    }
}

@Composable
private fun LanguageDialog(except: List<String>, onDismiss: () -> Unit, onChoose: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val all = remember(except) {
        Locale.getISOLanguages().filter { it.length == 2 && it !in except }.map { it to Locale.forLanguageTag(it) }
            .filter { (code, locale) -> locale.displayLanguage != code }.sortedBy { it.second.displayLanguage }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.languages_add)) },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.action_search)) }, singleLine = true)
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(all.filter { it.second.displayLanguage.contains(query.trim(), ignoreCase = true) }, key = { it.first }) { (code, locale) ->
                        ChoiceRow(locale.displayLanguage.replaceFirstChar(Char::titlecase)) { onChoose(code) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

// --- What sites may do

@Composable
private fun SiteSettings(settings: BrowserSettings, actions: SettingsActions) {
    var choosing by rememberSaveable { mutableStateOf<String?>(null) }
    ListPage(stringResource(R.string.settings_sites), actions::goBack) {
        title(R.string.sites_content)
        item {
            SwitchRow(stringResource(R.string.sites_desktop), settings.requestsDesktopSites, { isOn ->
                actions.change { it.copy(requestsDesktopSites = isOn) }
            }, icon = R.drawable.ic_desktop)
        }
        title(R.string.sites_permissions)
        item {
            ChoiceRow(
                stringResource(R.string.sites_autoplay),
                icon = R.drawable.ic_autoplay,
                detail = stringResource(settings.autoplay.label),
            ) { choosing = AUTOPLAY }
        }
        items(Permission.entries) { permission ->
            ChoiceRow(
                stringResource(permission.label),
                icon = permission.icon,
                detail = stringResource(if (permission in settings.refusedPermissions) R.string.sites_blocked else R.string.sites_ask),
            ) { choosing = permission.name }
        }
        item {
            ChoiceRow(
                stringResource(R.string.sites_cookies),
                icon = R.drawable.ic_cookie,
                detail = stringResource(settings.protection.cookies.label),
            ) { choosing = COOKIES }
        }
        item {
            SwitchRow(
                stringResource(R.string.sites_protected),
                settings.playsProtectedContent,
                { isOn -> actions.change { it.copy(playsProtectedContent = isOn) } },
                icon = R.drawable.ic_movie,
                detail = stringResource(R.string.sites_protected_text),
            )
        }
        item {
            SwitchRow(stringResource(R.string.sites_popups), settings.blocksPopUps, { isOn ->
                actions.change { it.copy(blocksPopUps = isOn) }
            }, icon = R.drawable.ic_block)
        }
    }
    when (val choice = choosing) {
        null -> {}
        AUTOPLAY -> ChoiceDialog(
            stringResource(R.string.sites_autoplay),
            Autoplay.entries,
            settings.autoplay,
            { stringResource(it.label) },
            { choosing = null },
        ) { autoplay -> actions.change { it.copy(autoplay = autoplay) } }
        COOKIES -> ChoiceDialog(
            stringResource(R.string.sites_cookies),
            CookiePolicy.entries,
            settings.protection.cookies,
            { stringResource(it.label) },
            { choosing = null },
        ) { policy -> actions.change { it.copy(protection = it.protection.copy(cookies = policy)) } }
        else -> Permission.entries.find { it.name == choice }?.let { permission ->
            ChoiceDialog(
                stringResource(permission.label),
                listOf(false, true),
                permission in settings.refusedPermissions,
                { stringResource(if (it) R.string.sites_blocked else R.string.sites_ask) },
                { choosing = null },
            ) { isRefused ->
                actions.change {
                    it.copy(refusedPermissions = if (isRefused) it.refusedPermissions + permission else it.refusedPermissions - permission)
                }
            }
        }
    }
}

private const val AUTOPLAY = "autoplay"
private const val COOKIES = "cookies"

/** One question with a few answers, of which the user picks one. */
@Composable
fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onDismiss: () -> Unit,
    explanation: String? = null,
    onChoose: (T) -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
        Column(Modifier.selectableGroup()) {
            options.forEach { option ->
                RadioRow(label(option), option == selected, {
                    onChoose(option)
                    onDismiss()
                }, Modifier.padding(horizontal = 0.dp))
            }
            if (explanation != null) Text(explanation, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium)
        }
    },
    confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) } },
)

@get:StringRes
private val Autoplay.label: Int
    get() = when (this) {
        Autoplay.Allow -> R.string.autoplay_allow
        Autoplay.BlockSound -> R.string.autoplay_block_sound
        Autoplay.Block -> R.string.autoplay_block
    }

@get:StringRes
val CookiePolicy.label: Int
    get() = when (this) {
        CookiePolicy.KeptApart -> R.string.cookies_kept_apart
        CookiePolicy.OpenSite -> R.string.cookies_open_site
        CookiePolicy.None -> R.string.cookies_none
    }

@get:StringRes
val Permission.label: Int
    get() = when (this) {
        Permission.Camera -> R.string.permission_camera
        Permission.Location -> R.string.permission_location
        Permission.Microphone -> R.string.permission_microphone
        Permission.Notifications -> R.string.permission_notifications
    }

@get:DrawableRes
val Permission.icon: Int
    get() = when (this) {
        Permission.Camera -> R.drawable.ic_videocam
        Permission.Location -> R.drawable.ic_location
        Permission.Microphone -> R.drawable.ic_mic
        Permission.Notifications -> R.drawable.ic_notifications
    }

// --- Downloads

@Composable
private fun DownloadSettings(settings: BrowserSettings, actions: SettingsActions) {
    val context = LocalContext.current
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder ->
        if (folder != null) {
            val access = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(folder, access)
            actions.change { it.copy(downloadFolder = folder.toString()) }
        }
    }
    ListPage(stringResource(R.string.settings_downloads), actions::goBack) {
        title(R.string.downloads_folder)
        item {
            RadioRow(
                stringResource(R.string.downloads_folder_device),
                settings.downloadFolder.isEmpty(),
                { actions.change { it.copy(downloadFolder = "") } },
                detail = Environment.DIRECTORY_DOWNLOADS,
            )
        }
        item {
            RadioRow(
                stringResource(R.string.downloads_folder_other),
                settings.downloadFolder.isNotEmpty(),
                { pickFolder.launch(null) },
                detail = settings.downloadFolder.ifEmpty { null }?.let { it.toUri().lastPathSegment?.substringAfter(':') },
            )
        }
        title(R.string.downloads_removal)
        items(DownloadRemoval.entries) { removal ->
            val (title, text) = when (removal) {
                DownloadRemoval.Ask -> R.string.downloads_removal_ask to null
                DownloadRemoval.DeleteFile -> R.string.downloads_removal_delete to R.string.downloads_removal_delete_text
                DownloadRemoval.KeepFile -> R.string.downloads_removal_keep to R.string.downloads_removal_keep_text
            }
            RadioRow(
                stringResource(title),
                settings.downloadRemoval == removal,
                { actions.change { it.copy(downloadRemoval = removal) } },
                detail = text?.let { stringResource(it) },
            )
        }
        gap()
        item {
            SwitchRow(stringResource(R.string.downloads_pdf), settings.opensPdfs, { isOn -> actions.change { it.copy(opensPdfs = isOn) } })
        }
        item {
            SwitchRow(stringResource(R.string.downloads_elsewhere), settings.downloadsElsewhere, { isOn ->
                actions.change { it.copy(downloadsElsewhere = isOn) }
            }, detail = stringResource(R.string.downloads_elsewhere_text))
        }
    }
}

// --- Links that open other applications

@get:StringRes
val LinkOpening.label: Int
    get() = when (this) {
        LinkOpening.Always -> R.string.links_always
        LinkOpening.Ask -> R.string.links_ask
        LinkOpening.Never -> R.string.links_never
    }

@Composable
private fun LinkSettings(settings: BrowserSettings, actions: SettingsActions) = ListPage(stringResource(R.string.settings_links), actions::goBack) {
    items(LinkOpening.entries) { opening ->
        RadioRow(
            stringResource(opening.label),
            settings.linkOpening == opening,
            { actions.change { it.copy(linkOpening = opening) } },
            Modifier.testTag("links_${opening.name}"),
        )
    }
}
