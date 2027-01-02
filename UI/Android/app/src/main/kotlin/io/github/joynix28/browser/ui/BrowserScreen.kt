package io.github.joynix28.browser.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.BROWSER_WINDOW
import io.github.joynix28.browser.engine.ContextMenu
import io.github.joynix28.browser.engine.Engine
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Protection
import io.github.joynix28.browser.settings.ToolbarLayout
import io.github.joynix28.browser.settings.ToolbarPosition
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.tabs.TabsState
import io.github.joynix28.browser.ui.page.Page
import io.github.joynix28.browser.ui.page.PageActions
import kotlinx.coroutines.flow.flowOf
import kotlin.math.roundToInt

/** Where the user can go from the page. */
interface BrowserActions : ToolbarActions {
    fun open(screen: Screen)

    fun find()

    fun goHome()

    /** Shows what there is to do with something on the page, such as a link. */
    fun showMenuOf(tab: Tab, menu: ContextMenu)

    /** Finds something on the web, in a tab of its own. */
    fun search(text: String)
}

/** The page of the selected tab, with the toolbar. */
@Composable
fun BrowserScreen(
    browser: Browser,
    settings: BrowserSettings,
    isFinding: Boolean,
    isOnTop: Boolean,
    onEndFind: () -> Unit,
    actions: BrowserActions,
    modifier: Modifier = Modifier,
) {
    val tabs by browser.tabs.state.collectAsStateWithLifecycle()
    val tab = tabs.selected
    val isFullscreen = tab?.isFullscreen == true
    val commands = browser.engine.commands

    BackHandler(enabled = isFullscreen) { tab?.viewId?.let(commands::exitFullscreen) }
    BackHandler(enabled = !isFullscreen && !isFinding && tab != null && (tab.page.canGoBack || tab.openedFrom != null)) {
        if (tab == null) return@BackHandler
        if (tab.page.canGoBack) tab.viewId?.let(commands::goBack) else browser.tabs.close(tab.id)
    }
    BackHandler(enabled = isFinding, onBack = onEndFind)

    val look = settings.look
    val isAtTop = look.toolbarPosition == ToolbarPosition.Top
    val isExpanded = look.toolbarLayout == ToolbarLayout.Expanded
    val colors = MaterialTheme.colorScheme
    val hasPage = tab != null && !tab.isNewTab && !tab.page.hasCrashed
    val top by animateColorAsState(tab?.edges?.takeIf { hasPage && !isAtTop }?.let { Color(it.top) } ?: colors.surface, label = "top")
    SystemBarIcons(if (isOnTop) top else colors.surface, colors.surface)

    // NB: The page only makes room for the keyboard if the user types into the page itself. While the user types an address,
    //     the keyboard goes up and down without the page moving at all.
    val isTypingIntoPage = isOnTop && WindowInsets.isImeVisible
    var isToolbarAway by remember(tab?.id, tab?.url, look.gestures.hidesToolbar) { mutableStateOf(false) }

    Column(modifier.fillMaxSize().background(if (isFullscreen) Color.Black else colors.surface)) {
        if (!isFullscreen) {
            Box(Modifier.fillMaxWidth().background(if (isAtTop) colors.surface else top).windowInsetsTopHeight(WindowInsets.safeDrawing))
            if (isAtTop && !isToolbarAway) {
                ToolbarRows(browser, tabs, actions, hasAddress = true, hasButtons = false)
                LoadingLine(tab?.page?.isLoading == true)
            }
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().then(
                if (isFullscreen) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            ),
        ) {
            PageArea(browser, settings, tab, isOnTop, actions) { isDown -> isToolbarAway = isDown && look.gestures.hidesToolbar }
            if (!isFullscreen && isOnTop) Notices(browser, tab, actions, Modifier.align(Alignment.BottomCenter))
        }
        when {
            isFullscreen -> {}
            isFinding && tab?.viewId != null -> Box(Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom))) {
                FindBar(browser, tab.viewId, onEndFind)
            }
            isTypingIntoPage -> {
                LoginSuggestions(browser, tab)
                // The height that the keyboard ends up with, rather than all those on the way there.
                Box(Modifier.windowInsetsBottomHeight(WindowInsets.imeAnimationTarget.union(WindowInsets.navigationBars)))
            }
            else -> {
                if (!isAtTop) LoadingLine(tab?.page?.isLoading == true)
                if (!isToolbarAway && (!isAtTop || isExpanded)) {
                    ToolbarRows(browser, tabs, actions, hasAddress = !isAtTop, hasButtons = isExpanded)
                }
                Box(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
    }
}

@Composable
private fun ToolbarRows(browser: Browser, tabs: TabsState, actions: BrowserActions, hasAddress: Boolean, hasButtons: Boolean) {
    val tab = tabs.selected
    val hasPage = tab != null && !tab.isNewTab
    val isBookmarked by remember(tab?.url) {
        if (hasPage) browser.database.bookmarks().contains(tab.url) else flowOf(false)
    }.collectAsStateWithLifecycle(false)
    val siblings = if (tab?.isPrivate == true) tabs.private else tabs.regular
    val state = ToolbarState(
        address = tab?.address?.takeIf { hasPage },
        isLoading = tab?.page?.isLoading == true,
        canGoBack = tab?.page?.canGoBack == true,
        canGoForward = tab?.page?.canGoForward == true,
        isBookmarked = isBookmarked,
        tabCount = siblings.size,
    )
    Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        if (hasAddress) AddressRow(state, actions)
        if (hasButtons) ButtonRow(state, actions)
    }
}

/**
 * The line between the page and the toolbar, along which a light goes while a page loads.
 *
 * NB: The engine does not tell how much of a page is there, so this only shows that it loads.
 */
@Composable
private fun LoadingLine(isLoading: Boolean) {
    Box(Modifier.fillMaxWidth().height(2.dp), contentAlignment = Alignment.Center) {
        if (isLoading) {
            val label = stringResource(R.string.page_loading)
            LinearProgressIndicator(
                Modifier.fillMaxSize().semantics { contentDescription = label },
                trackColor = MaterialTheme.colorScheme.outlineVariant,
                strokeCap = StrokeCap.Butt,
                gapSize = 0.dp,
            )
        } else {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun PageArea(
    browser: Browser,
    settings: BrowserSettings,
    tab: Tab?,
    isOnTop: Boolean,
    actions: BrowserActions,
    onScroll: (isDown: Boolean) -> Unit,
) {
    val status by browser.engine.status.collectAsStateWithLifecycle()
    val shownFramesOf by browser.engine.shownFramesOf.collectAsStateWithLifecycle()
    var pulledDistance by remember { mutableFloatStateOf(0f) }

    // NB: The surface stays where it is for as long as the browser is on the screen, as making one takes time. What the
    //     browser itself has to show covers it.
    Page(
        browser = browser,
        tab = tab,
        isOnTop = isOnTop,
        pullsToReload = settings.look.gestures.pullsToReload,
        actions = object : PageActions {
            override fun onPull(distance: Float) {
                pulledDistance = distance
            }

            override fun onScroll(isDown: Boolean) = onScroll(isDown)

            override fun onMenu(menu: ContextMenu) {
                if (tab != null) actions.showMenuOf(tab, menu)
            }

            override fun onSearch(text: String) = actions.search(text)
        },
        modifier = Modifier.fillMaxSize(),
    )
    val failure = status as? Engine.Status.Failed
    when {
        failure != null -> MessagePage(
            stringResource(R.string.engine_failed_title),
            stringResource(R.string.engine_failed_text),
            detail = failure.reason,
        )
        status == Engine.Status.Stopped -> MessagePage(
            stringResource(R.string.engine_stopped_title),
            stringResource(R.string.engine_stopped_text),
            action = stringResource(R.string.engine_restart),
            onAction = browser.engine::restart,
        )
        tab == null || tab.isNewTab -> HomePage(browser, settings, tab, actions)
        tab.page.hasCrashed -> MessagePage(
            stringResource(R.string.page_crashed_title),
            stringResource(if (tab.page.ranOutOfMemory) R.string.page_out_of_memory_text else R.string.page_crashed_text),
            action = stringResource(R.string.action_reload),
            onAction = { browser.tabs.load(tab.id, tab.url) },
        )
        isRefused(tab, settings.protection) -> MessagePage(
            stringResource(R.string.refused_title),
            stringResource(R.string.refused_text, tab.address.site),
            action = stringResource(R.string.refused_use_https),
            onAction = { browser.tabs.load(tab.id, tab.url.replaceFirst("http://", "https://")) },
            otherAction = stringResource(R.string.refused_allow),
            onOtherAction = {
                val host = tab.address.host
                if (host != null) browser.changeProtection(tab) { it.copy(unencryptedSites = it.unencryptedSites + host) }
            },
        )
        // Nothing is there of the page yet, so there is nothing to see but its background.
        tab.viewId == null || shownFramesOf[BROWSER_WINDOW] != tab.viewId ->
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
    }
    PullToReload(pulledDistance)
}

private fun isRefused(tab: Tab, protection: Protection): Boolean {
    val address = tab.address
    val host = address.host ?: return false
    return address.connection == PageAddress.Connection.Insecure && !address.isOnLocalNetwork && protection.refusesUnencrypted(host)
}

/** Comes down from the top as the finger pulls the page. Letting go after enough of that loads the page again. */
@Composable
private fun PullToReload(distance: Float) {
    if (distance <= 0f) return
    val density = LocalDensity.current
    val progress = (distance / with(density) { PULL_DISTANCE.toPx() }).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Surface(
            Modifier.offset { IntOffset(0, (with(density) { 56.dp.toPx() } * progress).roundToInt()) }.size(40.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 3.dp,
        ) {
            BrowserIcon(
                R.drawable.ic_refresh,
                null,
                Modifier.padding(9.dp).rotate(progress * 300f),
                if (progress >= 1f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

val PULL_DISTANCE = 120.dp

/** Has the icons of the system stand out from what is behind them. */
@Composable
private fun SystemBarIcons(top: Color, bottom: Color) {
    val window = LocalActivity.current?.window ?: return
    val isTopLight = top.luminance() > LIGHT
    val isBottomLight = bottom.luminance() > LIGHT
    LaunchedEffect(window, isTopLight, isBottomLight) {
        WindowCompat.getInsetsController(window, window.decorView).run {
            isAppearanceLightStatusBars = isTopLight
            isAppearanceLightNavigationBars = isBottomLight
        }
    }
}

private const val LIGHT = 0.4f
