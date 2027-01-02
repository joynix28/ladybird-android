// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui.page

import android.content.ActivityNotFoundException
import android.content.Intent
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.engine.BROWSER_WINDOW
import io.github.joynix28.browser.engine.ContextMenu
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.PageInput
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.ui.PULL_DISTANCE
import io.github.joynix28.browser.ui.share
import kotlin.math.abs

/** What a page has the rest of the browser do. */
interface PageActions {
    fun onPull(distance: Float) {}

    /** The finger moves the page, down or up. */
    fun onScroll(isDown: Boolean) {}

    /** The user wants to do something with what is at a place of the page. */
    fun onMenu(menu: ContextMenu) {}

    /** The user wants to find something on the web. */
    fun onSearch(text: String) {}
}

/** The page of a tab, and what it does with the fingers and the keyboard. */
@Composable
fun Page(
    browser: Browser,
    tab: Tab?,
    isOnTop: Boolean,
    pullsToReload: Boolean,
    actions: PageActions,
    modifier: Modifier = Modifier,
    window: Int = BROWSER_WINDOW,
) {
    val context = LocalContext.current
    val currentTab by rememberUpdatedState(tab)
    val currentActions by rememberUpdatedState(actions)
    val pulls by rememberUpdatedState(pullsToReload)
    val pullDistance = with(LocalDensity.current) { PULL_DISTANCE.toPx() }
    val scrollSlop = with(LocalDensity.current) { SCROLL_SLOP.toPx() }
    var view by remember { mutableStateOf<PageView?>(null) }
    val selector = remember { TextSelector(browser.engine.commands) }

    Box(modifier) {
        AndroidView(
            factory = { PageView(it, browser.engine, window) { size -> browser.tabs.setViewport(size, window) }.also { made -> view = made } },
            modifier = Modifier.fillMaxSize(),
            update = { pageView ->
                val isShown = tab != null && !tab.isNewTab
                pageView.viewId = if (isShown) tab.viewId else null
                pageView.pixelRatio = tab?.let(browser.tabs::viewportOf)?.devicePixelRatio?.toFloat()
                    ?: pageView.resources.displayMetrics.density
                // A screen reader must not read a page that something else covers.
                pageView.importantForAccessibility =
                    if (isShown) View.IMPORTANT_FOR_ACCESSIBILITY_YES else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            },
        )
        val viewId = tab?.viewId
        val pageView = view
        if (isOnTop && viewId != null && !tab.isNewTab && pageView != null) {
            SelectionOverlay(
                selector,
                viewId,
                pageView,
                onAction = { action ->
                    val commands = browser.engine.commands
                    when (action) {
                        TextAction.Cut -> commands.cut(viewId)
                        TextAction.Copy -> commands.copy(viewId)
                        TextAction.Paste -> commands.paste(viewId)
                        TextAction.SelectAll -> {
                            commands.selectAll(viewId)
                            commands.requestSelection(viewId)
                        }
                        TextAction.Share -> selector.withText(viewId) { text ->
                            share(context, text, "")
                            selector.clear()
                        }
                        TextAction.Search -> selector.withText(viewId) { text ->
                            currentActions.onSearch(text)
                            selector.clear()
                        }
                    }
                    if (action == TextAction.Copy || action == TextAction.Cut || action == TextAction.Paste) selector.clear()
                },
                onSend = { intent, _ ->
                    selector.withText(viewId) { text ->
                        try {
                            context.startActivity(intent.putExtra(Intent.EXTRA_PROCESS_TEXT, text.take(MAXIMUM_SENT_TEXT)))
                        } catch (_: ActivityNotFoundException) {
                            // The application is gone by now.
                        }
                        selector.clear()
                    }
                },
            )
        }
    }

    DisposableEffect(view) {
        val pageView = view ?: return@DisposableEffect onDispose {}
        pageView.listener = PageListener(browser, selector, { currentTab?.viewId }, { currentActions }, { pulls }, pullDistance, scrollSlop)
        onDispose { pageView.listener = null }
    }

    LaunchedEffect(view, isOnTop) { if (!isOnTop) view?.putKeyboardAway() }
    LaunchedEffect(tab?.viewId, tab?.url) { selector.clear() }
    LaunchedEffect(view) {
        val pageView = view ?: return@LaunchedEffect
        browser.engine.events.collect { event ->
            val viewId = currentTab?.viewId ?: return@collect
            when (event) {
                is EngineEvent.InputMethodChanged -> if (event.viewId == viewId) {
                    pageView.onInputMethodChanged(event.state)
                    selector.onState(event.state)
                }
                is EngineEvent.ContextMenuRequested -> if (event.viewId == viewId) {
                    if (!selector.onMenu(viewId, event.menu) && !event.menu.isEmpty) currentActions.onMenu(event.menu)
                }
                is EngineEvent.AccessibilityTree -> if (event.viewId == viewId) pageView.onAccessibilityTree(event.nodes)
                is EngineEvent.AccessibilityTreeChanged -> if (event.viewId == viewId) pageView.onAccessibilityTreeChanged()
                is EngineEvent.LoadFinished ->
                    if (event.viewId == viewId && pageView.isAccessibilityNeeded) pageView.onAccessibilityTreeChanged()
                else -> {}
            }
        }
    }
}

/** Does what the fingers ask for on a page. */
private class PageListener(
    private val browser: Browser,
    private val selector: TextSelector,
    private val viewId: () -> Long?,
    private val actions: () -> PageActions,
    private val pullsToReload: () -> Boolean,
    private val pullDistance: Float,
    private val scrollSlop: Float,
) : PageView.Listener {
    private var pulledDistance = 0f

    /** How far the page went in one direction. */
    private var scrolledDistance = 0f

    override fun onLongPress(x: Float, y: Float): Boolean {
        selector.onLongPress(viewId() ?: return false, x, y)
        return true
    }

    override fun onSelectText(touch: PageInput.Touch, x: Float, y: Float) = selector.onDrag(touch, x, y)

    override fun onPull(distance: Float) {
        if (!pullsToReload()) return
        pulledDistance = distance
        actions().onPull(distance)
    }

    override fun onPullEnd(isCanceled: Boolean) {
        if (!isCanceled && pulledDistance >= pullDistance) viewId()?.let { browser.engine.commands.reload(it) }
        pulledDistance = 0f
        actions().onPull(0f)
    }

    override fun onScroll(deltaY: Float) {
        viewId()?.let { selector.setScrolling(it, isScrolling = true) }
        if (deltaY * scrolledDistance < 0) scrolledDistance = 0f
        scrolledDistance += deltaY
        if (abs(scrolledDistance) >= scrollSlop) actions().onScroll(isDown = scrolledDistance > 0)
    }

    override fun onScrollEnd() {
        scrolledDistance = 0f
        viewId()?.let { selector.setScrolling(it, isScrolling = false) }
    }
}

private val SCROLL_SLOP = 24.dp
private const val MAXIMUM_SENT_TEXT = 50_000
