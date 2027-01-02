// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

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
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.joynix28.browser.engine.Permission
import io.github.joynix28.browser.engine.boolean
import io.github.joynix28.browser.reader.ReaderLook
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull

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

    /** What the user chose, for another device. What is about this one stays here. */
    suspend fun export(): JsonObject = JsonObject(
        store.data.first().asMap().filterKeys { it.name !in KEPT_HERE }.mapNotNull { (key, value) ->
            val kept: JsonElement = when (value) {
                is Boolean -> JsonPrimitive(value)
                is Int -> JsonPrimitive(value)
                is String -> JsonPrimitive(value)
                is Set<*> -> JsonArray(value.map { JsonPrimitive(it.toString()) })
                else -> return@mapNotNull null
            }
            key.name to kept
        }.toMap(),
    )

    /** Takes over what the user chose on another device. Returns false if this is not what [export] gave there. */
    suspend fun import(values: JsonObject): Boolean {
        val preferences = mutablePreferencesOf()
        for ((name, value) in values) {
            if (name in KEPT_HERE) continue
            when (value) {
                is JsonArray -> preferences[stringSetPreferencesKey(name)] = value.mapNotNull { (it as? JsonPrimitive)?.content }.toSet()
                is JsonPrimitive -> when {
                    value.isString -> preferences[stringPreferencesKey(name)] = value.content
                    value.booleanOrNull != null -> preferences[booleanPreferencesKey(name)] = value.boolean
                    value.intOrNull != null -> preferences[intPreferencesKey(name)] = value.int
                }
                else -> {}
            }
        }
        val theirs = try {
            read(preferences)
        } catch (_: ClassCastException) {
            return false
        }
        update { ours ->
            theirs.copy(
                seenWelcome = ours.seenWelcome,
                painting = ours.painting,
                privateLock = ours.privateLock,
                privatePin = ours.privatePin,
                downloadFolder = ours.downloadFolder,
            )
        }
        return true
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

        /** What there was until beta 13, in the place of [autoplay] and of [linkOpening]. */
        val blockAutoplay = booleanPreferencesKey("block_autoplay")
        val openApplications = booleanPreferencesKey("open_applications")
        val tabLifetime = stringPreferencesKey("tab_lifetime")
        val downloadFolder = stringPreferencesKey("download_folder")
        val downloadRemoval = stringPreferencesKey("download_removal")
        val openPdfs = booleanPreferencesKey("open_pdfs")
        val downloadElsewhere = booleanPreferencesKey("download_elsewhere")
        val pageLanguages = stringPreferencesKey("page_languages")
        val reader = stringPreferencesKey("reader")
        val savePasswords = booleanPreferencesKey("save_passwords")
        val fillPasswords = booleanPreferencesKey("fill_passwords")
        val sitesWithoutPasswords = stringSetPreferencesKey("sites_without_passwords")
        val clearedOnExit = stringSetPreferencesKey("cleared_on_exit")

        /** What there was until beta 14, in the place of [clearedOnExit]. */
        val clearSiteDataOnExit = booleanPreferencesKey("clear_site_data_on_exit")
        val clearHistoryOnExit = booleanPreferencesKey("clear_history_on_exit")
        val keptSites = stringSetPreferencesKey("kept_sites")
        val historyLifetime = stringPreferencesKey("history_lifetime")
        val warnOfDangers = booleanPreferencesKey("warn_of_dangers")
        val readingHelp = stringSetPreferencesKey("reading_help")
        val privacySignal = booleanPreferencesKey("privacy_signal")
        val siteIdentity = stringPreferencesKey("site_identity")
        val preferHttps = booleanPreferencesKey("prefer_https")
        val dnsProvider = stringPreferencesKey("dns_provider")
        val blockPopUps = booleanPreferencesKey("block_pop_ups")
        val zoomPercent = intPreferencesKey("zoom_percent")
        val darkenPages = booleanPreferencesKey("darken_pages")
        val desktopSites = booleanPreferencesKey("desktop_sites")
        val restoreTabs = booleanPreferencesKey("restore_tabs")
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
            linkOpening = preferences.choice(Keys.linkOpening, if (preferences[Keys.openApplications] == false) LinkOpening.Never else default.linkOpening),
            ownSearchEngines = preferences[Keys.ownSearchEngines]?.let(::readEngines) ?: default.ownSearchEngines,
            privateSearchEngine = SearchEngine.entries.find { it.name == preferences[Keys.privateSearchEngine] },
            ownDnsUrl = preferences[Keys.ownDnsUrl] ?: default.ownDnsUrl,
            playsProtectedContent = preferences[Keys.playProtectedContent] ?: default.playsProtectedContent,
            tabLifetime = preferences.choice(Keys.tabLifetime, default.tabLifetime),
            downloadFolder = preferences[Keys.downloadFolder] ?: default.downloadFolder,
            downloadRemoval = preferences.choice(Keys.downloadRemoval, default.downloadRemoval),
            opensPdfs = preferences[Keys.openPdfs] ?: default.opensPdfs,
            downloadsElsewhere = preferences[Keys.downloadElsewhere] ?: default.downloadsElsewhere,
            pageLanguages = preferences[Keys.pageLanguages]?.split(',')?.filter(String::isNotBlank) ?: default.pageLanguages,
            reader = preferences[Keys.reader]?.let(::readReader) ?: default.reader,
            savesPasswords = preferences[Keys.savePasswords] ?: default.savesPasswords,
            fillsPasswords = preferences[Keys.fillPasswords] ?: default.fillsPasswords,
            sitesWithoutPasswords = preferences[Keys.sitesWithoutPasswords] ?: default.sitesWithoutPasswords,
            clearedOnExit = preferences.choices<ClearableData>(Keys.clearedOnExit) ?: setOfNotNull(
                ClearableData.SiteData.takeIf { preferences[Keys.clearSiteDataOnExit] == true },
                ClearableData.History.takeIf { preferences[Keys.clearHistoryOnExit] == true },
            ),
            keptSites = preferences[Keys.keptSites] ?: default.keptSites,
            historyLifetime = preferences.choice(Keys.historyLifetime, default.historyLifetime),
            warnsOfDangers = preferences[Keys.warnOfDangers] ?: default.warnsOfDangers,
            readingHelp = preferences.choices<ReadingHelp>(Keys.readingHelp) ?: default.readingHelp,
            sendsPrivacySignal = preferences[Keys.privacySignal] ?: default.sendsPrivacySignal,
            identity = preferences.choice(Keys.siteIdentity, default.identity),
            prefersHttps = preferences[Keys.preferHttps] ?: default.prefersHttps,
            dnsProvider = preferences.choice(Keys.dnsProvider, default.dnsProvider),
            blocksPopUps = preferences[Keys.blockPopUps] ?: default.blocksPopUps,
            autoplay = preferences.choice(Keys.autoplay, if (preferences[Keys.blockAutoplay] == false) Autoplay.Allow else default.autoplay),
            zoomPercent = (preferences[Keys.zoomPercent] ?: default.zoomPercent).coerceIn(ZOOM_RANGE),
            darkensPages = preferences[Keys.darkenPages] ?: default.darkensPages,
            requestsDesktopSites = preferences[Keys.desktopSites] ?: default.requestsDesktopSites,
            restoresTabs = preferences[Keys.restoreTabs] ?: default.restoresTabs,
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
        preferences[Keys.openPdfs] = settings.opensPdfs
        preferences[Keys.downloadElsewhere] = settings.downloadsElsewhere
        preferences[Keys.pageLanguages] = settings.pageLanguages.joinToString(",")
        preferences[Keys.reader] = Json.encodeToString(settings.reader)
        preferences[Keys.savePasswords] = settings.savesPasswords
        preferences[Keys.fillPasswords] = settings.fillsPasswords
        preferences[Keys.sitesWithoutPasswords] = settings.sitesWithoutPasswords
        preferences[Keys.clearedOnExit] = settings.clearedOnExit.map(ClearableData::name).toSet()
        preferences[Keys.keptSites] = settings.keptSites
        preferences[Keys.historyLifetime] = settings.historyLifetime.name
        preferences[Keys.warnOfDangers] = settings.warnsOfDangers
        preferences[Keys.readingHelp] = settings.readingHelp.map(ReadingHelp::name).toSet()
        preferences[Keys.privacySignal] = settings.sendsPrivacySignal
        preferences[Keys.siteIdentity] = settings.identity.name
        preferences[Keys.preferHttps] = settings.prefersHttps
        preferences[Keys.dnsProvider] = settings.dnsProvider.name
        preferences[Keys.blockPopUps] = settings.blocksPopUps
        preferences[Keys.autoplay] = settings.autoplay.name
        preferences[Keys.zoomPercent] = settings.zoomPercent.coerceIn(ZOOM_RANGE)
        preferences[Keys.darkenPages] = settings.darkensPages
        preferences[Keys.desktopSites] = settings.requestsDesktopSites
        preferences[Keys.restoreTabs] = settings.restoresTabs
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

    private inline fun <reified T : Enum<T>> Preferences.choices(key: Preferences.Key<Set<String>>): Set<T>? =
        this[key]?.let { names -> enumValues<T>().filter { it.name in names }.toSet() }

    /** A choice that a later version made, and that this one does not know, counts as none. */
    private inline fun <reified T : Enum<T>> Preferences.choice(key: Preferences.Key<String>, default: T): T =
        enumValues<T>().find { it.name == this[key] } ?: default

    companion object {
        val ZOOM_RANGE = 50..200

        /** The names of what only makes sense on the device where it was chosen. */
        private val KEPT_HERE = setOf("last_update_check", "seen_welcome", "painting", "private_lock", "private_pin", "download_folder")
    }
}
