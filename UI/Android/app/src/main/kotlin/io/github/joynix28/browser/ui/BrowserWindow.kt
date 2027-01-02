// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.MainActivity
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.ContextMenu
import io.github.joynix28.browser.engine.Engine
import io.github.joynix28.browser.engine.PermissionOutcome
import io.github.joynix28.browser.engine.Question
import io.github.joynix28.browser.home.Shortcut
import io.github.joynix28.browser.pages.HomeScreen
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Command
import io.github.joynix28.browser.settings.Painting
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.ui.theme.BrowserTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.add

/** Everything in the window of the browser. */
@Composable
fun BrowserWindow(browser: Browser, settings: BrowserSettings, requestedScreens: Flow<Screen>) {
    val tabs by browser.tabs.state.collectAsStateWithLifecycle()
    val selected = tabs.selected
    val backStack = rememberNavBackStack(Screen.Page)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var showsPrivateTabs by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(requestedScreens) {
        requestedScreens.collect { screen ->
            backStack.popToPage()
            if (screen != Screen.Page) backStack.add(screen)
        }
    }
    LaunchedEffect(browser) { browser.documents.collect { backStack.add(it) } }
    LaunchedEffect(settings.hasSeenWelcome) {
        if (!settings.hasSeenWelcome && Screen.Welcome !in backStack) backStack.add(Screen.Welcome)
    }

    val actions = remember(backStack) {
        WindowActions(browser, context, backStack) { showsPrivateTabs = browser.tabs.state.value.selected?.isPrivate == true }
    }

    fun openPage(url: String) {
        backStack.popToPage()
        val tab = browser.tabs.state.value.selected
        if (tab == null) browser.tabs.open(url) else browser.tabs.load(tab.id, url)
    }

    fun goBack() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    val settingsActions = remember(backStack) {
        object : SettingsActions {
            override fun open(screen: Screen) {
                backStack.add(screen)
            }

            override fun openUrl(url: String) = openPage(url)

            override fun change(change: (BrowserSettings) -> BrowserSettings) = browser.changeSettings(change)

            override fun goBack() {
                if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
            }

            override fun leave() = backStack.popToPage()
        }
    }

    BrowserTheme(settings, isPrivate = selected?.isPrivate == true) {
        val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
            // NB: The page stays below the other screens, as the surface that it is drawn into takes time to make.
            val top = backStack.lastOrNull()
            PageWithSheets(browser, settings, selected, actions, isOnTop = top == Screen.Page, isUnderWater = top == Screen.Tabs || top == Screen.Welcome)
            NavDisplay(
                backStack = backStack,
                onBack = ::goBack,
                transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
                popTransitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
                entryProvider = entryProvider {
                    entry<Screen.Page> {}
                    entry<Screen.Address> { screen ->
                        AddressScreen(
                            browser = browser,
                            settings = settings,
                            isPrivate = selected?.isPrivate == true,
                            initialText = screen.text,
                            onOpen = ::openPage,
                            onSelectTab = { id ->
                                backStack.popToPage()
                                browser.tabs.select(id)
                            },
                            onClose = ::goBack,
                        )
                    }
                    entry<Screen.Tabs> {
                        TabsScreen(
                            browser = browser,
                            showsPrivate = showsPrivateTabs,
                            onShowPrivate = { showsPrivateTabs = it },
                            onCustomize = { backStack.add(Screen.Settings(SettingsPage.Tabs)) },
                            onClose = backStack::popToPage,
                        )
                    }
                    entry<Screen.Bookmarks> { BookmarksScreen(browser, ::openPage, ::goBack) }
                    entry<Screen.History> { HistoryScreen(browser, ::openPage, ::goBack) }
                    entry<Screen.Downloads> { DownloadsScreen(browser, settings, backStack::popToPage, ::goBack) }
                    entry<Screen.Passwords> { PasswordsScreen(browser, settings, { screen -> backStack.add(screen) }, ::goBack) }
                    entry<Screen.PasswordCheck> { PasswordCheckScreen(browser, ::goBack) }
                    entry<Screen.Transfer> { TransferScreen(browser, ::goBack) }
                    entry<Screen.Sites> { screen -> SiteListScreen(screen.list, settings, browser::changeSettings, ::goBack) }
                    entry<Screen.Settings> { screen -> SettingsScreen(browser, settings, screen.page, settingsActions) }
                    entry<Screen.Updates> { UpdateScreen(browser.updater, settings, browser::changeSettings, ::openPage, ::goBack) }
                    entry<Screen.Certificate> { screen -> CertificateScreen(screen.host, screen.port, ::goBack) }
                    entry<Screen.Protection> {
                        val extensions by browser.extensions.installed.collectAsStateWithLifecycle()
                        ProtectionScreen(
                            settings = settings,
                            extensions = extensions.orEmpty(),
                            isGhosteryWaiting = browser.extensions.isGhosteryWaiting.collectAsStateWithLifecycle(false).value,
                            actions = object : ProtectionActions {
                                override fun change(change: (BrowserSettings) -> BrowserSettings) = browser.changeSettings(change)

                                override fun setExtensionEnabled(id: String, isEnabled: Boolean) = browser.extensions.setEnabled(id, isEnabled)

                                override fun openExtension(id: String) {
                                    backStack.add(Screen.Extension(id))
                                }

                                override fun open(screen: Screen) {
                                    backStack.add(screen)
                                }

                                override fun finishGhostery() {
                                    backStack.popToPage()
                                    browser.finishGhostery()
                                }
                            },
                            onBack = ::goBack,
                        )
                    }
                    entry<Screen.Extensions> {
                        ExtensionsScreen(browser, settings, { id -> backStack.add(Screen.Extension(id)) }, { backStack.add(Screen.Catalogue) }, ::goBack)
                    }
                    entry<Screen.Catalogue> { CatalogueScreen(browser, settings, browser::changeSettings, ::goBack) }
                    entry<Screen.Extension> { screen -> ExtensionScreen(browser, screen.id, settingsActions) }
                    entry<Screen.Reader> { screen ->
                        if (selected != null) ReaderScreen(browser, selected, screen.isSpeaking, ::openPage, ::goBack)
                    }
                    entry<Screen.Document> { screen ->
                        val file = screen.uri.toUri()
                        DocumentScreen(file, screen.name, browser.clipboard::copy, { browser.pageFiles.print(context, file, screen.name) }, ::goBack)
                    }
                    entry<Screen.Scan> {
                        ScanScreen(
                            onOpen = ::openPage,
                            onCopy = { text ->
                                browser.clipboard.copy(text)
                                browser.say(R.string.link_copied)
                            },
                            onSearch = { text -> openPage(settings.searchUrl(text, selected?.isPrivate == true)) },
                            onBack = ::goBack,
                        )
                    }
                    entry<Screen.Welcome> {
                        val extensions by browser.extensions.installed.collectAsStateWithLifecycle()
                        WelcomeScreen(
                            settings,
                            extensions.orEmpty(),
                            browser::changeSettings,
                            browser.extensions::setEnabled,
                        ) {
                            browser.endWelcome()
                            goBack()
                        }
                    }
                },
            )
            val status by browser.engine.status.collectAsStateWithLifecycle()
            if (settings.painting == Painting.Trying && (status as? Engine.Status.Running)?.paintsWithGpu == true) {
                PaintingTrial(browser::endTrial, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
            }
            val isLocked by browser.privateLock.isLocked.collectAsStateWithLifecycle()
            if (isLocked && (selected?.isPrivate == true || top == Screen.Tabs && showsPrivateTabs)) {
                PrivateLockScreen(
                    settings.privateLock,
                    browser.privateLock,
                    onLeave = {
                        showsPrivateTabs = false
                        backStack.popToPage()
                        browser.tabs.selectRegular()
                    },
                    onCloseTabs = browser::closePrivateTabs,
                )
            }
        }
    }
}

private fun NavBackStack<NavKey>.popToPage() {
    while (size > 1) removeAt(lastIndex)
}

/** What the toolbar and the menu do. */
private class WindowActions(
    private val browser: Browser,
    private val context: Context,
    private val backStack: NavBackStack<NavKey>,
    private val onShowTabs: () -> Unit,
) : BrowserActions {
    var sheet by mutableStateOf<Sheet?>(null)
    var isFinding by mutableStateOf(false)

    private val tab: Tab? get() = browser.tabs.state.value.selected
    private val commands get() = browser.engine.commands

    override fun open(screen: Screen) {
        backStack.add(screen)
    }

    override fun showMenuOf(tab: Tab, menu: ContextMenu) {
        sheet = Sheet.Context(tab.id, menu)
    }

    override fun search(text: String) {
        val tab = tab
        val settings = browser.settings.value ?: return
        val isPrivate = tab?.isPrivate == true
        browser.tabs.open(settings.searchUrl(text, isPrivate), isPrivate, openedFrom = tab?.id)
    }

    override fun editAddress() {
        val tab = tab
        open(Screen.Address(if (tab == null || tab.isNewTab) "" else tab.url))
    }

    override fun showSite() {
        sheet = Sheet.Site
    }

    override fun reload() {
        tab?.viewId?.let(commands::reload)
    }

    override fun stop() {
        tab?.viewId?.let(commands::stop)
    }

    override fun showTabs() {
        onShowTabs()
        browser.tabs.takeSnapshotOfSelectedTab()
        open(Screen.Tabs)
    }

    override fun speak() {
        context.startActivity(Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_SPEAK))
    }

    override fun goToNeighbor(offset: Int) {
        val state = browser.tabs.state.value
        val siblings = if (tab?.isPrivate == true) state.private else state.regular
        siblings.getOrNull(siblings.indexOfFirst { it.id == state.selectedId } + offset)?.let { browser.tabs.select(it.id) }
    }

    override fun press(command: Command) {
        when (command) {
            Command.NewTab -> browser.openNewTab(tab?.isPrivate == true)
            Command.NewPrivateTab -> browser.openNewTab(isPrivate = true)
            Command.Tabs -> showTabs()
            Command.Menu -> sheet = Sheet.Menu
            Command.Scan -> open(Screen.Scan)
            Command.Bookmarks -> open(Screen.Bookmarks)
            Command.History -> open(Screen.History)
            Command.Downloads -> open(Screen.Downloads)
            Command.Passwords -> open(Screen.Passwords)
            Command.Extensions -> open(Screen.Extensions)
            Command.Settings -> open(Screen.Settings())
            Command.Quit -> browser.quit { (context as? Activity)?.finishAndRemoveTask() }
            else -> tab?.let { press(command, it) }
        }
    }

    /** Does what is about a page. */
    private fun press(command: Command, tab: Tab) {
        val viewId = tab.viewId
        when (command) {
            Command.Home -> browser.tabs.load(tab.id, browser.settings.value?.look?.home?.address.orEmpty().ifEmpty { PageAddress.NEW_TAB })
            Command.Share -> sheet = Sheet.Share(tab.id)
            Command.Bookmark -> browser.toggleBookmark(tab.url, tab.title)
            Command.Desktop -> browser.tabs.setDesktop(tab.id, !tab.isDesktop)
            Command.CopyText -> browser.copyPage(tab)
            Command.AddShortcut -> {
                browser.shortcuts.add(Shortcut(tab.title, tab.url))
                browser.say(R.string.shortcut_added)
            }
            Command.AddToHomeScreen -> HomeScreen.pin(context, tab.url, tab.title, tab.address.host?.let(browser.icons.value::get))
            else -> if (viewId != null) press(command, viewId)
        }
    }

    /** Does what the engine takes part in. */
    private fun press(command: Command, viewId: Long) {
        when (command) {
            Command.Back -> commands.goBack(viewId)
            Command.Forward -> commands.goForward(viewId)
            Command.Reload -> commands.reload(viewId)
            Command.Find -> isFinding = true
            Command.Reader -> open(Screen.Reader())
            Command.Listen -> open(Screen.Reader(isSpeaking = true))
            Command.Source -> commands.viewSource(viewId)
            else -> {}
        }
    }
}

private sealed interface Sheet {
    data object Menu : Sheet

    data object Site : Sheet

    data class Share(val tabId: Long) : Sheet

    data class Context(val tabId: Long, val menu: ContextMenu) : Sheet
}

@Composable
private fun PageWithSheets(
    browser: Browser,
    settings: BrowserSettings,
    tab: Tab?,
    actions: WindowActions,
    isOnTop: Boolean,
    isUnderWater: Boolean,
) {
    val questions by browser.questions.waiting.collectAsStateWithLifecycle()
    val requestPermission = rememberPermissionRequester()

    LaunchedEffect(tab?.id) {
        actions.isFinding = false
        actions.sheet = null
    }

    val popup by browser.extensions.popup.collectAsStateWithLifecycle()

    LocalNetworkRequest(browser, tab)
    BrowserScreen(browser, settings, actions.isFinding && isOnTop, isOnTop, isUnderWater, onEndFind = { actions.isFinding = false }, actions)
    if (!isOnTop) return

    when (val sheet = actions.sheet) {
        Sheet.Menu -> MenuSheet(browser, tab, actions) { actions.sheet = null }
        Sheet.Site -> if (tab != null) SiteSheet(browser, settings, tab, actions) { actions.sheet = null }
        is Sheet.Share -> if (tab?.id == sheet.tabId) ShareSheet(browser, tab, actions) { actions.sheet = null }
        is Sheet.Context -> if (tab?.id == sheet.tabId) {
            ContextMenuSheet(browser, settings, tab, sheet.menu) { actions.sheet = null }
        }
        null -> {}
    }
    popup?.let { ExtensionPopupSheet(browser, it) }

    val question = questions.firstOrNull { it.viewId == null || it.viewId == tab?.viewId } ?: return
    SystemRequests(browser, question)
    if (question is Question.AskPermission) {
        PermissionSheet(question) { outcome ->
            val isAllowed = outcome == PermissionOutcome.AllowAlways || outcome == PermissionOutcome.AllowOnce
            val answer = {
                browser.engine.commands.answer(question, outcome)
                browser.questions.remove(question.id)
            }
            if (isAllowed) requestPermission(question.permission, answer) else answer()
        }
    } else {
        QuestionDialog(browser, question)
    }
}
