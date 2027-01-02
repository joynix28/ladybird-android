package io.github.joynix28.browser.ui

import android.content.Context
import android.content.Intent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.MainActivity
import io.github.joynix28.browser.engine.ContextMenu
import io.github.joynix28.browser.engine.PermissionOutcome
import io.github.joynix28.browser.engine.Question
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.ToolbarButton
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
                    entry<Screen.Passwords> { PasswordsScreen(browser, settings, ::goBack) }
                    entry<Screen.Settings> { screen -> SettingsScreen(browser, settings, screen.page, settingsActions) }
                    entry<Screen.Updates> { UpdateScreen(browser.updater, settings, browser::changeSettings, ::openPage, ::goBack) }
                    entry<Screen.Certificate> { screen -> CertificateScreen(screen.host, screen.port, ::goBack) }
                    entry<Screen.Protection> {
                        val extensions by browser.extensions.installed.collectAsStateWithLifecycle()
                        ProtectionScreen(
                            settings = settings,
                            extensions = extensions.orEmpty(),
                            actions = object : ProtectionActions {
                                override fun change(change: (BrowserSettings) -> BrowserSettings) = browser.changeSettings(change)

                                override fun setExtensionEnabled(id: String, isEnabled: Boolean) = browser.extensions.setEnabled(id, isEnabled)

                                override fun openExtension(id: String) {
                                    backStack.add(Screen.Extension(id))
                                }

                                override fun clearSiteData() {
                                    scope.launch { browser.clearBrowsingData(siteData = true) }
                                }
                            },
                            onBack = ::goBack,
                        )
                    }
                    entry<Screen.Extensions> { ExtensionsScreen(browser, { id -> backStack.add(Screen.Extension(id)) }, ::goBack) }
                    entry<Screen.Extension> { screen -> ExtensionScreen(browser, screen.id, settingsActions) }
                    entry<Screen.Reader> { screen ->
                        if (selected != null) ReaderScreen(browser, selected, screen.isSpeaking, ::openPage, ::goBack)
                    }
                    entry<Screen.Scan> { ScanScreen(::openPage, ::goBack) }
                    entry<Screen.Welcome> {
                        val extensions by browser.extensions.installed.collectAsStateWithLifecycle()
                        WelcomeScreen(
                            settings,
                            extensions.orEmpty(),
                            browser::changeSettings,
                            browser.extensions::setEnabled,
                        ) {
                            browser.changeSettings { it.copy(hasSeenWelcome = true) }
                            goBack()
                        }
                    }
                },
            )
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

    override fun find() {
        isFinding = tab?.viewId != null
    }

    override fun goHome() {
        val tab = tab ?: return
        val home = browser.settings.value?.look?.home?.address.orEmpty()
        browser.tabs.load(tab.id, home.ifEmpty { PageAddress.NEW_TAB })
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

    override fun goBack() {
        tab?.viewId?.let(commands::goBack)
    }

    override fun goForward() {
        tab?.viewId?.let(commands::goForward)
    }

    override fun showTabs() {
        onShowTabs()
        browser.tabs.takeSnapshotOfSelectedTab()
        open(Screen.Tabs)
    }

    override fun showMenu() {
        sheet = Sheet.Menu
    }

    override fun speak() {
        context.startActivity(Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_SPEAK))
    }

    override fun scan() = open(Screen.Scan)

    override fun goToNeighbor(offset: Int) {
        val state = browser.tabs.state.value
        val siblings = if (tab?.isPrivate == true) state.private else state.regular
        siblings.getOrNull(siblings.indexOfFirst { it.id == state.selectedId } + offset)?.let { browser.tabs.select(it.id) }
    }

    override fun press(button: ToolbarButton) {
        val tab = tab
        when (button) {
            ToolbarButton.NewTab -> browser.tabs.open(url = null, isPrivate = tab?.isPrivate == true)
            ToolbarButton.Share -> if (tab != null) share(context, tab.url, tab.title)
            ToolbarButton.Bookmark -> if (tab != null) browser.toggleBookmark(tab.url, tab.title)
            ToolbarButton.Home -> goHome()
            ToolbarButton.Back -> goBack()
            ToolbarButton.Forward -> goForward()
            ToolbarButton.Reload -> reload()
            ToolbarButton.Find -> find()
            ToolbarButton.Reader -> if (tab?.viewId != null) open(Screen.Reader())
            ToolbarButton.Downloads -> open(Screen.Downloads)
        }
    }
}

private sealed interface Sheet {
    data object Menu : Sheet

    data object Site : Sheet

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
