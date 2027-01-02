package io.github.joynix28.browser.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.TabsLayout
import io.github.joynix28.browser.settings.Tone
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.tabs.TabGroup
import io.github.joynix28.browser.tabs.TabsState
import io.github.joynix28.browser.ui.theme.LocalLook
import io.github.joynix28.browser.ui.theme.LocalWater
import io.github.joynix28.browser.ui.theme.PrivateWater
import io.github.joynix28.browser.ui.water.WaterSurface
import io.github.joynix28.browser.ui.water.rememberWaterState
import io.github.joynix28.browser.ui.water.ripplesIn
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
    val actions = remember(browser) {
        object : TabActions {
            override fun open(isPrivate: Boolean, group: Long?) {
                browser.tabs.open(url = null, isPrivate = isPrivate, group = group)
                onClose()
            }

            override fun select(tab: Tab) {
                browser.tabs.select(tab.id)
                onClose()
            }

            override fun close(tabs: List<Tab>) = tabs.forEach { browser.tabs.close(it.id) }

            override fun reopen() {
                browser.tabs.reopenClosedTab()
                onClose()
            }

            override fun duplicate(tab: Tab) {
                browser.tabs.open(tab.url, tab.isPrivate, select = false, openedFrom = tab.id)
            }

            override fun putInGroup(tab: Tab, group: Long?) = browser.tabs.putInGroup(tab.id, group)

            override fun addGroup(name: String, tone: Tone, tab: Tab?): Long = browser.tabs.addGroup(name, tone, tab?.id)

            override fun changeGroup(group: TabGroup) = browser.tabs.changeGroup(group)

            override fun removeGroup(id: Long) = browser.tabs.removeGroup(id)

            override fun customize() = onCustomize()

            override fun leave() = onClose()
        }
    }
    TabsContent(state, icons, showsPrivate, closed.isNotEmpty(), onShowPrivate, actions)
}

/** What the user does with the tabs. */
interface TabActions {
    fun open(isPrivate: Boolean, group: Long?)

    fun select(tab: Tab)

    fun close(tabs: List<Tab>)

    /** Opens the tab again that was closed last. */
    fun reopen()

    fun duplicate(tab: Tab)

    fun putInGroup(tab: Tab, group: Long?)

    /** Returns the ID of the group, which has the tab in it if there is one. */
    fun addGroup(name: String, tone: Tone, tab: Tab? = null): Long

    fun changeGroup(group: TabGroup)

    fun removeGroup(id: Long)

    fun customize()

    fun leave()
}

@Composable
fun TabsContent(
    state: TabsState,
    icons: Map<String, ByteArray>,
    showsPrivate: Boolean,
    canReopen: Boolean,
    onShowPrivate: (Boolean) -> Unit,
    actions: TabActions,
) {
    var group by rememberSaveable { mutableStateOf<Long?>(null) }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    var grouped by remember { mutableStateOf<Tab?>(null) }
    val tabs = (if (showsPrivate) state.private else state.regular).filter { tab ->
        (group == null || showsPrivate || tab.group == group) && (query.isNullOrBlank() || tab.matches(query.orEmpty()))
    }

    BackHandler(enabled = query != null) { query = null }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxSize()) {
            TabsHeader(state, showsPrivate, onShowPrivate)
            if (query != null) TabSearch(query.orEmpty()) { query = it }
            if (!showsPrivate) Groups(state.groups, group, actions) { group = it }
            // Each side of the browser starts at its own tab.
            key(showsPrivate) {
                when {
                    tabs.isEmpty() -> EmptyPage(
                        if (showsPrivate) R.drawable.ic_private else R.drawable.ic_tab,
                        stringResource(if (showsPrivate) R.string.tabs_private_empty_title else R.string.tabs_empty_title),
                        stringResource(if (showsPrivate) R.string.tabs_private_empty_text else R.string.tabs_empty_text),
                    )
                    LocalLook.current.tabsLayout == TabsLayout.List -> TabList(tabs, state, icons, actions) { grouped = it }
                    else -> TabGrid(tabs, state, icons, actions) { grouped = it }
                }
            }
        }
        TabsDock(
            showsPrivate,
            canReopen,
            actions,
            tabs,
            onNewTab = { actions.open(showsPrivate, group) },
            onSearch = { query = if (query == null) "" else null },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
    grouped?.let { tab -> GroupSheet(state.groups, tab, actions) { grouped = null } }
}

private fun Tab.matches(query: String) = query.trim().split(' ').all { title.contains(it, ignoreCase = true) || url.contains(it, ignoreCase = true) }

/** The water above the tabs, with the two sides of the browser on it. */
@Composable
private fun TabsHeader(state: TabsState, showsPrivate: Boolean, onShowPrivate: (Boolean) -> Unit) {
    val water = rememberWaterState()
    val colors = if (showsPrivate) PrivateWater else LocalWater.current
    CompositionLocalProvider(LocalWater provides colors) {
        Box(Modifier.fillMaxWidth().clipToBounds().ripplesIn(water)) {
            WaterSurface(Modifier.matchParentSize(), water, shore = 0.9f, hasRay = false)
            Row(
                Modifier.statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 40.dp).fillMaxWidth()
                    .clip(CircleShape).background(colors.deep.copy(alpha = 0.42f)).padding(4.dp).selectableGroup(),
            ) {
                Side(stringResource(R.string.tabs_regular), state.regular.size, !showsPrivate, "regular_tabs") { onShowPrivate(false) }
                Side(stringResource(R.string.tabs_private), state.private.size, showsPrivate, "private_tabs") { onShowPrivate(true) }
            }
        }
    }
}

/** One side of the browser: regular tabs or private ones. */
@Composable
private fun RowScope.Side(title: String, count: Int, isSelected: Boolean, tag: String, onSelect: () -> Unit) {
    val back by animateColorAsState(if (isSelected) Color.White else Color.Transparent, label = "back")
    val front = if (isSelected) LocalWater.current.deep else Color.White
    Row(
        Modifier.weight(1f).height(46.dp).clip(CircleShape).background(back).selectable(isSelected, role = Role.Tab, onClick = onSelect).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = front)
        if (count > 0) Text(count.toString(), style = MaterialTheme.typography.titleMedium, color = front.copy(alpha = 0.65f))
    }
}

@Composable
private fun TabSearch(query: String, onChange: (String) -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    OutlinedTextField(
        query,
        onChange,
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).focusRequester(focusRequester).testTag("tabs_query"),
        placeholder = { Text(stringResource(R.string.tabs_search)) },
        leadingIcon = { BrowserIcon(R.drawable.ic_search, null) },
        singleLine = true,
        shape = CircleShape,
    )
}

/** The groups, each of which shows its tabs alone. */
@Composable
private fun Groups(groups: List<TabGroup>, selected: Long?, actions: TabActions, onSelect: (Long?) -> Unit) {
    var isAdding by rememberSaveable { mutableStateOf(false) }
    var changed by remember { mutableStateOf<TabGroup?>(null) }
    LazyRow(
        Modifier.fillMaxWidth().testTag("groups"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (groups.isNotEmpty()) {
            item { GroupChip(stringResource(R.string.groups_all), null, selected == null, onClick = { onSelect(null) }) }
            items(groups, key = TabGroup::id) { group ->
                GroupChip(
                    group.name,
                    group.tone,
                    selected == group.id,
                    onClick = { if (selected == group.id) changed = group else onSelect(group.id) },
                    onLongClick = { changed = group },
                )
            }
        }
        item {
            TextButton({ isAdding = true }, Modifier.testTag("group_add")) {
                BrowserIcon(R.drawable.ic_tab_group_add, null, Modifier.padding(end = 8.dp).size(20.dp))
                Text(stringResource(R.string.group_new))
            }
        }
    }
    if (isAdding) {
        GroupDialog(null, onDismiss = { isAdding = false }, onRemove = null) { name, tone ->
            isAdding = false
            onSelect(actions.addGroup(name, tone))
        }
    }
    changed?.let { group ->
        GroupDialog(
            group,
            onDismiss = { changed = null },
            onRemove = {
                changed = null
                if (selected == group.id) onSelect(null)
                actions.removeGroup(group.id)
            },
        ) { name, tone ->
            changed = null
            actions.changeGroup(group.copy(name = name, tone = tone))
        }
    }
}

@Composable
private fun GroupChip(name: String, tone: Tone?, isSelected: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.height(40.dp).clip(CircleShape).background(if (isSelected) colors.primary else cardColor)
            .combinedClickable(onLongClick = onLongClick, onClick = onClick).semantics { this.selected = isSelected }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (tone != null) Box(Modifier.size(12.dp).background(tone.color(), CircleShape))
        Text(name, color = if (isSelected) colors.onPrimary else colors.onSurface, style = MaterialTheme.typography.labelLarge)
    }
}

/** The color of a group, which is the same whatever the water is. */
@Composable
fun Tone.color(): Color {
    val isLight = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    return remember(this, isLight) { Color(ColorUtils.M3HCTToColor(hue, 58f, if (isLight) 52f else 72f)) }
}

/** The name and the color of a group. */
@Composable
private fun GroupDialog(group: TabGroup?, onDismiss: () -> Unit, onRemove: (() -> Unit)?, onSave: (String, Tone) -> Unit) {
    var name by rememberSaveable { mutableStateOf(group?.name.orEmpty()) }
    var tone by rememberSaveable { mutableStateOf(group?.tone ?: Tone.entries.random()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        title = { Text(stringResource(if (group == null) R.string.group_new else R.string.group_change)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    name,
                    { name = it },
                    Modifier.fillMaxWidth().testTag("group_name"),
                    label = { Text(stringResource(R.string.group_name)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                )
                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Tone.entries.forEachIndexed { index, entry ->
                        val label = stringResource(R.string.group_color, index + 1)
                        Box(
                            Modifier.size(38.dp).clip(StoneShape).background(entry.color())
                                .selectable(entry == tone, role = Role.RadioButton) { tone = entry }.semantics { contentDescription = label },
                            contentAlignment = Alignment.Center,
                        ) { if (entry == tone) BrowserIcon(R.drawable.ic_check, null, Modifier.size(20.dp), Color.White) }
                    }
                }
                if (onRemove != null) {
                    TextButton(onRemove) {
                        BrowserIcon(R.drawable.ic_delete, null, Modifier.padding(end = 8.dp).size(20.dp))
                        Text(stringResource(R.string.group_remove))
                    }
                }
            }
        },
        confirmButton = {
            Button({ onSave(name.trim(), tone) }, Modifier.testTag("group_save"), enabled = name.isNotBlank()) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Where a tab belongs. */
@Composable
private fun GroupSheet(groups: List<TabGroup>, tab: Tab, actions: TabActions, onDismiss: () -> Unit) {
    var isAdding by rememberSaveable { mutableStateOf(groups.isEmpty()) }
    fun choose(group: Long?) {
        actions.putInGroup(tab, group)
        onDismiss()
    }
    if (isAdding) {
        GroupDialog(null, onDismiss = { if (groups.isEmpty()) onDismiss() else isAdding = false }, onRemove = null) { name, tone ->
            actions.addGroup(name, tone, tab)
            onDismiss()
        }
        return
    }
    BrowserSheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text(
                stringResource(R.string.group_put),
                Modifier.padding(start = 28.dp, end = 28.dp, bottom = 12.dp),
                style = MaterialTheme.typography.titleLarge,
            )
            RowGroup {
                groups.forEach { group ->
                    RadioRow(group.name, tab.group == group.id, { choose(group.id) }, leading = {
                        Box(Modifier.size(28.dp).background(group.tone.color(), StoneShape))
                    })
                }
                RadioRow(stringResource(R.string.group_none), tab.group == null, { choose(null) })
                ChoiceRow(stringResource(R.string.group_new), icon = R.drawable.ic_tab_group_add) { isAdding = true }
            }
        }
    }
}

/** The buttons of the tabs, where the thumb is. */
@Composable
private fun TabsDock(
    showsPrivate: Boolean,
    canReopen: Boolean,
    actions: TabActions,
    tabs: List<Tab>,
    onNewTab: () -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier,
) {
    var hasMenu by remember { mutableStateOf(false) }
    Surface(
        modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(12.dp),
        shape = RoundedCornerShape(32.dp),
        color = cardColor,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(onSearch, modifier = Modifier.size(50.dp).testTag("tabs_search"), shapes = IconButtonDefaults.shapes()) {
                BrowserIcon(R.drawable.ic_search, stringResource(R.string.tabs_search))
            }
            Button(onNewTab, modifier = Modifier.height(54.dp).testTag("new_tab"), shapes = ButtonDefaults.shapes()) {
                BrowserIcon(if (showsPrivate) R.drawable.ic_private else R.drawable.ic_add, null, Modifier.padding(end = 8.dp).size(22.dp))
                Text(stringResource(if (showsPrivate) R.string.tabs_new_private else R.string.action_new_tab))
            }
            Box {
                IconButton({ hasMenu = true }, modifier = Modifier.size(50.dp).testTag("tabs_menu"), shapes = IconButtonDefaults.shapes()) {
                    BrowserIcon(R.drawable.ic_more, stringResource(R.string.action_menu))
                }
                DropdownMenu(hasMenu, onDismissRequest = { hasMenu = false }, shape = MaterialTheme.shapes.large) {
                    @Composable
                    fun item(text: Int, icon: Int, isEnabled: Boolean = true, action: () -> Unit) = DropdownMenuItem(
                        text = { Text(stringResource(text)) },
                        leadingIcon = { BrowserIcon(icon, null) },
                        enabled = isEnabled,
                        onClick = {
                            hasMenu = false
                            action()
                        },
                    )
                    item(R.string.tabs_reopen, R.drawable.ic_undo, canReopen, actions::reopen)
                    item(R.string.tabs_close_all, R.drawable.ic_clear_all, tabs.isNotEmpty()) { actions.close(tabs) }
                    item(R.string.tabs_settings, R.drawable.ic_settings, action = actions::customize)
                }
            }
            IconButton(actions::leave, modifier = Modifier.size(50.dp).testTag("tabs_done"), shapes = IconButtonDefaults.shapes()) {
                BrowserIcon(R.drawable.ic_check, stringResource(R.string.action_done))
            }
        }
    }
}

/** What the buttons below the tabs cover. */
private val DOCK_ROOM = 120.dp

@Composable
private fun TabGrid(
    tabs: List<Tab>,
    state: TabsState,
    icons: Map<String, ByteArray>,
    actions: TabActions,
    onGroup: (Tab) -> Unit,
) = LazyVerticalGrid(
    columns = GridCells.Adaptive(160.dp),
    modifier = Modifier.fillMaxSize().testTag("tab_grid"),
    state = rememberLazyGridState(tabs.indexOfFirst { it.id == state.selectedId }.coerceAtLeast(0)),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = DOCK_ROOM),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    items(tabs, key = Tab::id) { tab ->
        TabCard(tab, state.groupOf(tab), icons[tab.address.host], tab.id == state.selectedId, actions, Modifier.animateItem(), { onGroup(tab) }) {
            actions.close(tabs - tab)
        }
    }
}

@Composable
private fun TabCard(
    tab: Tab,
    group: TabGroup?,
    icon: ByteArray?,
    isSelected: Boolean,
    actions: TabActions,
    modifier: Modifier,
    onGroup: () -> Unit,
    onCloseOthers: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val closeLabel = stringResource(R.string.tab_close, tab.title)
    var hasMenu by remember { mutableStateOf(false) }
    SwipeToClose({ actions.close(listOf(tab)) }, modifier) {
        Column(
            Modifier.fillMaxWidth().shadow(if (isSelected) 6.dp else 1.5.dp, shape).clip(shape).background(cardColor)
                .border(if (isSelected) 3.dp else 0.dp, if (isSelected) colors.primary else Color.Transparent, shape)
                .combinedClickable(onLongClick = { hasMenu = true }) { actions.select(tab) }
                .semantics { selected = isSelected }
                .testTag("tab"),
        ) {
            Row(Modifier.height(44.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (group != null) Box(Modifier.padding(end = 8.dp).size(10.dp).background(group.tone.color(), CircleShape))
                SiteIconImage(icon, tab.address.host, Modifier.padding(end = 8.dp), size = 20.dp)
                Text(
                    tabTitle(tab),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMediumEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton({ actions.close(listOf(tab)) }, Modifier.size(44.dp).testTag("close_tab")) {
                    BrowserIcon(R.drawable.ic_close, closeLabel, Modifier.size(18.dp), colors.onSurfaceVariant)
                }
            }
            TabPicture(
                tab,
                icon,
                Modifier.padding(start = 6.dp, end = 6.dp, bottom = 6.dp).fillMaxWidth().aspectRatio(PICTURE_RATIO).clip(RoundedCornerShape(17.dp)),
            )
        }
        TabMenu(tab, hasMenu, actions, onGroup, onCloseOthers) { hasMenu = false }
    }
}

/** What there is to do with a tab, besides going to it. */
@Composable
private fun TabMenu(
    tab: Tab,
    isOpen: Boolean,
    actions: TabActions,
    onGroup: () -> Unit,
    onCloseOthers: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    DropdownMenu(isOpen, onDismissRequest = onDismiss, shape = MaterialTheme.shapes.large) {
        @Composable
        fun item(text: Int, icon: Int, action: () -> Unit) = DropdownMenuItem(
            text = { Text(stringResource(text)) },
            leadingIcon = { BrowserIcon(icon, null) },
            onClick = {
                onDismiss()
                action()
            },
        )
        if (!tab.isPrivate) item(R.string.group_put, R.drawable.ic_tab_group_add, onGroup)
        if (!tab.isNewTab) {
            item(R.string.action_share, R.drawable.ic_share) { share(context, tab.url, tab.title) }
            item(R.string.tab_duplicate, R.drawable.ic_content_copy) { actions.duplicate(tab) }
        }
        item(R.string.tab_close_others, R.drawable.ic_clear_all, onCloseOthers)
    }
}

private const val PICTURE_RATIO = 0.84f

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
    state: TabsState,
    icons: Map<String, ByteArray>,
    actions: TabActions,
    onGroup: (Tab) -> Unit,
) = LazyColumn(
    Modifier.fillMaxSize().testTag("tab_list"),
    state = rememberLazyListState(tabs.indexOfFirst { it.id == state.selectedId }.coerceAtLeast(0)),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = DOCK_ROOM),
    verticalArrangement = Arrangement.spacedBy(2.dp),
) {
    itemsIndexed(tabs, key = { _, tab -> tab.id }) { index, tab ->
        val closeLabel = stringResource(R.string.tab_close, tab.title)
        var hasMenu by remember { mutableStateOf(false) }
        SwipeToClose({ actions.close(listOf(tab)) }, Modifier.animateItem()) {
            PageRow(
                title = tabTitle(tab),
                url = tab.url,
                icons = icons,
                modifier = Modifier.clip(groupShape(index, tabs.size))
                    .background(if (tab.id == state.selectedId) MaterialTheme.colorScheme.primaryContainer else cardColor)
                    .testTag("tab"),
                detail = state.groupOf(tab)?.let { stringResource(R.string.tab_in_group, tab.address.site, it.name) },
                trailing = {
                    IconButton({ actions.close(listOf(tab)) }, Modifier.testTag("close_tab")) {
                        BrowserIcon(R.drawable.ic_close, closeLabel, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                onLongClick = { hasMenu = true },
                onClick = { actions.select(tab) },
            )
            TabMenu(tab, hasMenu, actions, { onGroup(tab) }, { actions.close(tabs - tab) }) { hasMenu = false }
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
