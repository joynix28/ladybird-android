// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.Proxy
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.provider.Settings
import android.util.Base64
import android.util.Log
import android.view.accessibility.AccessibilityManager
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import io.github.joynix28.browser.danger.Dangers
import io.github.joynix28.browser.data.Bookmark
import io.github.joynix28.browser.data.BookmarkFile
import io.github.joynix28.browser.data.BrowserDatabase
import io.github.joynix28.browser.data.FinishedDownload
import io.github.joynix28.browser.data.SiteIcon
import io.github.joynix28.browser.downloads.DownloadManager
import io.github.joynix28.browser.downloads.DownloadNotifications
import io.github.joynix28.browser.downloads.DownloadStore
import io.github.joynix28.browser.drm.KeySystem
import io.github.joynix28.browser.drm.MediaKeysHost
import io.github.joynix28.browser.drm.PlatformContentKeys
import io.github.joynix28.browser.drm.SiteNames
import io.github.joynix28.browser.engine.Engine
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.EngineFiles
import io.github.joynix28.browser.engine.EngineSetup
import io.github.joynix28.browser.engine.Question
import io.github.joynix28.browser.engine.jsonArrayOf
import io.github.joynix28.browser.extensions.BundledExtension
import io.github.joynix28.browser.extensions.Catalogue
import io.github.joynix28.browser.extensions.ExtensionUpdates
import io.github.joynix28.browser.extensions.Extensions
import io.github.joynix28.browser.extensions.RemovedExtensions
import io.github.joynix28.browser.home.HomePicture
import io.github.joynix28.browser.home.ShortcutStore
import io.github.joynix28.browser.location.LocationSource
import io.github.joynix28.browser.logins.LeakedPasswords
import io.github.joynix28.browser.logins.LoginCipher
import io.github.joynix28.browser.logins.LoginFile
import io.github.joynix28.browser.logins.Logins
import io.github.joynix28.browser.logins.PasskeySecret
import io.github.joynix28.browser.logins.Passkeys
import io.github.joynix28.browser.logins.PasswordGate
import io.github.joynix28.browser.logins.UserVerifier
import io.github.joynix28.browser.media.MediaPlayback
import io.github.joynix28.browser.media.PictureInPicture
import io.github.joynix28.browser.notifications.Notifier
import io.github.joynix28.browser.notifications.PrivateTabsNotification
import io.github.joynix28.browser.notifications.WebNotifications
import io.github.joynix28.browser.pages.AppLinks
import io.github.joynix28.browser.pages.BrowserClipboard
import io.github.joynix28.browser.pages.ExternalApplications
import io.github.joynix28.browser.pages.LocalFiles
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.pages.PageFiles
import io.github.joynix28.browser.pages.PageText
import io.github.joynix28.browser.pages.Questions
import io.github.joynix28.browser.pages.SearchEngineIcons
import io.github.joynix28.browser.pages.TrialPage
import io.github.joynix28.browser.privacy.PrivateLock
import io.github.joynix28.browser.privacy.PrivateLockSettings
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.ClearableData
import io.github.joynix28.browser.settings.HistoryLifetime
import io.github.joynix28.browser.settings.LinkOpening
import io.github.joynix28.browser.settings.Painting
import io.github.joynix28.browser.settings.Protection
import io.github.joynix28.browser.settings.SettingsRepository
import io.github.joynix28.browser.settings.SiteIdentity
import io.github.joynix28.browser.settings.Theme
import io.github.joynix28.browser.settings.WELCOME_VERSION
import io.github.joynix28.browser.tabs.SessionStore
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.tabs.TabManager
import io.github.joynix28.browser.transfer.Mover
import io.github.joynix28.browser.ui.PDF_TYPE
import io.github.joynix28.browser.ui.Period
import io.github.joynix28.browser.ui.Screen
import io.github.joynix28.browser.ui.openElsewhere
import io.github.joynix28.browser.ui.theme.colorSchemeOf
import io.github.joynix28.browser.ui.theme.waterColors
import io.github.joynix28.browser.updates.Updater
import io.github.joynix28.browser.widget.WidgetUpdater
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** All that the browser is made of, and how its parts hear of each other. There is one for the life of the process. */
class Browser(private val context: Context, val scope: CoroutineScope) {
    private val files = EngineFiles(context)
    val engine = Engine(files, scope)
    val database = BrowserDatabase.open(context)
    val settingsRepository = SettingsRepository(context)
    val settings: StateFlow<BrowserSettings?> =
        settingsRepository.settings.stateIn(scope, SharingStarted.Eagerly, null)

    val notifier = Notifier(context)
    val tabs = TabManager(
        commands = engine.commands,
        session = SessionStore(File(context.noBackupFilesDir, "session.json")),
        snapshotDirectory = File(context.cacheDir, "snapshots"),
        scope = scope,
    )
    val downloads = DownloadManager(
        commands = engine.commands,
        store = DownloadStore(context),
        dao = database.downloads(),
        directory = files.downloads,
        notifications = DownloadNotifications(context, notifier),
        scope = scope,
        settings = { settings.value ?: BrowserSettings() },
        onFinished = ::showFinished,
        isDangerous = { url -> dangers.state.value.listFor(url) != null },
        downloadElsewhere = { url -> AppLinks.download(context, url) },
    )
    val location = LocationSource(context, engine.commands)
    val clipboard = BrowserClipboard(context, engine.commands)
    val mediaPlayback = MediaPlayback(context, engine.commands)
    val pictureInPicture = PictureInPicture(context, engine)
    val questions = Questions(::answerWithoutUser)
    val pageFiles = PageFiles(context, engine, DownloadStore(context))
    private val localFiles = LocalFiles(context, File(context.filesDir, "opened"))
    private val webNotifications = WebNotifications(context, notifier, engine.commands)
    private val externalApplications = ExternalApplications(context, engine.commands)

    /** The icon of each site, as a PNG. */
    val icons: StateFlow<Map<String, ByteArray>> = database.icons().all()
        .map { icons -> icons.associate { it.host to it.png } }
        .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_IN_MILLISECONDS), emptyMap())

    /** What the user put on the page of a new tab. */
    val shortcuts = ShortcutStore(File(context.filesDir, "shortcuts.json"), scope)
    val homePicture = HomePicture(context, File(context.filesDir, "home.jpg"), scope)

    val logins = Logins(
        dao = database.logins(),
        cipher = LoginCipher(),
        commands = engine.commands,
        scope = scope,
        isPrivate = ::isPrivate,
        offersToKeep = { origin -> settings.value?.let { it.savesPasswords && origin !in it.sitesWithoutPasswords } == true },
    )
    val passwordGate = PasswordGate(scope)
    val passkeySecret = PasskeySecret(files.passkeys)
    val passkeys = Passkeys(files.passkeys, engine.commands)
    val leakedPasswords = LeakedPasswords()
    val mover = Mover(context, database, logins, passkeys, shortcuts, settingsRepository)

    private val siteNames = SiteNames(File(context.noBackupFilesDir, "key-systems"))
    private val keysDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val mediaKeys = MediaKeysHost(
        scope = scope,
        dispatcher = keysDispatcher,
        available = KeySystem::available,
        isAllowed = { settings.value?.playsProtectedContent == true },
        open = { keySystem, question ->
            val isPrivate = question.viewId?.let(::isPrivate) ?: true
            PlatformContentKeys(keySystem, siteNames.nameOf(question.origin, isPrivate), keysDispatcher.asExecutor())
        },
        answer = { question, reply -> engine.commands.answer(question, reply) },
    )
    val appLinks = AppLinks(context)

    /** What blocks ads and trackers, and whatever else the user adds. */
    val extensions = Extensions(
        context = context,
        commands = engine.commands,
        updates = ExtensionUpdates(
            directory = File(context.cacheDir, "extensions"),
            lastLook = File(context.filesDir, "extensions-looked-for"),
        ),
        scope = scope,
        removed = RemovedExtensions(File(context.filesDir, "extensions-removed")),
    )

    /** What the browser warns of. */
    val dangers = Dangers(
        directory = File(context.noBackupFilesDir, "dangers"),
        scope = scope,
        isMetered = { context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered },
        isWanted = settingsRepository.settings.map { it.warnsOfDangers },
    )

    val catalogue = Catalogue(File(context.cacheDir, "extensions"))

    val updater = Updater(context, settingsRepository, scope)
    /** Keeps private tabs out of sight. */
    val privateLock = PrivateLock({ settings.value?.privateLock ?: PrivateLockSettings() }, { settings.value?.privatePin })
    private val privateTabsNotification = PrivateTabsNotification(context, notifier)

    val searchEngineIcons = SearchEngineIcons(File(context.filesDir, "search-engines"))
    private val widgets = WidgetUpdater(context, this)

    private var hasStarted = false

    /** Starts the engine, once there is a window for it. */
    fun start() {
        if (hasStarted) return
        hasStarted = true
        scope.launch {
            engine.events.collect { event ->
                tabs.handle(event)
                questions.handle(event)
                downloads.handle(event)
                location.handle(event)
                clipboard.handle(event)
                mediaPlayback.handle(event)
                pictureInPicture.handle(event)
                webNotifications.handle(event)
                logins.handle(event)
                passkeys.handle(event)
                mediaKeys.handle(event)
                extensions.handle(event)
                record(event)
            }
        }
        scope.launch {
            val settings = settingsRepository.settings.first()
            forgetOldHistory(settings)
            clearAfterExit(settings)
            tabs.setPrefersDark(prefersDark(settings))
            tabs.restore(settings.restoresTabs)
            localFiles.removeUnused(tabs.state.value.tabs.map { it.url })
        }
        scope.launch { closeOldTabs() }
        scope.launch { followPrivateTabs() }
        scope.launch { context.broadcasts(Intent.ACTION_SCREEN_OFF).collect { privateLock.screenWentOff() } }
        scope.launch { followSetup() }
        scope.launch { followTrial() }
        extensions.follow(tabs.state, engine.status)
        extensions.start()
        shortcuts.start()
        homePicture.start()
        passkeySecret.setUsable(UserVerifier.canVerify(context))
        updater.start()
        dangers.start()
        scope.launch { applySettings() }
        scope.launch { widgets.follow() }
        engine.start(
            environment = { environment(settingsRepository.settings.first()) },
            setup = {
                // The user did not get to say whether the page is there.
                settingsRepository.update { if (it.painting == Painting.Trying) it.copy(painting = Painting.Processor) else it }
                testSetup() ?: EngineSetup.of(context, settingsRepository.settings.first())
            },
            accent = {
                val water = settingsRepository.settings.first().look.waterColors(context)
                colorSchemeOf(water, isDark = false).primary.toArgb() to colorSchemeOf(water, isDark = true).primary.toArgb()
            },
        )
    }

    /** Starts the engine again once the user or the network wants it set up in another way. */
    private suspend fun followSetup() {
        if (testSetup() != null) return
        val changes = merge(settingsRepository.settings, context.broadcasts(Proxy.PROXY_CHANGE_ACTION).map { settingsRepository.settings.first() })
        changes.map { EngineSetup.of(context, it) }.distinctUntilChanged().drop(1).collect(engine::restart)
    }

    /** Shows a page to look at once the graphics chip makes the pictures of pages for the first time. */
    private suspend fun followTrial() = engine.status.filterIsInstance<Engine.Status.Running>().collect { status ->
        if (settingsRepository.settings.first().painting != Painting.Trying) return@collect
        if (status.paintsWithGpu) tabs.open(TrialPage.url(context.getString(R.string.trial_page))) else endTrial(isThere = false)
    }

    /** @param isThere whether the user saw the page. */
    fun endTrial(isThere: Boolean) {
        changeSettings { it.copy(painting = if (isThere) Painting.Graphics else Painting.Processor) }
        tabs.state.value.tabs.filter { TrialPage.isOne(it.url) }.forEach { tabs.close(it.id) }
        if (!isThere) say(R.string.trial_failed)
    }

    private suspend fun followPrivateTabs() = tabs.state.map { it.private.size }.distinctUntilChanged().collect { count ->
        privateTabsNotification.update(count)
        if (count == 0) privateLock.unlock()
    }

    /** Shows the notification about private tabs, now that the browser may. */
    fun showPrivateTabsNotification() = privateTabsNotification.update(tabs.state.value.private.size)

    /** Closes all private tabs, even if the browser only runs for that. */
    fun closePrivateTabs() {
        tabs.closeAll(isPrivate = true)
        privateTabsNotification.update(0)
    }

    /** Opens a new tab, with the page of the home button in it if the user wants that. */
    fun openNewTab(isPrivate: Boolean = false, group: Long? = null) {
        val home = settings.value?.look?.home
        val address = home?.address?.takeIf { home.opensInNewTabs && !isPrivate && it.isNotEmpty() }
        tabs.open(address, isPrivate, group = group)
    }

    /**
     * What a build for testing starts the engine with, if anything: options of the Hub, and environment variables.
     *
     *     adb shell setprop debug.browser.engine "--disable-zygote LADYBIRD_SANDBOX_DEBUG=1"
     */
    private suspend fun testSetup(): EngineSetup? {
        if (!BuildConfig.DEBUG) return null
        val text = withContext(Dispatchers.IO) {
            ProcessBuilder("getprop", "debug.browser.engine").start().inputStream.bufferedReader().use { it.readText() }
        }
        val words = text.trim().split(' ').filter(String::isNotEmpty)
        if (words.isEmpty()) return null
        val (options, variables) = words.partition { it.startsWith("--") }
        return EngineSetup(options, variables.associate { it.substringBefore('=') to it.substringAfter('=', "") })
    }

    private suspend fun applySettings() {
        combine(
            settingsRepository.settings,
            engine.status.filterIsInstance<Engine.Status.Running>(),
            dangers.state,
        ) { settings, status, dangers -> Triple(settings, status, dangers.rules()) }.distinctUntilChanged().collect { (settings, status, dangerRules) ->
            engine.commands.updateSettings(settings.toEngineSettings(dangerRules))
            engine.commands.updateEnvironment(environment(settings))
            tabs.opensDesktopSites = settings.requestsDesktopSites
            tabs.setUserAgent(if (settings.identity == SiteIdentity.Compatible) status.compatibleUserAgent else status.userAgent)
            engine.commands.setBlocksPopUps(settings.blocksPopUps)
            tabs.setPrefersDark(prefersDark(settings))
        }
    }

    /** The codes of the languages that the user reads. */
    val userLanguages: Set<String>
        get() {
            val locales = LocaleList.getAdjustedDefault()
            return (0 until locales.size()).map { locales[it].language }.toSet()
        }

    private fun prefersDark(settings: BrowserSettings): Boolean = when (settings.theme) {
        Theme.Light -> false
        Theme.Dark -> true
        Theme.System -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
    }

    /** What the engine has to know of the device and of the user, as `Engine::update_ui_info()` reads it. */
    private fun environment(settings: BrowserSettings): JsonObject = buildJsonObject {
        put("prefersDark", prefersDark(settings))
        put("prefersReducedMotion", prefersReducedMotion())
        put("prefersMoreContrast", prefersMoreContrast())
        put("languages", jsonArrayOf(settings.pageLanguages.ifEmpty(::deviceLanguages)))
        put("hasMicrophonePermission", hasPermission(Manifest.permission.RECORD_AUDIO))
        put("hasCameraPermission", hasPermission(Manifest.permission.CAMERA))
    }

    private fun deviceLanguages(): List<String> {
        val locales = LocaleList.getAdjustedDefault()
        return (0 until locales.size()).map { locales[it].toLanguageTag() }
    }

    /** Closes the tabs that nobody looked at for as long as the user said. */
    private suspend fun closeOldTabs() {
        val days = settingsRepository.settings.first().tabLifetime.days ?: return
        val state = tabs.state.first { it.isRestored }
        val oldest = System.currentTimeMillis() - days * DAY_IN_MILLISECONDS
        state.regular.filter { it.id != state.selectedId && it.lastUsed < oldest }.forEach { tabs.close(it.id) }
    }

    private fun prefersReducedMotion(): Boolean =
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    private fun prefersMoreContrast(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
            context.getSystemService(AccessibilityManager::class.java).isHighContrastTextEnabled

    private fun hasPermission(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** The appearance, the languages or the permissions of the device changed. */
    fun updateEnvironment() {
        val settings = settings.value ?: return
        if (engine.status.value !is Engine.Status.Running) return
        engine.commands.updateEnvironment(environment(settings))
        tabs.setPrefersDark(prefersDark(settings))
    }

    /** Answers what the user has no say in. Returns false for what the user has to answer. */
    private fun answerWithoutUser(question: Question): Boolean {
        when (question) {
            is Question.MediaKeys -> mediaKeys.handle(question)
            is Question.InstallExtension -> return extensions.answer(question)
            is Question.ReadClipboard -> clipboard.answer(question)
            is Question.DownloadPath -> downloads.answer(question)
            is Question.Position -> location.answer(question)
            is Question.ExternalHandler -> externalApplications.answer(question, settings.value?.linkOpening != LinkOpening.Never)
            is Question.OpenExternalApplication -> {
                if (settings.value?.linkOpening != LinkOpening.Always) return false
                engine.commands.answer(question, accepted = true)
            }
            is Question.ExternalLaunch -> externalApplications.answer(question)
            is Question.ClearHistory -> scope.launch {
                database.history().removeSince(question.since)
                engine.commands.answer(question, success = true)
            }
            else -> return false
        }
        return true
    }

    /** Keeps the pages that were visited, other than in private tabs. */
    private suspend fun record(event: EngineEvent) {
        when (event) {
            is EngineEvent.PageVisited -> {
                if (isPrivate(event.viewId) || !isWorthKeeping(event.url) || event.isReload) return
                if (settings.value?.historyLifetime == HistoryLifetime.Nothing) return
                database.history().record(event.url, event.title.orEmpty(), System.currentTimeMillis())
            }
            is EngineEvent.PageTitleChanged ->
                if (!isPrivate(event.viewId)) database.history().setTitle(event.url, event.title)
            is EngineEvent.DisplayFailed -> {
                Log.w(TAG, "The graphics chip cannot show pages: ${event.reason}")
                settingsRepository.update { it.copy(painting = Painting.Processor) }
                say(R.string.trial_failed)
            }
            is EngineEvent.IconChanged -> {
                val tab = tabs.state.value.findByView(event.viewId) ?: return
                val host = tab.address.host ?: return
                val icon = event.icon ?: return
                if (!tab.isPrivate) database.icons().put(SiteIcon(host, Base64.decode(icon, Base64.DEFAULT)))
            }
            else -> {}
        }
    }

    private fun isPrivate(viewId: Long) = tabs.state.value.findByView(viewId)?.isPrivate ?: true

    private fun isWorthKeeping(url: String) = PageAddress(url).scheme in setOf("http", "https")

    /** Changes the settings, even if what asked for it is gone before that is done. */
    fun changeSettings(change: (BrowserSettings) -> BrowserSettings) {
        scope.launch { settingsRepository.update(change) }
    }

    /** Changes what the user is kept from on a page, and loads it again once the engine goes by it. */
    fun changeProtection(tab: Tab, change: (Protection) -> Protection) {
        scope.launch {
            settingsRepository.update { it.copy(protection = change(it.protection)) }
            delay(ENGINE_SETTINGS_DELAY_IN_MILLISECONDS)
            tab.viewId?.let { engine.commands.reload(it) }
        }
    }

    /** Goes back to where the user was before a page that a list warns of. */
    fun leaveDangerous(tab: Tab) {
        val viewId = tab.viewId
        if (viewId != null && tab.page.canGoBack) engine.commands.goBack(viewId) else tabs.close(tab.id)
    }

    /** Opens a page although a list warns of it. */
    fun openDangerous(tab: Tab) {
        val host = tab.address.host ?: return
        scope.launch {
            dangers.open(host)
            delay(ENGINE_SETTINGS_DELAY_IN_MILLISECONDS)
            tab.viewId?.let { engine.commands.reload(it) }
        }
    }

    /** Removes what a site left on the device, and loads its page again as if it was never open. */
    fun clearDataOfSite(tab: Tab) {
        val host = tab.address.host ?: return
        // A site can keep its cookies under the name of any domain that it is part of.
        val labels = host.split('.')
        engine.commands.clearDataOfHosts((0..(labels.size - 2).coerceAtLeast(0)).map { labels.drop(it).joinToString(".") })
        tab.viewId?.let { engine.commands.reload(it, bypassCache = true) }
    }

    private val _message = MutableStateFlow<Int?>(null)

    /** Something that was done, in a few words that go away by themselves. */
    val message: StateFlow<Int?> = _message.asStateFlow()

    fun say(@StringRes text: Int?) {
        _message.value = text
    }

    /** Copies all that there is to read on a page. */
    fun copyPage(tab: Tab) {
        val viewId = tab.viewId ?: return
        scope.launch {
            val text = PageText.of(engine, viewId)
            if (text != null) clipboard.copy(text)
            say(if (text != null) R.string.page_copied else R.string.page_copy_empty)
        }
    }

    fun toggleBookmark(url: String, title: String) {
        scope.launch {
            if (database.bookmarks().contains(url).first()) {
                database.bookmarks().remove(url)
            } else {
                database.bookmarks().add(Bookmark(url = url, title = title, createdAt = System.currentTimeMillis()))
            }
        }
    }

    /** Opens the page where an extension has its settings, in a tab of its own. */
    fun openExtensionOptions(id: String) {
        scope.launch {
            // The engine needs to know which window the tab is for, which it knows from any page in it.
            if (tabs.state.value.tabs.none { it.viewId != null }) tabs.open("about:blank")
            val viewId = tabs.state.mapNotNull { state -> state.selected?.viewId ?: state.tabs.firstNotNullOfOrNull(Tab::viewId) }.first()
            engine.commands.openExtensionOptions(viewId, id)
        }
    }

    /** Shows the page where Ghostery asks whether it may start, which it opens by itself once it is there. */
    fun finishGhostery() {
        val page = tabs.state.value.tabs.find { it.url.startsWith("moz-extension://") && it.url.endsWith(GHOSTERY_PAGE) }
        if (page != null) tabs.select(page.id) else openExtensionOptions(BundledExtension.Ghostery.id)
    }

    /** The user saw the introduction. What is left is the page of Ghostery, unless the user agreed before. */
    fun endWelcome() {
        changeSettings { it.copy(seenWelcome = WELCOME_VERSION) }
        scope.launch { if (extensions.isGhosteryWaiting.first()) finishGhostery() }
    }

    private val mutableDocuments = MutableSharedFlow<Screen.Document>(extraBufferCapacity = 1)

    /** The PDFs that the user opens, each of which gets a screen of its own. */
    val documents: SharedFlow<Screen.Document> = mutableDocuments.asSharedFlow()

    /** Opens a document of the device: a PDF in a screen of its own, and what the engine shows in a tab. */
    fun openDocument(document: Uri) {
        scope.launch {
            if (context.contentResolver.getType(document) == PDF_TYPE) {
                mutableDocuments.emit(Screen.Document(document.toString(), localFiles.nameOf(document)))
            } else {
                localFiles.import(document)?.let { url -> tabs.open(url) }
            }
        }
    }

    /** Opens what was downloaded, in the browser if it can show that. Returns false if nothing on the device can. */
    fun openDownload(activity: Context, download: FinishedDownload): Boolean {
        if (download.mimeType != PDF_TYPE) return openElsewhere(activity, download)
        scope.launch { mutableDocuments.emit(Screen.Document(download.contentUri, download.fileName)) }
        return true
    }

    /** NB: The engine downloads a PDF where others would show it, so the user gets to see it as soon as it is there. */
    private fun showFinished(download: FinishedDownload) {
        if (download.mimeType != PDF_TYPE || settings.value?.opensPdfs != true || !tabs.isInForeground) return
        downloads.dismissNotice()
        scope.launch { mutableDocuments.emit(Screen.Document(download.contentUri, download.fileName)) }
    }

    /** Adds the bookmarks in a file of another browser to a folder. Returns how many there were that are new. */
    suspend fun importBookmarks(file: Uri, folder: Long?): Int = withContext(Dispatchers.IO) {
        val text = try {
            context.contentResolver.openInputStream(file)?.use { it.readAtMost(MAXIMUM_BOOKMARK_FILE_SIZE).decodeToString() }
        } catch (error: IOException) {
            Log.w(TAG, "The bookmarks could not be read", error)
            null
        }
        database.bookmarks().addAll(BookmarkFile.parse(text.orEmpty()), System.currentTimeMillis(), folder)
    }

    /** Writes the bookmarks as other browsers can read them. Returns whether that worked. */
    suspend fun exportBookmarks(file: Uri): Boolean = withContext(Dispatchers.IO) {
        val dao = database.bookmarks()
        val entries = BookmarkFile.entriesOf(dao.all().first(), dao.folders().first())
        try {
            context.contentResolver.openOutputStream(file, "wt")?.use { stream ->
                stream.write(BookmarkFile.write(context.getString(R.string.bookmarks), entries).encodeToByteArray())
            } != null
        } catch (error: IOException) {
            Log.w(TAG, "The bookmarks could not be written", error)
            false
        }
    }

    /** Adds the passwords in a file of another browser. Returns how many there were that are new. */
    suspend fun importLogins(file: Uri): Int {
        val text = withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(file)?.use { it.readAtMost(MAXIMUM_BOOKMARK_FILE_SIZE).decodeToString() }
            } catch (error: IOException) {
                Log.w(TAG, "The passwords could not be read", error)
                null
            }
        }
        return logins.import(LoginFile.parse(text.orEmpty()))
    }

    /** Writes the passwords, which anyone can read from there, as other browsers take them. */
    suspend fun exportLogins(file: Uri): Boolean {
        val text = LoginFile.write(logins.export())
        return withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(file, "wt")?.use { it.write(text.encodeToByteArray()) } != null
            } catch (error: IOException) {
                Log.w(TAG, "The passwords could not be written", error)
                false
            }
        }
    }

    /** Forgets what the user chose, as far back as the user wants. */
    suspend fun clear(choices: Set<ClearableData>, period: Period, keptSites: Set<String> = emptySet()) {
        val since = period.since(System.currentTimeMillis())
        if (ClearableData.History in choices) database.history().removeSince(since)
        if (ClearableData.History in choices && period == Period.All) database.icons().removeAll()
        if (ClearableData.ClosedTabs in choices) tabs.forgetClosedTabs()
        if (ClearableData.DownloadList in choices) database.downloads().removeSince(since)
        val hasSiteData = ClearableData.SiteData in choices
        val hasCachedFiles = ClearableData.CachedFiles in choices
        if (hasSiteData || hasCachedFiles) {
            engine.commands.clearBrowsingData(cachedFiles = hasCachedFiles, siteData = hasSiteData, since = since, keptSites = keptSites)
        }
    }

    suspend fun clearBrowsingData(history: Boolean = false, icons: Boolean = false, siteData: Boolean = false) {
        if (history) database.history().removeSince(0)
        if (icons) database.icons().removeAll()
        if (siteData) engine.commands.clearBrowsingData(cachedFiles = true, siteData = true)
    }

    // NB: The system can end an application at any time, so this is done before pages load rather than at the end.
    /** NB: Android can end the browser at any time without a word, so what had to go then goes when it starts again. */
    private suspend fun clearAfterExit(settings: BrowserSettings) {
        val (ofEngine, ofBrowser) = settings.clearedOnExit.partition { it == ClearableData.SiteData || it == ClearableData.CachedFiles }
        clear(ofBrowser.toSet(), Period.All)
        if (ofEngine.isEmpty()) return
        scope.launch {
            engine.status.filterIsInstance<Engine.Status.Running>().first()
            clear(ofEngine.toSet(), Period.All, settings.keptSites)
        }
    }

    /** Forgets what the user chose, even if what asked for it is gone before that is done. */
    fun clearNow(choices: Set<ClearableData>, period: Period) {
        scope.launch { clear(choices, period) }
    }

    /** Closes the browser as the user wants it, with what is to be forgotten then. */
    fun quit(closeWindow: () -> Unit) {
        scope.launch {
            closePrivateTabs()
            val settings = settingsRepository.settings.first()
            clear(settings.clearedOnExit, Period.All, settings.keptSites)
            closeWindow()
        }
    }

    /** Forgets the pages that the user was on longer ago than the browser should remember. */
    private suspend fun forgetOldHistory(settings: BrowserSettings) {
        val days = settings.historyLifetime.days ?: return
        database.history().removeBefore(System.currentTimeMillis() - days * DAY_IN_MILLISECONDS)
    }

    /** The regular tabs, be they open or only kept from the last time, as for a widget while the browser does not run. */
    suspend fun knownTabs(): List<Tab> = tabs.state.value.takeIf { it.isRestored }?.regular ?: tabs.loadSaved()

    private companion object {
        const val TAG = "Browser"
        const val STOP_TIMEOUT_IN_MILLISECONDS = 5_000L
        const val DAY_IN_MILLISECONDS = 24 * 60 * 60 * 1000L
        const val MAXIMUM_BOOKMARK_FILE_SIZE = 64 * 1024 * 1024
        const val GHOSTERY_PAGE = "/pages/onboarding/index.html"

        /** The engine hears of the settings a moment after they are kept. */
        const val ENGINE_SETTINGS_DELAY_IN_MILLISECONDS = 400L
    }
}
