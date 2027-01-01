package io.github.joynix28.browser.ui

import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.Backdrop
import io.github.joynix28.browser.settings.ButtonPlace
import io.github.joynix28.browser.settings.TabsLayout
import io.github.joynix28.browser.settings.ToolbarPosition
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.ui.theme.LocalLook
import io.github.joynix28.browser.ui.theme.pill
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
        counts = state.regular.size to state.private.size,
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
    counts: Pair<Int, Int> = tabs.size to 0,
    menu: @Composable (isOpen: Boolean, onDismiss: () -> Unit) -> Unit,
) {
    val look = LocalLook.current.tabs
    val sorted = if (look.newestFirst) tabs.sortedByDescending(Tab::lastUsed) else tabs
    val isAtBottom = look.barPosition == ToolbarPosition.Bottom
    val newTabLabel = stringResource(if (showsPrivate) R.string.action_new_private_tab else R.string.action_new_tab)
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        TabsBackdrop(tabs.find { it.id == selectedId }?.snapshot)
        if (sorted.isEmpty()) {
            EmptyPage(
                if (showsPrivate) R.drawable.ic_private else R.drawable.ic_tab,
                stringResource(if (showsPrivate) R.string.tabs_private_empty_title else R.string.tabs_empty_title),
                stringResource(if (showsPrivate) R.string.tabs_private_empty_text else R.string.tabs_empty_text),
                Modifier.padding(insets),
            )
        } else {
            val room = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = insets.calculateTopPadding() + if (isAtBottom) 16.dp else SWITCH_HEIGHT + 24.dp,
                bottom = insets.calculateBottomPadding() + BAR_HEIGHT + if (isAtBottom) SWITCH_HEIGHT + 32.dp else 24.dp,
            )
            // Each side of the browser starts at its own tab.
            key(showsPrivate) { Tabs(sorted, selectedId, icons, room, actions) }
        }
        PrivacySwitch(
            showsPrivate,
            counts,
            onShowPrivate,
            Modifier.align(if (isAtBottom) Alignment.BottomCenter else Alignment.TopCenter).padding(
                top = insets.calculateTopPadding() + 8.dp,
                bottom = insets.calculateBottomPadding() + BAR_HEIGHT + 20.dp,
            ),
        )
        TabsBar(
            newTabLabel,
            look.newTabButton,
            actions::openNewTab,
            onBack,
            menu,
            Modifier.align(Alignment.BottomCenter).padding(bottom = insets.calculateBottomPadding() + 10.dp),
        )
    }
}

private val SWITCH_HEIGHT = 48.dp
private val BAR_HEIGHT = 60.dp

/** The page that is open, so far out of focus that only its colors are left. */
@Composable
private fun TabsBackdrop(snapshot: File?) {
    val image = rememberSnapshot(snapshot)
    BackdropCanvas(Backdrop.Aurora, Modifier.fillMaxSize(), isAnimated = false)
    if (image != null) {
        Image(
            image,
            null,
            Modifier.fillMaxSize().alpha(0.55f).blur(64.dp, BlurredEdgeTreatment.Rectangle),
            contentScale = ContentScale.Crop,
        )
    }
    val surface = MaterialTheme.colorScheme.surface
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(surface.copy(alpha = 0.55f), surface.copy(alpha = 0.8f)))))
}

@Composable
private fun Tabs(tabs: List<Tab>, selectedId: Long?, icons: Map<String, ByteArray>, room: PaddingValues, actions: TabsActions) {
    val look = LocalLook.current.tabs
    val index = tabs.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    val card: @Composable (Tab, Modifier, Float) -> Unit = { tab, modifier, ratio ->
        TabCard(tab, icons[tab.address.host], tab.id == selectedId, ratio.takeIf { look.showsPictures }, actions, modifier)
    }
    when (look.layout) {
        TabsLayout.Grid -> LazyVerticalGrid(
            columns = if (look.columns == 0) GridCells.Adaptive(156.dp) else GridCells.Fixed(look.columns),
            modifier = Modifier.fillMaxSize(),
            state = rememberLazyGridState(index),
            contentPadding = room,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) { items(tabs, key = Tab::id) { tab -> card(tab, Modifier.animateItem(), PICTURE_RATIO) } }
        TabsLayout.List -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = rememberLazyListState(index),
            contentPadding = room,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(tabs, key = Tab::id) { tab ->
                TabRow(tab, icons[tab.address.host], tab.id == selectedId, look.showsPictures, actions, Modifier.animateItem())
            }
        }
        TabsLayout.Cards -> TabCards(tabs, index, room, card)
    }
}

private const val PICTURE_RATIO = 0.78f

/** Regular tabs on one side and private ones on the other, with a light that goes from one to the other. */
@Composable
private fun PrivacySwitch(showsPrivate: Boolean, counts: Pair<Int, Int>, onShowPrivate: (Boolean) -> Unit, modifier: Modifier) {
    val pill = LocalLook.current.corners.pill
    val position by animateFloatAsState(if (showsPrivate) 1f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "side")
    val chosen = MaterialTheme.colorScheme.onSurface
    Box(modifier.widthIn(max = 360.dp).padding(horizontal = 40.dp).height(SWITCH_HEIGHT).glass(pill)) {
        Box(
            Modifier.fillMaxWidth(0.5f).fillMaxHeight().graphicsLayer { translationX = position * size.width }.padding(4.dp)
                .background(chosen.copy(alpha = 0.1f), pill),
        )
        Row(Modifier.fillMaxSize().selectableGroup()) {
            listOf(
                Triple(false, R.string.tabs_regular, counts.first),
                Triple(true, R.string.tabs_private, counts.second),
            ).forEach { (isPrivate, label, count) ->
                val isChosen = showsPrivate == isPrivate
                Row(
                    Modifier.weight(1f).fillMaxHeight().clip(pill)
                        .selectable(isChosen, role = Role.Tab) { onShowPrivate(isPrivate) }
                        .testTag(if (isPrivate) "private_tabs" else "regular_tabs"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val color = if (isChosen) chosen else MaterialTheme.colorScheme.onSurfaceVariant
                    Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
                    if (count > 0) Text(count.toString(), style = MaterialTheme.typography.labelMedium, color = color.copy(alpha = 0.7f))
                }
            }
        }
    }
}

/** What there is to do with the tabs, within reach of the thumb. */
@Composable
private fun TabsBar(
    newTabLabel: String,
    newTabPlace: ButtonPlace,
    onNewTab: () -> Unit,
    onBack: () -> Unit,
    menu: @Composable (isOpen: Boolean, onDismiss: () -> Unit) -> Unit,
    modifier: Modifier,
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    val more: @Composable () -> Unit = {
        Box {
            IconButton(onClick = { isMenuOpen = true }, Modifier.size(48.dp)) {
                BrowserIcon(R.drawable.ic_more, stringResource(R.string.action_menu))
            }
            menu(isMenuOpen) { isMenuOpen = false }
        }
    }
    val done: @Composable () -> Unit = {
        IconButton(onClick = onBack, Modifier.size(48.dp)) {
            BrowserIcon(R.drawable.ic_check, stringResource(R.string.action_back))
        }
    }
    val add: @Composable () -> Unit = {
        Box(
            Modifier.size(width = 72.dp, height = 48.dp).clip(LocalLook.current.corners.pill)
                .background(Brush.linearGradient(signatureColors))
                .clickable(role = Role.Button, onClick = onNewTab)
                .testTag("new_tab_button"),
            contentAlignment = Alignment.Center,
        ) { BrowserIcon(R.drawable.ic_add, newTabLabel, Modifier.size(26.dp), MaterialTheme.colorScheme.onPrimary) }
    }
    Row(
        modifier.height(BAR_HEIGHT).glass(LocalLook.current.corners.pill).padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (newTabPlace) {
            ButtonPlace.Start -> listOf(add, more, done)
            ButtonPlace.Center -> listOf(more, add, done)
            ButtonPlace.End, ButtonPlace.Top -> listOf(more, done, add)
        }.forEach { it() }
    }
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
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val distance = ((state.currentPage - page) + state.currentPageOffsetFraction).absoluteValue.coerceAtMost(1f)
                scaleX = lerp(1f, 0.9f, distance)
                scaleY = lerp(1f, 0.9f, distance)
                alpha = lerp(1f, 0.6f, distance)
            },
            contentAlignment = Alignment.Center,
        ) { card(tabs[page], Modifier, LARGE_PICTURE_RATIO) }
    }
}

private const val LARGE_PICTURE_RATIO = 0.6f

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
    val shape = MaterialTheme.shapes.extraLarge
    val glow = Shadow(
        radius = 22.dp,
        color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.18f),
        offset = DpOffset(0.dp, 8.dp),
    )
    SwipeToClose({ actions.close(tab.id) }, modifier) {
        Column(
            Modifier.fillMaxWidth().tabSemantics(isSelected, closeLabel) { actions.close(tab.id) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.fillMaxWidth().dropShadow(shape, glow).clip(shape).background(cardColor)
                    .clickable { actions.select(tab.id) }
                    .then(if (ratio != null) Modifier.aspectRatio(ratio) else Modifier.height(72.dp)),
            ) {
                if (ratio != null) Snapshot(tab.snapshot, Modifier.fillMaxSize())
                if (isSelected) {
                    Box(Modifier.matchParentSize().border(3.dp, Brush.linearGradient(signatureColors), shape))
                } else {
                    Box(Modifier.matchParentSize().lightEdge(shape))
                }
                CloseButton(closeLabel, Modifier.align(Alignment.TopEnd)) { actions.close(tab.id) }
            }
            Row(
                Modifier.padding(top = 10.dp, start = 6.dp, end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SiteIconImage(icon.takeUnless { tab.isPrivate }, tab.address.host, size = 16.dp)
                TabTitle(tab, Modifier.weight(1f, fill = false))
            }
        }
    }
}

/** A button over a picture, which stands out whatever the picture shows. */
@Composable
private fun CloseButton(label: String, modifier: Modifier, onClick: () -> Unit) = Box(
    modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
) {
    Box(Modifier.size(28.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape), contentAlignment = Alignment.Center) {
        BrowserIcon(R.drawable.ic_close, label, Modifier.size(16.dp), Color.White)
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
    val shape = MaterialTheme.shapes.extraLarge
    SwipeToClose({ actions.close(tab.id) }, modifier) {
        Row(
            Modifier.fillMaxWidth().clip(shape).background(cardColor.copy(alpha = 0.92f))
                .then(if (isSelected) Modifier.border(2.5.dp, Brush.linearGradient(signatureColors), shape) else Modifier.lightEdge(shape))
                .clickable { actions.select(tab.id) }
                .tabSemantics(isSelected, closeLabel) { actions.close(tab.id) }
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showsPicture) {
                Snapshot(tab.snapshot, Modifier.size(58.dp, 70.dp).clip(MaterialTheme.shapes.large))
            } else {
                SiteTile(icon.takeUnless { tab.isPrivate }, tab.address.host, 44.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TabTitle(tab, Modifier)
                if (!tab.isNewTab) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (showsPicture) SiteIconImage(icon.takeUnless { tab.isPrivate }, tab.address.host, size = 14.dp)
                        Text(
                            tab.address.site,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.StartEllipsis,
                        )
                    }
                }
            }
            IconButton(onClick = { actions.close(tab.id) }) {
                BrowserIcon(R.drawable.ic_close, closeLabel, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun rememberSnapshot(file: File?): ImageBitmap? {
    // NB: The file keeps its name when the page changes, so its time tells one picture from the next.
    val image by produceState<ImageBitmap?>(null, file, file?.lastModified()) {
        value = withContext(Dispatchers.IO) {
            file?.takeIf(File::isFile)?.let { picture ->
                BitmapFactory.decodeFile(picture.path, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap()
            }
        }
    }
    return image
}

/** What a tab showed when it was last seen. */
@Composable
fun Snapshot(file: File?, modifier: Modifier) {
    val picture = rememberSnapshot(file)
    if (picture != null) {
        Image(picture, null, modifier, alignment = Alignment.TopCenter, contentScale = ContentScale.Crop)
    } else {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerLow), contentAlignment = Alignment.Center) {
            BrowserIcon(R.drawable.ic_globe, null, Modifier.size(28.dp), MaterialTheme.colorScheme.outlineVariant)
        }
    }
}
