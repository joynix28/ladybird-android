package io.github.joynix28.browser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.Engine
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.ToolbarPosition
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.ui.page.Page
import kotlin.math.roundToInt

/** Where the user can go from the page. */
interface BrowserActions {
    fun editAddress()

    fun showTabs()

    fun showMenu()

    fun showSite()

    fun open(screen: Screen)
}

/** The page of the selected tab, with the toolbar. */
@Composable
fun BrowserScreen(
    browser: Browser,
    settings: BrowserSettings,
    isFinding: Boolean,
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
                Toolbar(tab, tabCount = if (tab?.isPrivate == true) tabs.private.size else tabs.regular.size, browser, actions)
            }
        }
    }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        val isAtTop = settings.toolbarPosition == ToolbarPosition.Top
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
            PageArea(browser, tab, actions)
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
private fun ToolbarArea(sides: WindowInsetsSides, insets: WindowInsets, content: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Box(Modifier.fillMaxWidth().windowInsetsPadding(insets.only(sides))) { content() }
    }
}

@Composable
private fun PageArea(browser: Browser, tab: Tab?, actions: BrowserActions) {
    val status by browser.engine.status.collectAsStateWithLifecycle()
    val shownFrameOf by browser.engine.shownFrameOf.collectAsStateWithLifecycle()
    var pulledDistance by remember { mutableFloatStateOf(0f) }

    // NB: The surface stays where it is for as long as the browser is on the screen, as making one takes time. What the
    //     browser itself has to show covers it.
    Page(
        browser = browser,
        tab = tab,
        onPull = { pulledDistance = it },
        modifier = Modifier.fillMaxSize(),
    )
    val failure = status as? Engine.Status.Failed
    when {
        failure != null -> EngineFailure(failure)
        tab == null || tab.isNewTab -> NewTabPage(browser, tab, actions)
        tab.page.hasCrashed -> PageCrash(tab) { browser.tabs.load(tab.id, tab.url) }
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

@Composable
private fun Toolbar(tab: Tab?, tabCount: Int, browser: Browser, actions: BrowserActions) {
    Column {
        // NB: The engine does not tell how much of a page is there, so this only shows that it loads.
        AnimatedVisibility(tab?.page?.isLoading == true, enter = expandVertically(), exit = shrinkVertically()) {
            LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        }
        Row(
            Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tab != null && !tab.isNewTab) {
                IconButton(
                    onClick = { tab.viewId?.let(browser.engine.commands::goBack) },
                    enabled = tab.page.canGoBack,
                ) {
                    BrowserIcon(R.drawable.ic_arrow_back, stringResource(R.string.action_back))
                }
            }
            AddressField(tab, browser, actions, Modifier.weight(1f))
            TabsButton(tabCount, actions::showTabs)
            IconButton(onClick = actions::showMenu, Modifier.testTag("menu")) {
                BrowserIcon(R.drawable.ic_more, stringResource(R.string.action_menu))
            }
        }
    }
}

@Composable
private fun AddressField(tab: Tab?, browser: Browser, actions: BrowserActions, modifier: Modifier) {
    val isEmpty = tab == null || tab.isNewTab
    val editLabel = stringResource(R.string.address_edit)
    Surface(
        modifier = modifier.height(48.dp).padding(horizontal = 4.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isEmpty) {
                BrowserIcon(
                    R.drawable.ic_search,
                    null,
                    Modifier.padding(start = 16.dp).size(20.dp),
                    MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                ConnectionButton(tab.address, actions::showSite)
            }
            Text(
                text = if (isEmpty) stringResource(R.string.address_hint) else tab.address.site,
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .clickable(onClickLabel = editLabel, onClick = actions::editAddress)
                    .padding(start = if (isEmpty) 12.dp else 0.dp, top = 12.dp, bottom = 12.dp)
                    .testTag("address"),
                style = MaterialTheme.typography.bodyLarge,
                color = if (isEmpty) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                // The end of a host says whose it is, so what does not fit is left out at its start.
                overflow = TextOverflow.StartEllipsis,
            )
            if (!isEmpty && tab.viewId != null) {
                val viewId = tab.viewId
                if (tab.page.isLoading) {
                    IconButton(onClick = { browser.engine.commands.stop(viewId) }) {
                        BrowserIcon(R.drawable.ic_close, stringResource(R.string.action_stop), Modifier.size(20.dp))
                    }
                } else {
                    IconButton(onClick = { browser.engine.commands.reload(viewId) }) {
                        BrowserIcon(R.drawable.ic_refresh, stringResource(R.string.action_reload), Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionButton(address: PageAddress, onClick: () -> Unit) {
    val (icon, description) = when (address.connection) {
        PageAddress.Connection.Secure -> R.drawable.ic_lock to R.string.connection_secure
        PageAddress.Connection.Insecure -> R.drawable.ic_lock_open to R.string.connection_insecure
        PageAddress.Connection.Local, PageAddress.Connection.Browser -> R.drawable.ic_info to R.string.connection_browser
    }
    val isInsecure = address.connection == PageAddress.Connection.Insecure
    IconButton(onClick) {
        BrowserIcon(
            icon,
            stringResource(description),
            Modifier.size(18.dp),
            if (isInsecure) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TabsButton(count: Int, onClick: () -> Unit) {
    val description = pluralStringResource(R.plurals.tabs_count, count, count)
    IconButton(onClick, Modifier.testTag("tabs").semantics { contentDescription = description }) {
        Box(contentAlignment = Alignment.Center) {
            BrowserIcon(R.drawable.ic_stop, null, Modifier.size(28.dp))
            Text(
                if (count > 99) "99+" else count.toString(),
                style = MaterialTheme.typography.labelSmallEmphasized,
            )
        }
    }
}
