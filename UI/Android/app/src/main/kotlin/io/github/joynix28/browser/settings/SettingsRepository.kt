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
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.joynix28.browser.engine.Permission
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

    /** How much the blocker kept from loading since the browser is here. */
    val blockedTotal: Flow<Long> = store.data.map { it[Keys.blockedTotal] ?: 0 }.distinctUntilChanged()

    suspend fun addBlocked(count: Int) {
        store.edit { it[Keys.blockedTotal] = (it[Keys.blockedTotal] ?: 0) + count }
    }

    /** When the browser last looked for a later version of itself, in milliseconds since 1970. */
    val lastUpdateCheck: Flow<Long> = store.data.map { it[Keys.lastUpdateCheck] ?: 0 }

    suspend fun setLastUpdateCheck(time: Long) {
        store.edit { it[Keys.lastUpdateCheck] = time }
    }

    private object Keys {
        val lastUpdateCheck = longPreferencesKey("last_update_check")
        val lookForUpdates = booleanPreferencesKey("look_for_updates")
        val getBetas = booleanPreferencesKey("get_betas")
        val blockedTotal = longPreferencesKey("blocked_total")
        val theme = stringPreferencesKey("theme")
        val look = stringPreferencesKey("look")
        val searchEngine = stringPreferencesKey("search_engine")
        val ownSearchUrl = stringPreferencesKey("own_search_url")
        val searchSuggestions = booleanPreferencesKey("search_suggestions")
        val protection = stringPreferencesKey("protection")
        val refusedPermissions = stringSetPreferencesKey("refused_permissions")
        val openApplications = booleanPreferencesKey("open_applications")
        val clearSiteDataOnExit = booleanPreferencesKey("clear_site_data_on_exit")
        val privacySignal = booleanPreferencesKey("privacy_signal")
        val preferHttps = booleanPreferencesKey("prefer_https")
        val dnsProvider = stringPreferencesKey("dns_provider")
        val blockPopUps = booleanPreferencesKey("block_pop_ups")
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
            look = preferences[Keys.look]?.let(Look::fromJson) ?: default.look,
            searchEngine = preferences.choice(Keys.searchEngine, default.searchEngine),
            ownSearchUrl = preferences[Keys.ownSearchUrl] ?: default.ownSearchUrl,
            showsSearchSuggestions = preferences[Keys.searchSuggestions] ?: default.showsSearchSuggestions,
            protection = preferences[Keys.protection]?.let(Protection::fromJson) ?: default.protection,
            refusedPermissions = Permission.entries.filter { it.name in preferences[Keys.refusedPermissions].orEmpty() }.toSet(),
            opensApplications = preferences[Keys.openApplications] ?: default.opensApplications,
            clearsSiteDataOnExit = preferences[Keys.clearSiteDataOnExit] ?: default.clearsSiteDataOnExit,
            sendsPrivacySignal = preferences[Keys.privacySignal] ?: default.sendsPrivacySignal,
            prefersHttps = preferences[Keys.preferHttps] ?: default.prefersHttps,
            dnsProvider = preferences.choice(Keys.dnsProvider, default.dnsProvider),
            blocksPopUps = preferences[Keys.blockPopUps] ?: default.blocksPopUps,
            blocksAutoplay = preferences[Keys.blockAutoplay] ?: default.blocksAutoplay,
            zoomPercent = (preferences[Keys.zoomPercent] ?: default.zoomPercent).coerceIn(ZOOM_RANGE),
            darkensPages = preferences[Keys.darkenPages] ?: default.darkensPages,
            requestsDesktopSites = preferences[Keys.desktopSites] ?: default.requestsDesktopSites,
            restoresTabs = preferences[Keys.restoreTabs] ?: default.restoresTabs,
            clearsHistoryOnExit = preferences[Keys.clearHistoryOnExit] ?: default.clearsHistoryOnExit,
            hidesPrivateTabsInRecents = preferences[Keys.hidePrivateTabs] ?: default.hidesPrivateTabsInRecents,
            looksForUpdates = preferences[Keys.lookForUpdates] ?: default.looksForUpdates,
            getsBetas = preferences[Keys.getBetas] ?: default.getsBetas,
            hasSeenWelcome = preferences[Keys.welcomeSeen] ?: default.hasSeenWelcome,
        )
    }

    private fun write(preferences: MutablePreferences, settings: BrowserSettings) {
        preferences[Keys.theme] = settings.theme.name
        preferences[Keys.look] = settings.look.toJson()
        preferences[Keys.searchEngine] = settings.searchEngine.name
        preferences[Keys.ownSearchUrl] = settings.ownSearchUrl
        preferences[Keys.searchSuggestions] = settings.showsSearchSuggestions
        preferences[Keys.protection] = settings.protection.toJson()
        preferences[Keys.refusedPermissions] = settings.refusedPermissions.map(Permission::name).toSet()
        preferences[Keys.openApplications] = settings.opensApplications
        preferences[Keys.clearSiteDataOnExit] = settings.clearsSiteDataOnExit
        preferences[Keys.privacySignal] = settings.sendsPrivacySignal
        preferences[Keys.preferHttps] = settings.prefersHttps
        preferences[Keys.dnsProvider] = settings.dnsProvider.name
        preferences[Keys.blockPopUps] = settings.blocksPopUps
        preferences[Keys.blockAutoplay] = settings.blocksAutoplay
        preferences[Keys.zoomPercent] = settings.zoomPercent.coerceIn(ZOOM_RANGE)
        preferences[Keys.darkenPages] = settings.darkensPages
        preferences[Keys.desktopSites] = settings.requestsDesktopSites
        preferences[Keys.restoreTabs] = settings.restoresTabs
        preferences[Keys.clearHistoryOnExit] = settings.clearsHistoryOnExit
        preferences[Keys.hidePrivateTabs] = settings.hidesPrivateTabsInRecents
        preferences[Keys.lookForUpdates] = settings.looksForUpdates
        preferences[Keys.getBetas] = settings.getsBetas
        preferences[Keys.welcomeSeen] = settings.hasSeenWelcome
    }

    /** A choice that a later version made, and that this one does not know, counts as none. */
    private inline fun <reified T : Enum<T>> Preferences.choice(key: Preferences.Key<String>, default: T): T =
        enumValues<T>().find { it.name == this[key] } ?: default

    companion object {
        val ZOOM_RANGE = 50..200
    }
}
