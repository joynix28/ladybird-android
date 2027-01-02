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
import io.github.joynix28.browser.reader.ReaderLook
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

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

    /** When the browser last looked for a later version of itself, in milliseconds since 1970. */
    val lastUpdateCheck: Flow<Long> = store.data.map { it[Keys.lastUpdateCheck] ?: 0 }

    suspend fun setLastUpdateCheck(time: Long) {
        store.edit { it[Keys.lastUpdateCheck] = time }
    }

    private object Keys {
        val lastUpdateCheck = longPreferencesKey("last_update_check")
        val lookForUpdates = booleanPreferencesKey("look_for_updates")
        val getBetas = booleanPreferencesKey("get_betas")
        val theme = stringPreferencesKey("theme")
        val look = stringPreferencesKey("look")
        val searchEngine = stringPreferencesKey("search_engine")
        val ownSearchUrl = stringPreferencesKey("own_search_url")
        val searchSuggestions = booleanPreferencesKey("search_suggestions")
        val protection = stringPreferencesKey("protection")
        val refusedPermissions = stringSetPreferencesKey("refused_permissions")
        val linkOpening = stringPreferencesKey("link_opening")
        val ownSearchEngines = stringPreferencesKey("own_search_engines")
        val privateSearchEngine = stringPreferencesKey("private_search_engine")
        val ownDnsUrl = stringPreferencesKey("own_dns_url")
        val playProtectedContent = booleanPreferencesKey("play_protected_content")
        val autoplay = stringPreferencesKey("autoplay")
        val tabLifetime = stringPreferencesKey("tab_lifetime")
        val downloadFolder = stringPreferencesKey("download_folder")
        val downloadRemoval = stringPreferencesKey("download_removal")
        val downloadElsewhere = booleanPreferencesKey("download_elsewhere")
        val pageLanguages = stringPreferencesKey("page_languages")
        val reader = stringPreferencesKey("reader")
        val savePasswords = booleanPreferencesKey("save_passwords")
        val fillPasswords = booleanPreferencesKey("fill_passwords")
        val sitesWithoutPasswords = stringSetPreferencesKey("sites_without_passwords")
        val clearSiteDataOnExit = booleanPreferencesKey("clear_site_data_on_exit")
        val privacySignal = booleanPreferencesKey("privacy_signal")
        val preferHttps = booleanPreferencesKey("prefer_https")
        val dnsProvider = stringPreferencesKey("dns_provider")
        val blockPopUps = booleanPreferencesKey("block_pop_ups")
        val zoomPercent = intPreferencesKey("zoom_percent")
        val darkenPages = booleanPreferencesKey("darken_pages")
        val desktopSites = booleanPreferencesKey("desktop_sites")
        val restoreTabs = booleanPreferencesKey("restore_tabs")
        val clearHistoryOnExit = booleanPreferencesKey("clear_history_on_exit")
        val hidePrivateTabs = booleanPreferencesKey("hide_private_tabs")
        val seenWelcome = intPreferencesKey("seen_welcome")
        val painting = stringPreferencesKey("painting")
        val proxy = stringPreferencesKey("proxy")
        val extensionCatalogue = booleanPreferencesKey("extension_catalogue")
        val privateLock = stringPreferencesKey("private_lock")
        val privatePin = stringPreferencesKey("private_pin")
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
            linkOpening = preferences.choice(Keys.linkOpening, default.linkOpening),
            ownSearchEngines = preferences[Keys.ownSearchEngines]?.let(::readEngines) ?: default.ownSearchEngines,
            privateSearchEngine = SearchEngine.entries.find { it.name == preferences[Keys.privateSearchEngine] },
            ownDnsUrl = preferences[Keys.ownDnsUrl] ?: default.ownDnsUrl,
            playsProtectedContent = preferences[Keys.playProtectedContent] ?: default.playsProtectedContent,
            tabLifetime = preferences.choice(Keys.tabLifetime, default.tabLifetime),
            downloadFolder = preferences[Keys.downloadFolder] ?: default.downloadFolder,
            downloadRemoval = preferences.choice(Keys.downloadRemoval, default.downloadRemoval),
            downloadsElsewhere = preferences[Keys.downloadElsewhere] ?: default.downloadsElsewhere,
            pageLanguages = preferences[Keys.pageLanguages]?.split(',')?.filter(String::isNotBlank) ?: default.pageLanguages,
            reader = preferences[Keys.reader]?.let(::readReader) ?: default.reader,
            savesPasswords = preferences[Keys.savePasswords] ?: default.savesPasswords,
            fillsPasswords = preferences[Keys.fillPasswords] ?: default.fillsPasswords,
            sitesWithoutPasswords = preferences[Keys.sitesWithoutPasswords] ?: default.sitesWithoutPasswords,
            clearsSiteDataOnExit = preferences[Keys.clearSiteDataOnExit] ?: default.clearsSiteDataOnExit,
            sendsPrivacySignal = preferences[Keys.privacySignal] ?: default.sendsPrivacySignal,
            prefersHttps = preferences[Keys.preferHttps] ?: default.prefersHttps,
            dnsProvider = preferences.choice(Keys.dnsProvider, default.dnsProvider),
            blocksPopUps = preferences[Keys.blockPopUps] ?: default.blocksPopUps,
            autoplay = preferences.choice(Keys.autoplay, default.autoplay),
            zoomPercent = (preferences[Keys.zoomPercent] ?: default.zoomPercent).coerceIn(ZOOM_RANGE),
            darkensPages = preferences[Keys.darkenPages] ?: default.darkensPages,
            requestsDesktopSites = preferences[Keys.desktopSites] ?: default.requestsDesktopSites,
            restoresTabs = preferences[Keys.restoreTabs] ?: default.restoresTabs,
            clearsHistoryOnExit = preferences[Keys.clearHistoryOnExit] ?: default.clearsHistoryOnExit,
            hidesPrivateTabsInRecents = preferences[Keys.hidePrivateTabs] ?: default.hidesPrivateTabsInRecents,
            looksForUpdates = preferences[Keys.lookForUpdates] ?: default.looksForUpdates,
            getsBetas = preferences[Keys.getBetas] ?: default.getsBetas,
            seenWelcome = preferences[Keys.seenWelcome] ?: default.seenWelcome,
            painting = preferences.choice(Keys.painting, default.painting),
            proxy = preferences.json(Keys.proxy) ?: default.proxy,
            hasExtensionCatalogue = preferences[Keys.extensionCatalogue] ?: default.hasExtensionCatalogue,
            privateLock = preferences.json(Keys.privateLock) ?: default.privateLock,
            privatePin = preferences[Keys.privatePin]?.ifEmpty { null },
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
        preferences[Keys.linkOpening] = settings.linkOpening.name
        preferences[Keys.ownSearchEngines] = Json.encodeToString(settings.ownSearchEngines)
        preferences[Keys.privateSearchEngine] = settings.privateSearchEngine?.name.orEmpty()
        preferences[Keys.ownDnsUrl] = settings.ownDnsUrl
        preferences[Keys.playProtectedContent] = settings.playsProtectedContent
        preferences[Keys.tabLifetime] = settings.tabLifetime.name
        preferences[Keys.downloadFolder] = settings.downloadFolder
        preferences[Keys.downloadRemoval] = settings.downloadRemoval.name
        preferences[Keys.downloadElsewhere] = settings.downloadsElsewhere
        preferences[Keys.pageLanguages] = settings.pageLanguages.joinToString(",")
        preferences[Keys.reader] = Json.encodeToString(settings.reader)
        preferences[Keys.savePasswords] = settings.savesPasswords
        preferences[Keys.fillPasswords] = settings.fillsPasswords
        preferences[Keys.sitesWithoutPasswords] = settings.sitesWithoutPasswords
        preferences[Keys.clearSiteDataOnExit] = settings.clearsSiteDataOnExit
        preferences[Keys.privacySignal] = settings.sendsPrivacySignal
        preferences[Keys.preferHttps] = settings.prefersHttps
        preferences[Keys.dnsProvider] = settings.dnsProvider.name
        preferences[Keys.blockPopUps] = settings.blocksPopUps
        preferences[Keys.autoplay] = settings.autoplay.name
        preferences[Keys.zoomPercent] = settings.zoomPercent.coerceIn(ZOOM_RANGE)
        preferences[Keys.darkenPages] = settings.darkensPages
        preferences[Keys.desktopSites] = settings.requestsDesktopSites
        preferences[Keys.restoreTabs] = settings.restoresTabs
        preferences[Keys.clearHistoryOnExit] = settings.clearsHistoryOnExit
        preferences[Keys.hidePrivateTabs] = settings.hidesPrivateTabsInRecents
        preferences[Keys.lookForUpdates] = settings.looksForUpdates
        preferences[Keys.getBetas] = settings.getsBetas
        preferences[Keys.seenWelcome] = settings.seenWelcome
        preferences[Keys.painting] = settings.painting.name
        preferences[Keys.proxy] = json.encodeToString(settings.proxy)
        preferences[Keys.extensionCatalogue] = settings.hasExtensionCatalogue
        preferences[Keys.privateLock] = json.encodeToString(settings.privateLock)
        preferences[Keys.privatePin] = settings.privatePin.orEmpty()
    }

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    /** What was written down as JSON, or null if it is not there or cannot be read. */
    private inline fun <reified T> Preferences.json(key: Preferences.Key<String>): T? = try {
        this[key]?.let { json.decodeFromString<T>(it) }
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun readEngines(text: String): List<OwnSearchEngine>? = try {
        Json.decodeFromString<List<OwnSearchEngine>>(text).filter { SearchEngine.isSearchUrl(it.url) }
    } catch (_: SerializationException) {
        null
    }

    private fun readReader(text: String): ReaderLook? = try {
        Json.decodeFromString<ReaderLook>(text)
    } catch (_: SerializationException) {
        null
    }

    /** A choice that a later version made, and that this one does not know, counts as none. */
    private inline fun <reified T : Enum<T>> Preferences.choice(key: Preferences.Key<String>, default: T): T =
        enumValues<T>().find { it.name == this[key] } ?: default

    companion object {
        val ZOOM_RANGE = 50..200
    }
}
