// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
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
import io.github.joynix28.browser.settings.ToolbarPosition
import io.github.joynix28.browser.settings.WaterHeight
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.tabs.TabsState
import io.github.joynix28.browser.ui.page.Page
import io.github.joynix28.browser.ui.page.PageActions
import io.github.joynix28.browser.ui.theme.LocalWater
import io.github.joynix28.browser.ui.water.WaterState
import io.github.joynix28.browser.ui.water.rememberWaterState
import kotlinx.coroutines.flow.flowOf
import kotlin.math.roundToInt

/** Where the user can go from the page. */
interface BrowserActions : ToolbarActions {
    fun open(screen: Screen)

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
    /** Whether the screen above this one begins with water. */
    isUnderWater: Boolean,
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
    val colors = MaterialTheme.colorScheme
    val hasPage = tab != null && !tab.isNewTab && !tab.page.hasCrashed
    val top by animateColorAsState(tab?.edges?.takeIf { hasPage && !isAtTop }?.let { Color(it.top) } ?: colors.surface, label = "top")
    val water = LocalWater.current.deep
    val isHome = tab == null || tab.isNewTab
    val isAllWater = tab?.isPrivate == true || look.home.water == WaterHeight.Full
    val isWaterAtTop = isUnderWater || isOnTop && isHome
    SystemBarIcons(
        top = if (isWaterAtTop) water else if (isOnTop) top else colors.surface,
        bottom = if (isUnderWater || isOnTop && isHome && isAllWater) water else colors.surface,
    )

    // NB: The page only makes room for the keyboard if the user types into the page itself. While the user types an address,
    //     the keyboard goes up and down without the page moving at all.
    val isTypingIntoPage = isOnTop && WindowInsets.isImeVisible
    var isToolbarAway by remember(tab?.id, tab?.url, look.gestures.hidesToolbar) { mutableStateOf(false) }
    // The water comes in from below when there is a new tab, and goes out again when a page opens.
    val tide = remember { Animatable(if (isHome) 1f else 0f) }
    val isWaterThere by remember { derivedStateOf { tide.value > 0f } }
    LaunchedEffect(isHome) { tide.animateTo(if (isHome) 1f else 0f, tween(if (isHome) TIDE_IN else TIDE_OUT, easing = TIDE)) }

    Box(modifier.fillMaxSize().background(if (isFullscreen) Color.Black else colors.surface)) {
        Column(Modifier.fillMaxSize()) {
            if (!isFullscreen) {
                Box(Modifier.fillMaxWidth().background(if (isAtTop) colors.surface else top).windowInsetsTopHeight(WindowInsets.safeDrawing))
                if (isAtTop && !isToolbarAway && !isHome) PageDock(browser, settings, tabs, actions)
            }
            Box(
                Modifier.weight(1f).fillMaxWidth().then(
                    if (isFullscreen) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                ),
            ) {
                PageArea(browser, settings, tab, isOnTop, actions) { isDown -> isToolbarAway = isDown && look.gestures.hidesToolbar }
                if (!isFullscreen && isOnTop && !isHome) Notices(browser, tab, actions, Modifier.align(Alignment.BottomCenter))
            }
            when {
                isFullscreen -> {}
                isFinding && tab?.viewId != null ->
                    Box(Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom))) {
                        FindBar(browser, tab.viewId, onEndFind)
                    }
                isTypingIntoPage -> {
                    LoginSuggestions(browser, tab)
                    // The height that the keyboard ends up with, rather than all those on the way there.
                    Box(Modifier.windowInsetsBottomHeight(WindowInsets.imeAnimationTarget.union(WindowInsets.navigationBars)))
                }
                else -> {
                    if (!isToolbarAway && !isAtTop && !isHome) PageDock(browser, settings, tabs, actions)
                    Box(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }
        }
        if ((isHome || isWaterThere) && !isFullscreen) {
            // The water of a new tab goes up to the edges of the screen, below the clock as well.
            Home(browser, settings, tabs, isOnTop, actions, isAtTop) { tide.value }
        }
    }
}

private const val TIDE_IN = 680
private const val TIDE_OUT = 560
private val TIDE = CubicBezierEasing(0.45f, 0f, 0.2f, 1f)

/** A new tab: what it shows, and the toolbar in front of that. */
@Composable
private fun Home(
    browser: Browser,
    settings: BrowserSettings,
    tabs: TabsState,
    isOnTop: Boolean,
    actions: BrowserActions,
    isAtTop: Boolean,
    tide: () -> Float,
) = Box(Modifier.fillMaxSize()) {
    var dockHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val water = rememberWaterState()
    val isAllWater = tabs.selected?.isPrivate == true || settings.look.home.water == WaterHeight.Full
    HomePage(
        browser,
        settings,
        tabs.selected,
        actions,
        PaddingValues(
            top = if (isAtTop) with(density) { dockHeight.toDp() } else 0.dp,
            bottom = if (isAtTop) 0.dp else with(density) { dockHeight.toDp() },
        ),
        water,
        tide,
    )
    Column(
        Modifier.align(if (isAtTop) Alignment.TopCenter else Alignment.BottomCenter).fillMaxWidth().onSizeChanged { dockHeight = it.height }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(if (isAtTop) WindowInsetsSides.Top else WindowInsetsSides.Bottom))
            .graphicsLayer { alpha = ((tide() - 0.7f) / 0.3f).coerceIn(0f, 1f) },
    ) {
        if (isOnTop) Notices(browser, tabs.selected, actions)
        PageDock(browser, settings, tabs, actions, water.takeIf { isAllWater })
    }
}

/** The toolbar with what there is to know of the selected tab. */
@Composable
private fun PageDock(browser: Browser, settings: BrowserSettings, tabs: TabsState, actions: BrowserActions, water: WaterState? = null) {
    val tab = tabs.selected
    // NB: While the water goes out, its toolbar is still that of a new tab.
    val hasPage = tab != null && !tab.isNewTab && water == null
    val isBookmarked by remember(tab?.url) {
        if (hasPage) browser.database.bookmarks().contains(tab.url) else flowOf(false)
    }.collectAsStateWithLifecycle(false)
    val isPrivate = tab?.isPrivate == true
    Dock(
        ToolbarState(
            address = tab?.address?.takeIf { hasPage },
            isLoading = tab?.page?.isLoading == true,
            canGoBack = tab?.page?.canGoBack == true,
            canGoForward = tab?.page?.canGoForward == true,
            isBookmarked = isBookmarked,
            tabCount = if (isPrivate) tabs.private.size else tabs.regular.size,
            canGoHome = hasPage || settings.look.home.address.isNotEmpty(),
        ),
        actions,
        Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        engine = settings.privateSearchEngine?.takeIf { isPrivate } ?: settings.searchEngine,
        water = water,
    )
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
    val dangers by browser.dangers.state.collectAsStateWithLifecycle()
    val danger = remember(tab?.url, dangers) { tab?.takeUnless(Tab::isNewTab)?.let { dangers.listFor(it.url) } }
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
        // What a new tab shows lies above all of this.
        tab == null || tab.isNewTab -> {}
        tab.page.hasCrashed -> MessagePage(
            stringResource(R.string.page_crashed_title),
            stringResource(if (tab.page.ranOutOfMemory) R.string.page_out_of_memory_text else R.string.page_crashed_text),
            action = stringResource(R.string.action_reload),
            onAction = { browser.tabs.load(tab.id, tab.url) },
        )
        danger != null -> DangerPage(
            danger,
            tab.address.site,
            onLeave = { browser.leaveDangerous(tab) },
            onOpen = { browser.openDangerous(tab) },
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
    return address.connection == PageAddress.Connection.Insecure && !address.isOnLocalNetwork && protection.refusesUnencrypted(host, tab.isPrivate)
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
