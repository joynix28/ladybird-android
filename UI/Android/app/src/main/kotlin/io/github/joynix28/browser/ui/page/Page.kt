package io.github.joynix28.browser.ui.page

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.PageInput
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.ui.PULL_DISTANCE

/** The page of a tab, and what it does with the fingers and the keyboard. */
@Composable
fun Page(
    browser: Browser,
    tab: Tab?,
    isOnTop: Boolean,
    onPull: (Float) -> Unit,
    onEdgesRead: (PageEdges) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentTab by rememberUpdatedState(tab)
    val pullDistance = with(LocalDensity.current) { PULL_DISTANCE.toPx() }
    var view by remember { mutableStateOf<PageView?>(null) }

    AndroidView(
        factory = { context -> PageView(context, browser.engine, browser.tabs::setViewport).also { view = it } },
        modifier = modifier,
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

    DisposableEffect(view) {
        val pageView = view ?: return@DisposableEffect onDispose {}
        var pulledDistance = 0f
        pageView.listener = object : PageView.Listener {
            override fun onLongPress(x: Float, y: Float): Boolean {
                val viewId = currentTab?.viewId ?: return false
                // The engine tells what is there, from which the browser makes the menu.
                browser.engine.commands.openContextMenu(viewId, x, y)
                return false
            }

            override fun onSelectText(touch: PageInput.Touch, x: Float, y: Float) {
                currentTab?.viewId?.let { browser.engine.commands.selectText(it, touch, x, y) }
            }

            override fun onPull(distance: Float) {
                pulledDistance = distance
                onPull(distance)
            }

            override fun onEdgesRead(edges: PageEdges) = onEdgesRead(edges)

            override fun onPullEnd(isCanceled: Boolean) {
                if (!isCanceled && pulledDistance >= pullDistance) {
                    currentTab?.viewId?.let { browser.engine.commands.reload(it) }
                }
                pulledDistance = 0f
                onPull(0f)
            }
        }
        onDispose { pageView.listener = null }
    }

    LaunchedEffect(view, isOnTop) { if (!isOnTop) view?.putKeyboardAway() }
    val shownFrameOf by browser.engine.shownFrameOf.collectAsStateWithLifecycle()
    LaunchedEffect(view, shownFrameOf, tab?.url) { view?.onPageChanged() }
    LaunchedEffect(view) {
        val pageView = view ?: return@LaunchedEffect
        browser.engine.events.collect { event ->
            val viewId = currentTab?.viewId ?: return@collect
            when (event) {
                is EngineEvent.InputMethodChanged -> if (event.viewId == viewId) pageView.onInputMethodChanged(event.state)
                is EngineEvent.AccessibilityTree -> if (event.viewId == viewId) pageView.onAccessibilityTree(event.nodes)
                is EngineEvent.AccessibilityTreeChanged -> if (event.viewId == viewId) pageView.onAccessibilityTreeChanged()
                is EngineEvent.LoadFinished -> if (event.viewId == viewId) {
                    pageView.onPageChanged()
                    if (pageView.isAccessibilityNeeded) pageView.onAccessibilityTreeChanged()
                }
                else -> {}
            }
        }
    }
}
