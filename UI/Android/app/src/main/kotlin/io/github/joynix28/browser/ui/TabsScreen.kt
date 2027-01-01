package io.github.joynix28.browser.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FabPosition
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.ButtonPlace
import io.github.joynix28.browser.settings.TabsLayout
import io.github.joynix28.browser.settings.ToolbarPosition
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.ui.theme.LocalLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.absoluteValue

/** What the user does with the tabs. */
interface TabsActions {
    fun select(id: Long)

    fun close(id: Long)

    fun openNewTab()
}

/** All open tabs, the way that the user wants to see them. */
@Composable
fun TabsScreen(
    browser: Browser,
    showsPrivate: Boolean,
    onShowPrivate: (Boolean) -> Unit,
    onCustomize: () -> Unit,
    onClose: () -> Unit,
) {
    val state by browser.tabs.state.collectAsStateWithLifecycle()
    val closed by browser.tabs.closed.collectAsStateWithLifecycle()
    val icons by browser.icons.collectAsStateWithLifecycle()
    TabsOverview(
        tabs = if (showsPrivate) state.private else state.regular,
        selectedId = state.selectedId,
        icons = icons,
        showsPrivate = showsPrivate,
        onShowPrivate = onShowPrivate,
        actions = object : TabsActions {
            override fun select(id: Long) {
                browser.tabs.select(id)
                onClose()
            }

            override fun close(id: Long) = browser.tabs.close(id)

            override fun openNewTab() {
                browser.tabs.open(url = null, isPrivate = showsPrivate)
                onClose()
            }
        },
        onBack = onClose,
        menu = { isOpen, onDismiss ->
            DropdownMenu(isOpen, onDismissRequest = onDismiss) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.tabs_reopen)) },
                    leadingIcon = { BrowserIcon(R.drawable.ic_undo, null) },
                    enabled = closed.isNotEmpty(),
                    onClick = {
                        onDismiss()
                        browser.tabs.reopenClosedTab()
                        onClose()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.tabs_close_all)) },
                    leadingIcon = { BrowserIcon(R.drawable.ic_clear_all, null) },
                    enabled = if (showsPrivate) state.private.isNotEmpty() else state.regular.isNotEmpty(),
                    onClick = {
                        onDismiss()
                        browser.tabs.closeAll(showsPrivate)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.studio_open)) },
                    leadingIcon = { BrowserIcon(R.drawable.ic_brush, null) },
                    onClick = {
                        onDismiss()
                        onCustomize()
                    },
                )
            }
        },
    )
}

@Composable
fun TabsOverview(
    tabs: List<Tab>,
    selectedId: Long?,
    icons: Map<String, ByteArray>,
    showsPrivate: Boolean,
    onShowPrivate: (Boolean) -> Unit,
    actions: TabsActions,
    onBack: () -> Unit,
    menu: @Composable (isOpen: Boolean, onDismiss: () -> Unit) -> Unit,
) {
    val look = LocalLook.current.tabs
    val sorted = if (look.newestFirst) tabs.sortedByDescending(Tab::lastUsed) else tabs
    val newTabLabel = stringResource(if (showsPrivate) R.string.action_new_private_tab else R.string.action_new_tab)
    val bar: @Composable () -> Unit = {
        TabsBar(showsPrivate, onShowPrivate, onBack, menu, isAtBottom = look.barPosition == ToolbarPosition.Bottom) {
            if (look.newTabButton == ButtonPlace.Top) {
                IconButton(onClick = actions::openNewTab, Modifier.testTag("new_tab_button")) {
                    BrowserIcon(R.drawable.ic_add, newTabLabel)
                }
            }
        }
    }
    Scaffold(
        topBar = { if (look.barPosition == ToolbarPosition.Top) bar() },
        bottomBar = { if (look.barPosition == ToolbarPosition.Bottom) bar() },
        floatingActionButton = {
            if (look.newTabButton != ButtonPlace.Top) {
                ExtendedFloatingActionButton(
                    text = { Text(newTabLabel) },
                    icon = { BrowserIcon(R.drawable.ic_add, null) },
                    onClick = actions::openNewTab,
                    modifier = Modifier.testTag("new_tab_button"),
                )
            }
        },
        floatingActionButtonPosition = when (look.newTabButton) {
            ButtonPlace.Start -> FabPosition.Start
            ButtonPlace.Center -> FabPosition.Center
            ButtonPlace.End, ButtonPlace.Top -> FabPosition.End
        },
    ) { padding ->
        if (sorted.isEmpty()) {
            EmptyPage(
                if (showsPrivate) R.drawable.ic_private else R.drawable.ic_tab,
                stringResource(if (showsPrivate) R.string.tabs_private_empty_title else R.string.tabs_empty_title),
                stringResource(if (showsPrivate) R.string.tabs_private_empty_text else R.string.tabs_empty_text),
                Modifier.padding(padding),
            )
            return@Scaffold
        }
        val index = sorted.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
        val room = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + if (look.newTabButton == ButtonPlace.Top) 16.dp else 96.dp,
        )
        val card: @Composable (Tab, Modifier, Float) -> Unit = { tab, modifier, ratio ->
            TabCard(tab, icons[tab.address.host], tab.id == selectedId, ratio.takeIf { look.showsPictures }, actions, modifier)
        }
        // Each side of the browser starts at its own tab.
        key(showsPrivate) {
            when (look.layout) {
                TabsLayout.Grid -> LazyVerticalGrid(
                    columns = if (look.columns == 0) GridCells.Adaptive(160.dp) else GridCells.Fixed(look.columns),
                    modifier = Modifier.fillMaxSize(),
                    state = rememberLazyGridState(index),
                    contentPadding = room,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) { items(sorted, key = Tab::id) { tab -> card(tab, Modifier.animateItem(), PICTURE_RATIO) } }
                TabsLayout.List -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = rememberLazyListState(index),
                    contentPadding = room,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(sorted, key = Tab::id) { tab ->
                        TabRow(
                            tab,
                            icons[tab.address.host],
                            tab.id == selectedId,
                            look.showsPictures,
                            actions,
                            Modifier.animateItem(),
                        )
                    }
                }
                TabsLayout.Cards -> TabCards(sorted, index, room, card)
            }
        }
    }
}

private const val PICTURE_RATIO = 3f / 4f

@Composable
private fun TabsBar(
    showsPrivate: Boolean,
    onShowPrivate: (Boolean) -> Unit,
    onBack: () -> Unit,
    menu: @Composable (isOpen: Boolean, onDismiss: () -> Unit) -> Unit,
    isAtBottom: Boolean,
    buttons: @Composable () -> Unit,
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    TopAppBar(
        title = {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(end = 8.dp)) {
                listOf(false to R.string.tabs_regular, true to R.string.tabs_private).forEachIndexed { index, (isPrivate, label) ->
                    SegmentedButton(
                        selected = showsPrivate == isPrivate,
                        onClick = { onShowPrivate(isPrivate) },
                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                        modifier = Modifier.testTag(if (isPrivate) "private_tabs" else "regular_tabs"),
                        label = { Text(stringResource(label), maxLines = 1) },
                    )
                }
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack) { BrowserIcon(R.drawable.ic_arrow_back, stringResource(R.string.action_back)) }
        },
        actions = {
            buttons()
            Box {
                IconButton(onClick = { isMenuOpen = true }) {
                    BrowserIcon(R.drawable.ic_more, stringResource(R.string.action_menu))
                }
                menu(isMenuOpen) { isMenuOpen = false }
            }
        },
        windowInsets = if (isAtBottom) {
            WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
        } else {
            TopAppBarDefaults.windowInsets
        },
    )
}

/** The tabs next to each other, each about as large as the page that it has. */
@Composable
private fun TabCards(tabs: List<Tab>, index: Int, padding: PaddingValues, card: @Composable (Tab, Modifier, Float) -> Unit) {
    val state = rememberPagerState(index) { tabs.size }
    HorizontalPager(
        state,
        Modifier.fillMaxSize().padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
        contentPadding = PaddingValues(horizontal = 56.dp),
        pageSpacing = 12.dp,
        key = { tabs[it].id },
    ) { page ->
        val distance = ((state.currentPage - page) + state.currentPageOffsetFraction).absoluteValue.coerceAtMost(1f)
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = lerp(1f, 0.9f, distance)
                scaleY = lerp(1f, 0.9f, distance)
                alpha = lerp(1f, 0.6f, distance)
            },
            contentAlignment = Alignment.Center,
        ) { card(tabs[page], Modifier, LARGE_PICTURE_RATIO) }
    }
}

private const val LARGE_PICTURE_RATIO = 9f / 15f

private fun lerp(start: Float, end: Float, fraction: Float) = start + (end - start) * fraction

/** Has a swipe close the tab. */
@Composable
private fun SwipeToClose(onClose: () -> Unit, modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    val swipeState = rememberSwipeToDismissBoxState()
    LaunchedEffect(swipeState.currentValue) {
        if (swipeState.currentValue != SwipeToDismissBoxValue.Settled) onClose()
    }
    SwipeToDismissBox(state = swipeState, backgroundContent = {}, modifier = modifier, content = content)
}

/** What a screen reader says of a tab, and can do with it, as a swipe is out of its reach. */
@Composable
private fun Modifier.tabSemantics(isSelected: Boolean, closeLabel: String, onClose: () -> Unit) = semantics {
    selected = isSelected
    customActions = listOf(CustomAccessibilityAction(closeLabel) { onClose(); true })
}

@Composable
private fun TabTitle(tab: Tab, modifier: Modifier) = Text(
    if (tab.isNewTab) stringResource(R.string.new_tab_title) else tab.title,
    modifier,
    style = MaterialTheme.typography.labelLarge,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
)

/** @param ratio the width of the picture of the page for its height, or null if there is to be none. */
@Composable
private fun TabCard(
    tab: Tab,
    icon: ByteArray?,
    isSelected: Boolean,
    ratio: Float?,
    actions: TabsActions,
    modifier: Modifier,
) {
    val closeLabel = stringResource(R.string.tabs_close, tab.title)
    SwipeToClose({ actions.close(tab.id) }, modifier) {
        Card(
            onClick = { actions.select(tab.id) },
            modifier = Modifier.fillMaxWidth().tabSemantics(isSelected, closeLabel) { actions.close(tab.id) },
            shape = MaterialTheme.shapes.largeIncreased,
            colors = CardDefaults.cardColors(
                containerColor = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            ),
            border = if (isSelected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
        ) {
            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                SiteIconImage(icon.takeUnless { tab.isPrivate }, tab.address.host, size = 18.dp)
                TabTitle(tab, Modifier.weight(1f).padding(horizontal = 8.dp))
                IconButton(onClick = { actions.close(tab.id) }) {
                    BrowserIcon(R.drawable.ic_close, closeLabel, Modifier.size(18.dp))
                }
            }
            if (ratio != null) Snapshot(tab.snapshot, Modifier.fillMaxWidth().aspectRatio(ratio))
        }
    }
}

@Composable
private fun TabRow(
    tab: Tab,
    icon: ByteArray?,
    isSelected: Boolean,
    showsPicture: Boolean,
    actions: TabsActions,
    modifier: Modifier,
) {
    val closeLabel = stringResource(R.string.tabs_close, tab.title)
    SwipeToClose({ actions.close(tab.id) }, modifier) {
        Surface(
            onClick = { actions.select(tab.id) },
            modifier = Modifier.fillMaxWidth().tabSemantics(isSelected, closeLabel) { actions.close(tab.id) },
            shape = MaterialTheme.shapes.large,
            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                Modifier.padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showsPicture) Snapshot(tab.snapshot, Modifier.size(56.dp, 64.dp).clip(MaterialTheme.shapes.medium))
                SiteIconImage(icon.takeUnless { tab.isPrivate }, tab.address.host, size = 24.dp)
                Column(Modifier.weight(1f)) {
                    TabTitle(tab, Modifier)
                    if (!tab.isNewTab) {
                        Text(
                            tab.address.site,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.StartEllipsis,
                        )
                    }
                }
                IconButton(onClick = { actions.close(tab.id) }) {
                    BrowserIcon(R.drawable.ic_close, closeLabel, Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun Snapshot(file: File?, modifier: Modifier) {
    // NB: The file keeps its name when the page changes, so its time tells one picture from the next.
    val image by produceState<ImageBitmap?>(null, file, file?.lastModified()) {
        value = withContext(Dispatchers.IO) {
            file?.takeIf(File::isFile)?.let { picture ->
                BitmapFactory.decodeFile(picture.path, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap()
            }
        }
    }
    val picture = image
    if (picture != null) {
        Image(picture, null, modifier, alignment = Alignment.TopCenter, contentScale = ContentScale.Crop)
    } else {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerLow), contentAlignment = Alignment.Center) {
            BrowserIcon(R.drawable.ic_globe, null, Modifier.size(24.dp), MaterialTheme.colorScheme.outlineVariant)
        }
    }
}
