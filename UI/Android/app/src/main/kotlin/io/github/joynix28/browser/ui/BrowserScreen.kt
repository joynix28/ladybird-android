package io.github.joynix28.browser.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.Engine
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Protection
import io.github.joynix28.browser.settings.ToolbarButton
import io.github.joynix28.browser.settings.ToolbarPosition
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.tabs.TabsState
import io.github.joynix28.browser.ui.page.Page
import io.github.joynix28.browser.ui.page.PageEdges
import io.github.joynix28.browser.ui.theme.LocalLook
import io.github.joynix28.browser.ui.theme.pill
import kotlinx.coroutines.flow.flowOf
import kotlin.math.roundToInt

/** Where the user can go from the page. */
interface BrowserActions {
    fun editAddress()

    fun showTabs()

    fun showMenu()

    fun showSite()

    fun open(screen: Screen)

    /** Does what a button of the toolbar is for. */
    fun choose(button: ToolbarButton)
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

    BackHandler(enabled = isFullscreen) { tab?.viewId?.let(browser.engine.commands::exitFullscreen) }
    BackHandler(enabled = !isFullscreen && !isFinding && tab != null && (tab.page.canGoBack || tab.openedFrom != null)) {
        if (tab == null) return@BackHandler
        if (tab.page.canGoBack) tab.viewId?.let(browser.engine.commands::goBack) else browser.tabs.close(tab.id)
    }
    BackHandler(enabled = isFinding, onBack = onEndFind)

    val toolbar: @Composable () -> Unit = {
        if (!isFullscreen) {
            if (isFinding && tab?.viewId != null) {
                FindBar(browser, tab.viewId, onEndFind)
            } else {
                PageToolbar(browser, tabs, actions)
            }
        }
    }
    var edges by remember(tab?.id, tab?.viewId) { mutableStateOf<PageEdges?>(null) }
    val surface = MaterialTheme.colorScheme.surface
    val hasPage = tab != null && !tab.isNewTab && !tab.page.hasCrashed
    val top by animateColorAsState(edges?.takeIf { hasPage }?.let { Color(it.top) } ?: surface, label = "top")
    val bottom by animateColorAsState(edges?.takeIf { hasPage }?.let { Color(it.bottom) } ?: surface, label = "bottom")
    SystemBarIcons(if (isOnTop) top else surface, if (isOnTop) bottom else surface)
    Column(
        modifier.fillMaxSize().drawBehind {
            drawRect(if (isFullscreen) Color.Black else top)
            drawRect(if (isFullscreen) Color.Black else bottom, topLeft = Offset(0f, size.height / 2))
        },
    ) {
        val isAtTop = settings.look.toolbar.position == ToolbarPosition.Top
        if (isAtTop) {
            ToolbarArea(WindowInsetsSides.Top + WindowInsetsSides.Horizontal, WindowInsets.safeDrawing, toolbar)
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().then(
                if (isFullscreen) {
                    Modifier
                } else {
                    val sides = if (isAtTop) WindowInsetsSides.Horizontal else WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(sides))
                },
            ),
        ) {
            PageArea(browser, settings, tab, isOnTop, actions, onEdgesRead = { edges = it })
        }
        if (isAtTop) {
            Box(Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom)))
        } else {
            ToolbarArea(
                WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
                WindowInsets.safeDrawing.union(WindowInsets.ime),
                toolbar,
            )
        }
    }
}

@Composable
private fun ToolbarArea(sides: WindowInsetsSides, insets: WindowInsets, content: @Composable () -> Unit) =
    // What a new tab has in its background goes on behind the toolbar.
    Box(Modifier.zIndex(1f)) { ToolbarBackground(Modifier.windowInsetsPadding(insets.only(sides)), content) }

/** What the toolbar is on: the edge of the screen, or a shape of its own. */
@Composable
fun ToolbarBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val look = LocalLook.current
    if (!look.toolbar.isFloating) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) { Box(Modifier.fillMaxWidth().then(modifier)) { content() } }
        return
    }
    Box(Modifier.fillMaxWidth().then(modifier).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Box(Modifier.glass(look.corners.pill, elevation = 20.dp)) { content() }
    }
}

/** The toolbar for the page of the selected tab. */
@Composable
private fun PageToolbar(browser: Browser, tabs: TabsState, actions: BrowserActions) {
    val tab = tabs.selected
    val hasPage = tab != null && !tab.isNewTab
    val isBookmarked by remember(tab?.url) {
        if (hasPage) browser.database.bookmarks().contains(tab.url) else flowOf(false)
    }.collectAsStateWithLifecycle(false)
    val siblings = if (tab?.isPrivate == true) tabs.private else tabs.regular
    val commands = browser.engine.commands
    Toolbar(
        state = ToolbarState(
            address = tab?.address?.takeIf { hasPage },
            isLoading = tab?.page?.isLoading == true,
            canGoBack = tab?.page?.canGoBack == true,
            canGoForward = tab?.page?.canGoForward == true,
            isBookmarked = isBookmarked,
            tabCount = siblings.size,
        ),
        addressActions = object : AddressActions {
            override fun edit() = actions.editAddress()

            override fun showSite() = actions.showSite()

            override fun reload() {
                tab?.viewId?.let { commands.reload(it) }
            }

            override fun stop() {
                tab?.viewId?.let(commands::stop)
            }

            override fun goToNeighbor(offset: Int) {
                siblings.getOrNull(siblings.indexOf(tab) + offset)?.let { browser.tabs.select(it.id) }
            }
        },
        onButton = { button ->
            when (button) {
                ToolbarButton.Bookmark -> if (tab != null) browser.toggleBookmark(tab.url, tab.title, isBookmarked)
                else -> actions.choose(button)
            }
        },
    )
}

@Composable
private fun PageArea(
    browser: Browser,
    settings: BrowserSettings,
    tab: Tab?,
    isOnTop: Boolean,
    actions: BrowserActions,
    onEdgesRead: (PageEdges) -> Unit,
) {
    val status by browser.engine.status.collectAsStateWithLifecycle()
    val shownFrameOf by browser.engine.shownFrameOf.collectAsStateWithLifecycle()
    var pulledDistance by remember { mutableFloatStateOf(0f) }

    // NB: The surface stays where it is for as long as the browser is on the screen, as making one takes time. What the
    //     browser itself has to show covers it.
    Page(
        browser = browser,
        tab = tab,
        isOnTop = isOnTop,
        onPull = { pulledDistance = it },
        onEdgesRead = onEdgesRead,
        modifier = Modifier.fillMaxSize(),
    )
    val failure = status as? Engine.Status.Failed
    when {
        failure != null -> EngineFailure(failure)
        status == Engine.Status.Stopped -> EngineStopped(browser.engine::restart)
        tab == null || tab.isNewTab -> NewTabPage(browser, tab, actions)
        tab.page.hasCrashed -> PageCrash(tab) { browser.tabs.load(tab.id, tab.url) }
        isRefused(tab, settings.protection) -> RefusedPage(
            tab,
            onUseHttps = { browser.tabs.load(tab.id, tab.url.replaceFirst("http://", "https://")) },
            onAllow = {
                val host = tab.address.host
                if (host != null) browser.changeProtection(tab) { it.copy(unencryptedSites = it.unencryptedSites + host) }
            },
        )
        tab.viewId == null || shownFrameOf != tab.viewId -> PageCover(tab)
    }
    PullToRefreshIndicator(pulledDistance)
}

/** Stands in for a page whose first frame is not there yet. */
@Composable
private fun PageCover(tab: Tab) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        ContainedLoadingIndicator()
        Text(
            tab.address.site,
            Modifier.padding(horizontal = 32.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun isRefused(tab: Tab, protection: Protection): Boolean {
    val address = tab.address
    val host = address.host ?: return false
    return address.connection == PageAddress.Connection.Insecure && !address.isOnLocalNetwork && protection.refusesUnencrypted(host)
}

/** Stands in for a page that is not encrypted, for a user who does not want any such page. */
@Composable
private fun RefusedPage(tab: Tab, onUseHttps: () -> Unit, onAllow: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        BrowserIcon(R.drawable.ic_no_encryption, null, Modifier.size(48.dp), MaterialTheme.colorScheme.tertiary)
        Text(
            stringResource(R.string.refused_title),
            style = MaterialTheme.typography.headlineSmallEmphasized,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.refused_text, tab.address.site),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onUseHttps) { Text(stringResource(R.string.refused_use_https)) }
        TextButton(onClick = onAllow) { Text(stringResource(R.string.refused_allow)) }
    }
}

@Composable
private fun PageCrash(tab: Tab, onReload: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        BrowserIcon(R.drawable.ic_warning, null, Modifier.size(48.dp), MaterialTheme.colorScheme.tertiary)
        Text(
            stringResource(R.string.page_crashed_title),
            style = MaterialTheme.typography.headlineSmallEmphasized,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(if (tab.page.ranOutOfMemory) R.string.page_out_of_memory_text else R.string.page_crashed_text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onReload) { Text(stringResource(R.string.action_reload)) }
    }
}

@Composable
private fun EngineStopped(onRestart: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        BrowserIcon(R.drawable.ic_reset, null, Modifier.size(48.dp), MaterialTheme.colorScheme.primary)
        Text(
            stringResource(R.string.engine_stopped_title),
            style = MaterialTheme.typography.headlineSmallEmphasized,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.engine_stopped_text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onRestart, Modifier.testTag("engine_restart")) { Text(stringResource(R.string.engine_restart)) }
    }
}

@Composable
private fun EngineFailure(failure: Engine.Status.Failed) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        BrowserIcon(R.drawable.ic_warning, null, Modifier.size(48.dp), MaterialTheme.colorScheme.tertiary)
        Text(
            stringResource(R.string.engine_failed_title),
            style = MaterialTheme.typography.headlineSmallEmphasized,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.engine_failed_text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        // What the developers need to know of it, as the user can only pass it on.
        Text(
            failure.reason,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Comes down from the top as the finger pulls the page. Letting go after enough of that loads the page again. */
@Composable
private fun PullToRefreshIndicator(distance: Float) {
    if (distance <= 0f) return
    val density = LocalDensity.current
    val progress = (distance / with(density) { PULL_DISTANCE.toPx() }).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        ContainedLoadingIndicator(
            progress = { progress },
            modifier = Modifier.offset { IntOffset(0, (with(density) { 72.dp.toPx() } * progress).roundToInt()) },
        )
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
