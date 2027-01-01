package io.github.joynix28.browser.ui

import android.view.inputmethod.InputMethodManager
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.engine.ContextMenu
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.PageInput
import io.github.joynix28.browser.engine.PermissionOutcome
import io.github.joynix28.browser.engine.Question
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.ToolbarButton
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.ui.theme.BrowserTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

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
        object : PageActions(backStack) {
            override fun showTabs() {
                showsPrivateTabs = browser.tabs.state.value.selected?.isPrivate == true
                browser.tabs.takeSnapshotOfSelectedTab()
                open(Screen.Tabs)
            }

            override fun editAddress() {
                val tab = browser.tabs.state.value.selected
                open(Screen.Address(if (tab == null || tab.isNewTab) "" else tab.url))
            }

            override fun choose(button: ToolbarButton) {
                val tab = browser.tabs.state.value.selected
                val commands = browser.engine.commands
                when (button) {
                    ToolbarButton.Back -> tab?.viewId?.let(commands::goBack)
                    ToolbarButton.Forward -> tab?.viewId?.let(commands::goForward)
                    ToolbarButton.Home -> if (tab != null) browser.tabs.load(tab.id, PageAddress.NEW_TAB)
                    ToolbarButton.NewTab -> browser.tabs.open(url = null, isPrivate = tab?.isPrivate == true)
                    ToolbarButton.NewPrivateTab -> browser.tabs.open(url = null, isPrivate = true)
                    ToolbarButton.Tabs -> showTabs()
                    ToolbarButton.Bookmark -> {}
                    ToolbarButton.Bookmarks -> open(Screen.Bookmarks)
                    ToolbarButton.History -> open(Screen.History)
                    ToolbarButton.Downloads -> open(Screen.Downloads)
                    ToolbarButton.Share -> if (tab != null) share(context, tab.url, tab.title)
                    ToolbarButton.Find -> isFinding = tab?.viewId != null
                    ToolbarButton.Reader -> if (tab?.viewId != null) open(Screen.Reader)
                    ToolbarButton.Menu -> showMenu()
                }
            }
        }
    }

    fun openPage(url: String) {
        backStack.popToPage()
        val tab = browser.tabs.state.value.selected
        if (tab == null) browser.tabs.open(url) else browser.tabs.load(tab.id, url)
    }

    fun goBack() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    BrowserTheme(settings, isPrivate = selected?.isPrivate == true) {
        val slide = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
        val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
            // NB: The page stays below the other screens, as the surface that it is drawn into takes time to make.
            PageWithSheets(browser, settings, selected, actions, isOnTop = backStack.lastOrNull() == Screen.Page)
            NavDisplay(
                backStack = backStack,
                onBack = ::goBack,
                transitionSpec = { slideInVertically(slide) { it / 8 } + fadeIn(fade) togetherWith fadeOut(fade) },
                popTransitionSpec = { fadeIn(fade) togetherWith slideOutVertically(slide) { it / 8 } + fadeOut(fade) },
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
                            onCustomize = { backStack.add(Screen.Studio(StudioPart.Tabs)) },
                            onClose = backStack::popToPage,
                        )
                    }
                    entry<Screen.Bookmarks> { BookmarksScreen(browser, ::openPage, ::goBack) }
                    entry<Screen.History> { HistoryScreen(browser, ::openPage, ::goBack) }
                    entry<Screen.Downloads> { DownloadsScreen(browser, backStack::popToPage, ::goBack) }
                    entry<Screen.Settings> {
                        SettingsScreen(
                            browser = browser,
                            settings = settings,
                            onCustomize = { backStack.add(Screen.Studio()) },
                            onOpenProtection = { backStack.add(Screen.Protection) },
                            onChooseSearchEngine = { backStack.add(Screen.SearchEngines) },
                            onOpenUpdates = { backStack.add(Screen.Updates) },
                            onShowWelcome = { backStack.add(Screen.Welcome) },
                            onBack = ::goBack,
                        )
                    }
                    entry<Screen.SearchEngines> {
                        SearchEngineScreen(settings, browser.searchEngineIcons, browser::changeSettings, ::goBack)
                    }
                    entry<Screen.Updates> { UpdateScreen(browser.updater, settings, browser::changeSettings, ::openPage, ::goBack) }
                    entry<Screen.Certificate> { screen -> CertificateScreen(screen.host, screen.port, ::goBack) }
                    entry<Screen.Protection> {
                        val blockedTotal by browser.settingsRepository.blockedTotal.collectAsStateWithLifecycle(0)
                        ProtectionScreen(
                            settings = settings,
                            blockedTotal = blockedTotal,
                            actions = object : ProtectionActions {
                                override fun change(change: (BrowserSettings) -> BrowserSettings) = browser.changeSettings(change)

                                override fun openLists() {
                                    backStack.add(Screen.FilterLists)
                                }

                                override fun openRules() {
                                    backStack.add(Screen.FilterRules)
                                }

                                override fun clearSiteData() {
                                    scope.launch { browser.clearBrowsingData(siteData = true) }
                                }
                            },
                            onBack = ::goBack,
                        )
                    }
                    entry<Screen.FilterLists> {
                        FilterListsScreen(
                            protection = settings.protection,
                            userLanguages = browser.userLanguages,
                            onChange = { change -> browser.changeSettings { it.copy(protection = change(it.protection)) } },
                            onBack = ::goBack,
                        )
                    }
                    entry<Screen.FilterRules> {
                        FilterRulesScreen(
                            rules = settings.protection.ownRules,
                            onSave = { rules ->
                                browser.changeSettings { it.copy(protection = it.protection.copy(ownRules = rules)) }
                                goBack()
                            },
                            onBack = ::goBack,
                        )
                    }
                    entry<Screen.Studio> { screen -> StudioScreen(browser, settings, screen.part, ::goBack) }
                    entry<Screen.Reader> {
                        if (selected != null) ReaderScreen(browser, selected, ::openPage, ::goBack)
                    }
                    entry<Screen.Welcome> {
                        WelcomeScreen(settings, browser.searchEngineIcons, browser::changeSettings) {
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

private abstract class PageActions(private val backStack: NavBackStack<NavKey>) : BrowserActions {
    var sheet by mutableStateOf<Sheet?>(null)
    var isFinding by mutableStateOf(false)

    override fun showMenu() {
        sheet = Sheet.Menu
    }

    override fun showSite() {
        sheet = Sheet.Site
    }

    override fun open(screen: Screen) {
        backStack.add(screen)
    }
}

private sealed interface Sheet {
    data object Menu : Sheet

    data object Site : Sheet

    data class Context(val tabId: Long, val menu: ContextMenu) : Sheet
}

@Composable
private fun PageWithSheets(browser: Browser, settings: BrowserSettings, tab: Tab?, actions: PageActions, isOnTop: Boolean) {
    val questions by browser.questions.waiting.collectAsStateWithLifecycle()
    val requestPermission = rememberPermissionRequester()

    LaunchedEffect(tab?.id) {
        actions.isFinding = false
        actions.sheet = null
    }
    LaunchedEffect(browser) {
        // A long press on text selects the word there, for which the engine then makes another menu.
        var hasSelectedText = false
        browser.engine.events.collect { event ->
            if (event !is EngineEvent.ContextMenuRequested) return@collect
            val target = browser.tabs.state.value.findByView(event.viewId) ?: return@collect
            if (!event.menu.isEmpty) {
                hasSelectedText = false
                actions.sheet = Sheet.Context(target.id, event.menu)
            } else if (!hasSelectedText) {
                hasSelectedText = true
                val (x, y) = event.menu.x.toFloat() to event.menu.y.toFloat()
                browser.engine.commands.selectText(event.viewId, PageInput.Touch.Down, x, y)
                browser.engine.commands.selectText(event.viewId, PageInput.Touch.Up, x, y)
                browser.engine.commands.openContextMenu(event.viewId, x, y)
            } else {
                hasSelectedText = false
            }
        }
    }

    val view = LocalView.current
    LaunchedEffect(isOnTop) {
        // The keyboard is for the page, and must not cover what comes over it.
        if (!isOnTop) view.context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(view.windowToken, 0)
    }
    LocalNetworkRequest(browser, tab)
    BrowserScreen(browser, settings, actions.isFinding && isOnTop, isOnTop, onEndFind = { actions.isFinding = false }, actions)
    if (!isOnTop) return

    when (val sheet = actions.sheet) {
        Sheet.Menu -> MenuSheet(browser, settings, actions, onFind = { actions.isFinding = true }, onDismiss = { actions.sheet = null })
        Sheet.Site -> if (tab != null) SiteSheet(browser, settings, tab, actions) { actions.sheet = null }
        is Sheet.Context -> if (tab?.id == sheet.tabId) {
            ContextMenuSheet(browser, settings, tab, sheet.menu) { actions.sheet = null }
        }
        null -> {}
    }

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
