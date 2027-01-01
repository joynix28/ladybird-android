package io.github.joynix28.browser.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** Keeps the settings of the browser. */
class SettingsRepository(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.settingsStore)

    val settings: Flow<BrowserSettings> = store.data.map(::read).distinctUntilChanged()

    suspend fun update(change: (BrowserSettings) -> BrowserSettings) {
        store.edit { preferences -> write(preferences, change(read(preferences))) }
    }

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val toolbarPosition = stringPreferencesKey("toolbar_position")
        val searchEngine = stringPreferencesKey("search_engine")
        val searchSuggestions = booleanPreferencesKey("search_suggestions")
        val blockTrackers = booleanPreferencesKey("block_trackers")
        val blockDangerousSites = booleanPreferencesKey("block_dangerous_sites")
        val hideCookieNotices = booleanPreferencesKey("hide_cookie_notices")
        val privacySignal = booleanPreferencesKey("privacy_signal")
        val preferHttps = booleanPreferencesKey("prefer_https")
        val dnsProvider = stringPreferencesKey("dns_provider")
        val blockAutoplay = booleanPreferencesKey("block_autoplay")
        val zoomPercent = intPreferencesKey("zoom_percent")
        val darkenPages = booleanPreferencesKey("darken_pages")
        val desktopSites = booleanPreferencesKey("desktop_sites")
        val restoreTabs = booleanPreferencesKey("restore_tabs")
        val clearHistoryOnExit = booleanPreferencesKey("clear_history_on_exit")
        val hidePrivateTabs = booleanPreferencesKey("hide_private_tabs")
        val welcomeSeen = booleanPreferencesKey("welcome_seen")
    }

    private fun read(preferences: Preferences): BrowserSettings {
        val default = BrowserSettings()
        return BrowserSettings(
            theme = preferences.choice(Keys.theme, default.theme),
            usesDynamicColor = preferences[Keys.dynamicColor] ?: default.usesDynamicColor,
            toolbarPosition = preferences.choice(Keys.toolbarPosition, default.toolbarPosition),
            searchEngine = preferences.choice(Keys.searchEngine, default.searchEngine),
            showsSearchSuggestions = preferences[Keys.searchSuggestions] ?: default.showsSearchSuggestions,
            blocksTrackers = preferences[Keys.blockTrackers] ?: default.blocksTrackers,
            blocksDangerousSites = preferences[Keys.blockDangerousSites] ?: default.blocksDangerousSites,
            hidesCookieNotices = preferences[Keys.hideCookieNotices] ?: default.hidesCookieNotices,
            sendsPrivacySignal = preferences[Keys.privacySignal] ?: default.sendsPrivacySignal,
            prefersHttps = preferences[Keys.preferHttps] ?: default.prefersHttps,
            dnsProvider = preferences.choice(Keys.dnsProvider, default.dnsProvider),
            blocksAutoplay = preferences[Keys.blockAutoplay] ?: default.blocksAutoplay,
            zoomPercent = (preferences[Keys.zoomPercent] ?: default.zoomPercent).coerceIn(ZOOM_RANGE),
            darkensPages = preferences[Keys.darkenPages] ?: default.darkensPages,
            requestsDesktopSites = preferences[Keys.desktopSites] ?: default.requestsDesktopSites,
            restoresTabs = preferences[Keys.restoreTabs] ?: default.restoresTabs,
            clearsHistoryOnExit = preferences[Keys.clearHistoryOnExit] ?: default.clearsHistoryOnExit,
            hidesPrivateTabsInRecents = preferences[Keys.hidePrivateTabs] ?: default.hidesPrivateTabsInRecents,
            hasSeenWelcome = preferences[Keys.welcomeSeen] ?: default.hasSeenWelcome,
        )
    }

    private fun write(preferences: MutablePreferences, settings: BrowserSettings) {
        preferences[Keys.theme] = settings.theme.name
        preferences[Keys.dynamicColor] = settings.usesDynamicColor
        preferences[Keys.toolbarPosition] = settings.toolbarPosition.name
        preferences[Keys.searchEngine] = settings.searchEngine.name
        preferences[Keys.searchSuggestions] = settings.showsSearchSuggestions
        preferences[Keys.blockTrackers] = settings.blocksTrackers
        preferences[Keys.blockDangerousSites] = settings.blocksDangerousSites
        preferences[Keys.hideCookieNotices] = settings.hidesCookieNotices
        preferences[Keys.privacySignal] = settings.sendsPrivacySignal
        preferences[Keys.preferHttps] = settings.prefersHttps
        preferences[Keys.dnsProvider] = settings.dnsProvider.name
        preferences[Keys.blockAutoplay] = settings.blocksAutoplay
        preferences[Keys.zoomPercent] = settings.zoomPercent.coerceIn(ZOOM_RANGE)
        preferences[Keys.darkenPages] = settings.darkensPages
        preferences[Keys.desktopSites] = settings.requestsDesktopSites
        preferences[Keys.restoreTabs] = settings.restoresTabs
        preferences[Keys.clearHistoryOnExit] = settings.clearsHistoryOnExit
        preferences[Keys.hidePrivateTabs] = settings.hidesPrivateTabsInRecents
        preferences[Keys.welcomeSeen] = settings.hasSeenWelcome
    }

    /** A choice that a later version made, and that this one does not know, counts as none. */
    private inline fun <reified T : Enum<T>> Preferences.choice(key: Preferences.Key<String>, default: T): T =
        enumValues<T>().find { it.name == this[key] } ?: default

    companion object {
        val ZOOM_RANGE = 50..200
    }
}
