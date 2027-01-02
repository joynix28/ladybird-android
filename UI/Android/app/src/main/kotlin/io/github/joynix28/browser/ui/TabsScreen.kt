package io.github.joynix28.browser.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.TabsLayout
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.ui.theme.LocalLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/** All open tabs, with what there is to see in each. */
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
    val tabs = if (showsPrivate) state.private else state.regular
    var hasMenu by remember { mutableStateOf(false) }

    fun openNewTab() {
        browser.tabs.open(url = null, isPrivate = showsPrivate)
        onClose()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .height(56.dp).padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f).selectableGroup()) {
                    SideTab(stringResource(R.string.tabs_regular), state.regular.size, !showsPrivate, "regular_tabs") { onShowPrivate(false) }
                    SideTab(stringResource(R.string.tabs_private), state.private.size, showsPrivate, "private_tabs") { onShowPrivate(true) }
                }
                IconButton({ hasMenu = true }, Modifier.testTag("tabs_menu")) {
                    BrowserIcon(R.drawable.ic_more, stringResource(R.string.action_menu))
                    DropdownMenu(hasMenu, onDismissRequest = { hasMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.tabs_reopen)) },
                            enabled = closed.isNotEmpty(),
                            onClick = {
                                hasMenu = false
                                browser.tabs.reopenClosedTab()
                                onClose()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.tabs_close_all)) },
                            enabled = tabs.isNotEmpty(),
                            onClick = {
                                hasMenu = false
                                browser.tabs.closeAll(showsPrivate)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.tabs_settings)) },
                            onClick = {
                                hasMenu = false
                                onCustomize()
                            },
                        )
                    }
                }
            }
        },
        bottomBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .height(56.dp).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(::openNewTab, Modifier.testTag("new_tab")) {
                        BrowserIcon(R.drawable.ic_add, null, Modifier.padding(end = 8.dp).size(22.dp))
                        Text(stringResource(if (showsPrivate) R.string.action_new_private_tab else R.string.action_new_tab))
                    }
                    TextButton(onClose, Modifier.testTag("tabs_done")) { Text(stringResource(R.string.action_done)) }
                }
            }
        },
    ) { padding ->
        if (tabs.isEmpty()) {
            EmptyPage(
                if (showsPrivate) R.drawable.ic_private else R.drawable.ic_tab,
                stringResource(if (showsPrivate) R.string.tabs_private_empty_title else R.string.tabs_empty_title),
                stringResource(if (showsPrivate) R.string.tabs_private_empty_text else R.string.tabs_empty_text),
                Modifier.padding(padding),
            )
            return@Scaffold
        }
        val onSelect = { id: Long ->
            browser.tabs.select(id)
            onClose()
        }
        // Each side of the browser starts at its own tab.
        key(showsPrivate) {
            if (LocalLook.current.tabsLayout == TabsLayout.List) {
                TabList(tabs, state.selectedId, icons, padding, onSelect, browser.tabs::close)
            } else {
                TabGrid(tabs, state.selectedId, icons, padding, onSelect, browser.tabs::close)
            }
        }
    }
}

/** One side of the browser: regular tabs or private ones. */
@Composable
private fun SideTab(title: String, count: Int, isSelected: Boolean, tag: String, onSelect: () -> Unit) {
    val color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxHeight().selectable(isSelected, role = Role.Tab, onClick = onSelect).testTag(tag)
            .drawBehind {
                if (isSelected) drawRect(line, Offset(12.dp.toPx(), size.height - 3.dp.toPx()), Size(size.width - 24.dp.toPx(), 3.dp.toPx()))
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = color)
        if (count > 0) Text(count.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TabGrid(
    tabs: List<Tab>,
    selectedId: Long?,
    icons: Map<String, ByteArray>,
    padding: PaddingValues,
    onSelect: (Long) -> Unit,
    onClose: (Long) -> Unit,
) = LazyVerticalGrid(
    columns = GridCells.Adaptive(160.dp),
    modifier = Modifier.fillMaxSize().testTag("tab_grid"),
    state = rememberLazyGridState(tabs.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)),
    contentPadding = PaddingValues(
        start = 12.dp,
        end = 12.dp,
        top = padding.calculateTopPadding() + 12.dp,
        bottom = padding.calculateBottomPadding() + 12.dp,
    ),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    items(tabs, key = Tab::id) { tab ->
        TabCard(
            tab,
            icons[tab.address.host],
            isSelected = tab.id == selectedId,
            onSelect = { onSelect(tab.id) },
            onClose = { onClose(tab.id) },
            modifier = Modifier.animateItem(),
        )
    }
}

@Composable
private fun TabCard(tab: Tab, icon: ByteArray?, isSelected: Boolean, onSelect: () -> Unit, onClose: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val closeLabel = stringResource(R.string.tab_close, tab.title)
    SwipeToClose(onClose, modifier) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(colors.surfaceContainer)
                .border(if (isSelected) 2.5.dp else 1.dp, if (isSelected) colors.primary else colors.outlineVariant, shape)
                .clickable(onClick = onSelect)
                .semantics { selected = isSelected }
                .testTag("tab"),
        ) {
            Row(Modifier.height(40.dp).padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                SiteIconImage(icon, tab.address.host, Modifier.padding(end = 8.dp), size = 18.dp)
                Text(
                    tabTitle(tab),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMediumEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClose, Modifier.size(40.dp).testTag("close_tab")) {
                    BrowserIcon(R.drawable.ic_close, closeLabel, Modifier.size(18.dp), colors.onSurfaceVariant)
                }
            }
            TabPicture(tab, icon, Modifier.fillMaxWidth().aspectRatio(PICTURE_RATIO))
        }
    }
}

private const val PICTURE_RATIO = 0.82f

@Composable
private fun tabTitle(tab: Tab): String = if (tab.isNewTab) stringResource(R.string.action_new_tab) else tab.title

/** What the page looked like when the user left it. */
@Composable
private fun TabPicture(tab: Tab, icon: ByteArray?, modifier: Modifier) {
    val picture = rememberSnapshot(tab.snapshot, tab.snapshotTime)
    Box(modifier.background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
        if (picture != null && !tab.isNewTab) {
            Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        } else {
            SiteTile(icon, tab.address.host, 48.dp)
        }
    }
}

@Composable
private fun TabList(
    tabs: List<Tab>,
    selectedId: Long?,
    icons: Map<String, ByteArray>,
    padding: PaddingValues,
    onSelect: (Long) -> Unit,
    onClose: (Long) -> Unit,
) = LazyColumn(
    Modifier.fillMaxSize().testTag("tab_list"),
    state = rememberLazyListState(tabs.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)),
    contentPadding = padding,
) {
    items(tabs, key = Tab::id) { tab ->
        val closeLabel = stringResource(R.string.tab_close, tab.title)
        SwipeToClose({ onClose(tab.id) }, Modifier.animateItem()) {
            PageRow(
                title = tabTitle(tab),
                url = tab.url,
                icons = icons,
                modifier = Modifier
                    .background(if (tab.id == selectedId) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                    .testTag("tab"),
                trailing = {
                    IconButton({ onClose(tab.id) }, Modifier.testTag("close_tab")) {
                        BrowserIcon(R.drawable.ic_close, closeLabel, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                onClick = { onSelect(tab.id) },
            )
        }
    }
}

/** A tab that the finger throws to the side is closed. */
@Composable
private fun SwipeToClose(onClose: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var width by remember { mutableIntStateOf(1) }
    Box(
        modifier
            .onSizeChanged { width = it.width }
            .draggable(
                rememberDraggableState { delta -> scope.launch { offset.snapTo(offset.value + delta) } },
                Orientation.Horizontal,
                onDragStopped = { velocity ->
                    val isThrown = abs(offset.value) > width * 0.4f || abs(velocity) > CLOSING_VELOCITY && velocity * offset.value > 0
                    if (isThrown) {
                        offset.animateTo(if (offset.value > 0) width * 1.2f else -width * 1.2f, tween(140))
                        onClose()
                    } else {
                        offset.animateTo(0f, tween(160))
                    }
                },
            )
            .graphicsLayer {
                translationX = offset.value
                alpha = 1f - (abs(offset.value) / width).coerceIn(0f, 0.8f)
            },
    ) { content() }
}

private const val CLOSING_VELOCITY = 1400f

/** The picture of a tab, once it is read from its file. */
@Composable
fun rememberSnapshot(file: File?, time: Long): ImageBitmap? = produceState<ImageBitmap?>(null, file, time) {
    value = withContext(Dispatchers.IO) { file?.takeIf(File::exists)?.let { BitmapFactory.decodeFile(it.path)?.asImageBitmap() } }
}.value
