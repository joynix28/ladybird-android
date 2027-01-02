package io.github.joynix28.browser.ui

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.Bookmark
import io.github.joynix28.browser.data.HistoryEntry
import io.github.joynix28.browser.home.Shortcut
import io.github.joynix28.browser.pages.AddressInput
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.HomeLook
import io.github.joynix28.browser.settings.Tone
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.ui.theme.LocalWater
import io.github.joynix28.browser.ui.water.WaterSurface
import io.github.joynix28.browser.ui.water.rememberWaterState
import io.github.joynix28.browser.ui.water.ripplesIn
import io.github.joynix28.browser.updates.Update
import kotlinx.coroutines.delay
import kotlinx.serialization.json.add
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What there is to show in a new tab. */
@Immutable
data class HomeState(
    val shortcuts: List<Shortcut> = emptyList(),
    val visited: List<HistoryEntry> = emptyList(),
    val latest: List<HistoryEntry> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val icons: Map<String, ByteArray> = emptyMap(),
    val picture: ImageBitmap? = null,
    val update: Update? = null,
)

/** What the user does in a new tab. */
interface HomeActions {
    fun open(url: String)

    fun openInNewTab(url: String)

    fun openPrivateTab()

    fun show(screen: Screen)

    fun add(shortcut: Shortcut)

    fun replace(shortcut: Shortcut, other: Shortcut)

    fun remove(shortcut: Shortcut)
}

/**
 * A new tab.
 *
 * @param padding what the toolbar covers.
 */
@Composable
fun HomePage(
    browser: Browser,
    settings: BrowserSettings,
    tab: Tab?,
    actions: BrowserActions,
    padding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    if (tab?.isPrivate == true) return PrivateHomePage(padding, modifier)
    val icons by browser.icons.collectAsStateWithLifecycle()
    val bookmarks by browser.database.bookmarks().all().collectAsStateWithLifecycle(emptyList())
    val visited by remember { browser.database.history().mostVisited(MAXIMUM_SHORTCUTS) }.collectAsStateWithLifecycle(emptyList())
    val latest by remember { browser.database.history().latest(MAXIMUM_ROWS) }.collectAsStateWithLifecycle(emptyList())
    val shortcuts by browser.shortcuts.all.collectAsStateWithLifecycle()
    val picture by browser.homePicture.image.collectAsStateWithLifecycle()
    val update by browser.updater.state.collectAsStateWithLifecycle()
    HomeContent(
        settings.look.home,
        HomeState(shortcuts, visited, latest, bookmarks, icons, picture, update.offered),
        remember(browser, actions, tab?.id) {
            object : HomeActions {
                override fun open(url: String) {
                    if (tab == null) browser.tabs.open(url) else browser.tabs.load(tab.id, url)
                }

                override fun openInNewTab(url: String) {
                    browser.tabs.open(url)
                }

                override fun openPrivateTab() {
                    browser.tabs.open(url = null, isPrivate = true)
                }

                override fun show(screen: Screen) = actions.open(screen)

                override fun add(shortcut: Shortcut) = browser.shortcuts.add(shortcut)

                override fun replace(shortcut: Shortcut, other: Shortcut) = browser.shortcuts.replace(shortcut, other)

                override fun remove(shortcut: Shortcut) = browser.shortcuts.remove(shortcut)
            }
        },
        padding,
        modifier,
    )
}

/** The lagoon with a greeting, and on its shore the sites that the user goes to. */
@Composable
fun HomeContent(home: HomeLook, state: HomeState, actions: HomeActions, padding: PaddingValues, modifier: Modifier = Modifier) {
    val list = rememberLazyListState()
    LazyColumn(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).testTag("home"),
        state = list,
        contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 12.dp),
    ) {
        item("water") {
            HomeHeader(
                home = home,
                picture = state.picture?.takeIf { home.hasPicture },
                topPadding = padding.calculateTopPadding(),
                // The water goes away more slowly than what is on the shore.
                offset = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset * 0.45f else 0f },
                onPrivate = actions::openPrivateTab,
                onCustomize = { actions.show(Screen.Settings(SettingsPage.Home)) },
            )
        }
        state.update?.let { update -> item("update") { UpdateCard(update, onOpen = { actions.show(Screen.Updates) }) } }
        if (home.showsShortcuts) item("shortcuts") { Shortcuts(state, actions) }
        if (home.showsLibrary) item("library") { Library(actions) }
        val last = state.latest.firstOrNull()
        if (home.showsLastPage && last != null) {
            item("last-title") { SectionTitle(stringResource(R.string.home_resume)) }
            item("last") { RowGroup { PageRow(last.title, last.url, state.icons, onClick = { actions.open(last.url) }) } }
        }
        if (home.showsBookmarks && state.bookmarks.isNotEmpty()) {
            item("bookmarks-title") { SectionHeader(stringResource(R.string.bookmarks), "home_bookmarks") { actions.show(Screen.Bookmarks) } }
            item("bookmarks") {
                RowGroup {
                    state.bookmarks.sortedByDescending { it.isPinned }.take(MAXIMUM_ROWS).forEach { bookmark ->
                        PageRow(bookmark.title, bookmark.url, state.icons, onClick = { actions.open(bookmark.url) })
                    }
                }
            }
        }
        if (home.showsHistory && state.latest.size > 1) {
            item("history-title") { SectionHeader(stringResource(R.string.history), "home_history") { actions.show(Screen.History) } }
            item("history") {
                RowGroup {
                    state.latest.drop(if (home.showsLastPage) 1 else 0).forEach { entry ->
                        PageRow(entry.title, entry.url, state.icons, onClick = { actions.open(entry.url) })
                    }
                }
            }
        }
    }
}

/** The water, with the greeting on it. */
@Composable
private fun HomeHeader(
    home: HomeLook,
    picture: ImageBitmap?,
    topPadding: Dp,
    offset: () -> Float,
    onPrivate: () -> Unit,
    onCustomize: () -> Unit,
) {
    val water = rememberWaterState()
    val colors = LocalWater.current
    Box(Modifier.fillMaxWidth().clipToBounds().ripplesIn(water)) {
        if (picture == null) {
            WaterSurface(Modifier.matchParentSize().graphicsLayer { translationY = offset() }, water, shore = 0.90f)
        } else {
            Image(picture, null, Modifier.matchParentSize().graphicsLayer { translationY = offset() }, contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent))))
        }
        Column(
            Modifier.padding(top = topPadding).then(if (topPadding > 0.dp) Modifier else Modifier.statusBarsPadding())
                .heightIn(min = HEADER_HEIGHT).padding(bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_logo), null, Modifier.size(26.dp), Color.White)
                Text(
                    stringResource(R.string.app_name),
                    Modifier.weight(1f).padding(start = 8.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.titleLargeEmphasized,
                )
                GlassButton(R.drawable.ic_private, stringResource(R.string.action_new_private_tab), "home_private", onPrivate)
                GlassButton(R.drawable.ic_tune, stringResource(R.string.home_customize), "home_customize", onCustomize)
            }
            if (home.greets || home.showsClock) {
                Greeting(home, Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp), shade = colors.deep)
            }
        }
    }
}

private val HEADER_HEIGHT = 300.dp

/** A button that the water shines through. */
@Composable
fun GlassButton(@DrawableRes icon: Int, description: String, tag: String, onClick: () -> Unit) = FilledIconButton(
    onClick = onClick,
    modifier = Modifier.padding(horizontal = 4.dp).testTag(tag),
    shapes = IconButtonDefaults.shapes(),
    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White.copy(alpha = 0.18f), contentColor = Color.White),
) { BrowserIcon(icon, description, Modifier.size(22.dp)) }

/** Says hello, as people do at this time of the day. */
@Composable
fun Greeting(home: HomeLook, modifier: Modifier = Modifier, shade: Color = LocalWater.current.deep) {
    val now by currentMinute()
    val hello = stringResource(greetingAt(now))
    val style = LocalTextStyle.current.copy(shadow = Shadow(shade.copy(alpha = 0.65f), blurRadius = 28f))
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (home.showsClock) {
            Text(
                now.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)),
                color = Color.White,
                style = MaterialTheme.typography.displayLarge.merge(style.copy(fontSize = TextUnit.Unspecified)),
            )
        }
        if (home.greets) {
            Text(
                if (home.name.isBlank()) hello else stringResource(R.string.greeting_name, hello, home.name.trim()),
                Modifier.semantics { heading() },
                color = Color.White,
                style = MaterialTheme.typography.displayMediumEmphasized.copy(shadow = style.shadow),
            )
        }
        Text(
            now.format(DateTimeFormatter.ofPattern(datePattern())),
            color = Color.White,
            style = MaterialTheme.typography.bodyLargeEmphasized.copy(shadow = style.shadow),
        )
    }
}

/** The day of the week, the day and the month, in the order of the language. */
@Composable
private fun datePattern(): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM") }
}

@StringRes
internal fun greetingAt(time: LocalDateTime): Int = when {
    time.monthValue == 1 && time.dayOfMonth <= 3 -> R.string.greeting_new_year
    time.hour in 5..11 -> R.string.greeting_morning
    time.hour in 12..17 -> R.string.greeting_afternoon
    time.hour in 18..22 -> R.string.greeting_evening
    else -> R.string.greeting_night
}

@Composable
private fun currentMinute(): State<LocalDateTime> = produceState(LocalDateTime.now()) {
    while (true) {
        value = LocalDateTime.now()
        delay((60 - value.second) * 1000L)
    }
}

/** A later version of the browser, which the user can have with one press. */
@Composable
private fun UpdateCard(update: Update, onOpen: () -> Unit) = Surface(
    onClick = onOpen,
    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp).testTag("home_update"),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.tertiaryContainer,
) {
    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        StoneIcon(R.drawable.ic_update, Tone.Sand)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.update_available), style = MaterialTheme.typography.titleMedium)
            Text(update.title, style = MaterialTheme.typography.bodyMedium)
        }
        BrowserIcon(R.drawable.ic_chevron_right, null)
    }
}

/** The ways to what the browser keeps. */
@Composable
private fun Library(actions: HomeActions) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
) {
    LibraryButton(R.drawable.ic_bookmarks, Tone.Sand, R.string.bookmarks) { actions.show(Screen.Bookmarks) }
    LibraryButton(R.drawable.ic_history, Tone.Sea, R.string.history) { actions.show(Screen.History) }
    LibraryButton(R.drawable.ic_download, Tone.Kelp, R.string.downloads_short) { actions.show(Screen.Downloads) }
    LibraryButton(R.drawable.ic_key, Tone.Coral, R.string.passwords_short) { actions.show(Screen.Passwords) }
}

@Composable
fun RowScope.LibraryButton(@DrawableRes icon: Int, tone: Tone, @StringRes label: Int, tag: String = "", onClick: () -> Unit) = Column(
    Modifier.weight(1f).clip(MaterialTheme.shapes.large).clickable(onClick = onClick).padding(vertical = 10.dp).testTag(tag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
) {
    StoneIcon(icon, tone, size = 46.dp)
    Text(stringResource(label), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun SectionHeader(title: String, tag: String, onShowAll: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(end = 12.dp),
    verticalAlignment = Alignment.Bottom,
) {
    SectionTitle(title, Modifier.weight(1f))
    TextButton(onShowAll, Modifier.testTag(tag)) { Text(stringResource(R.string.action_show_all)) }
}

/** A page that the user was on or kept, in one line with its site below it. */
@Composable
fun PageRow(
    title: String,
    url: String,
    icons: Map<String, ByteArray>,
    modifier: Modifier = Modifier,
    detail: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val address = remember(url) { PageAddress(url) }
    Row(
        Modifier.background(rowColor).then(modifier).fillMaxWidth().combinedClickable(onLongClick = onLongClick, onClick = onClick)
            .heightIn(min = 62.dp).padding(start = 14.dp, end = if (trailing == null) 14.dp else 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SiteTile(address.host?.let(icons::get), address.host, 42.dp, Modifier.padding(end = 14.dp), MaterialTheme.colorScheme.surfaceContainer)
        Column(Modifier.weight(1f)) {
            Text(
                title.ifEmpty { address.site },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                detail ?: address.site,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

/** What people call a site: the part of its host that says whose it is. */
internal fun nameOf(url: String): String {
    val host = PageAddress(url).host ?: return PageAddress(url).site
    val parts = host.removePrefix("www.").split('.')
    // In "example.co.uk", the second part from the end says nothing yet.
    val name = parts.getOrNull(parts.size - 2)?.takeIf { it.length > 3 || parts.size < 3 } ?: parts.getOrNull(parts.size - 3) ?: host
    return name.replaceFirstChar(Char::titlecase)
}

/** A site in the grid: one that the user put there, or one that the user goes to often. */
private data class Tile(val shortcut: Shortcut, val isOwn: Boolean)

@Composable
private fun Shortcuts(state: HomeState, actions: HomeActions) {
    val visited = state.visited.filter { entry -> state.shortcuts.none { it.url == entry.url } }
    val tiles = state.shortcuts.map { Tile(it, isOwn = true) } +
        visited.take((MAXIMUM_SHORTCUTS - 1 - state.shortcuts.size).coerceAtLeast(0)).map { entry ->
            Tile(Shortcut(nameOf(entry.url), entry.url), isOwn = false)
        }
    var isAdding by rememberSaveable { mutableStateOf(false) }
    var renamed by remember { mutableStateOf<Shortcut?>(null) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
        val columns = (maxWidth / SHORTCUT_WIDTH).toInt().coerceIn(4, 8)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (tiles + null).chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { tile ->
                        Box(Modifier.weight(1f)) {
                            if (tile == null) {
                                ShortcutCell(stringResource(R.string.home_add), onClick = { isAdding = true }, tag = "home_add") {
                                    Box(
                                        Modifier.size(TILE_SIZE).background(MaterialTheme.colorScheme.primaryContainer, StoneShape),
                                        contentAlignment = Alignment.Center,
                                    ) { BrowserIcon(R.drawable.ic_add, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                                }
                            } else {
                                ShortcutTile(
                                    tile = tile,
                                    icon = PageAddress(tile.shortcut.url).host?.let(state.icons::get),
                                    onOpen = { actions.open(tile.shortcut.url) },
                                    onOpenInNewTab = { actions.openInNewTab(tile.shortcut.url) },
                                    onKeep = { actions.add(tile.shortcut) },
                                    onRename = { renamed = tile.shortcut },
                                    onRemove = { actions.remove(tile.shortcut) },
                                )
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    if (isAdding) {
        ShortcutDialog(onDismiss = { isAdding = false }) { shortcut ->
            actions.add(shortcut)
            isAdding = false
        }
    }
    renamed?.let { shortcut ->
        TextDialog(
            title = stringResource(R.string.home_rename),
            label = stringResource(R.string.home_shortcut_name),
            initialText = shortcut.title,
            onDismiss = { renamed = null },
            onSave = { name ->
                actions.replace(shortcut, shortcut.copy(title = name))
                renamed = null
            },
        )
    }
}

@Composable
private fun ShortcutTile(
    tile: Tile,
    icon: ByteArray?,
    onOpen: () -> Unit,
    onOpenInNewTab: () -> Unit,
    onKeep: () -> Unit,
    onRename: () -> Unit,
    onRemove: () -> Unit,
) {
    var hasMenu by remember { mutableStateOf(false) }
    val host = PageAddress(tile.shortcut.url).host
    Box {
        ShortcutCell(tile.shortcut.title, onClick = onOpen, onLongClick = { hasMenu = true }, tag = "home_shortcut") {
            SiteTile(icon, host, TILE_SIZE, Modifier.shadow(2.dp, StoneShape))
        }
        DropdownMenu(hasMenu, onDismissRequest = { hasMenu = false }) {
            @Composable
            fun item(text: Int, action: () -> Unit) = DropdownMenuItem(
                text = { Text(stringResource(text)) },
                onClick = {
                    hasMenu = false
                    action()
                },
            )
            item(R.string.menu_open_in_new_tab, onOpenInNewTab)
            if (tile.isOwn) {
                item(R.string.home_rename, onRename)
                item(R.string.home_remove, onRemove)
            } else {
                item(R.string.home_keep, onKeep)
            }
        }
    }
}

@Composable
private fun ShortcutCell(
    title: String,
    onClick: () -> Unit,
    tag: String,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) = Column(
    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).combinedClickable(onLongClick = onLongClick, onClick = onClick)
        .padding(vertical = 8.dp).testTag(tag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
) {
    content()
    Text(
        title,
        Modifier.padding(horizontal = 2.dp),
        style = MaterialTheme.typography.bodySmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ShortcutDialog(onDismiss: () -> Unit, onSave: (Shortcut) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    val url = (AddressInput.parse(address) as? AddressInput.Address)?.url
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.home_add_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    address,
                    { address = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.home_shortcut_address)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(
                    name,
                    { name = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.home_shortcut_name)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (url != null) onSave(Shortcut(name.trim().ifEmpty { nameOf(url) }, url)) },
                enabled = url != null,
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** What a private tab keeps, and what it does not, in the lagoon at night. */
@Composable
private fun PrivateHomePage(padding: PaddingValues, modifier: Modifier) {
    val water = rememberWaterState()
    Box(modifier.fillMaxSize().ripplesIn(water).testTag("home")) {
        WaterSurface(Modifier.matchParentSize(), water)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(padding)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.Bottom),
        ) {
            Text(stringResource(R.string.private_title), color = Color.White, style = MaterialTheme.typography.displayMediumEmphasized)
            PrivateFact(R.drawable.ic_history, R.string.private_forgets)
            PrivateFact(R.drawable.ic_visible, R.string.private_keeps)
        }
    }
}

@Composable
private fun PrivateFact(@DrawableRes icon: Int, @StringRes text: Int) = Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    BrowserIcon(icon, null, Modifier.size(24.dp), LocalWater.current.shallow)
    Text(stringResource(text), color = Color.White.copy(alpha = 0.86f), style = MaterialTheme.typography.bodyLarge)
}

private val TILE_SIZE = 58.dp
private val SHORTCUT_WIDTH = 76.dp
private const val MAXIMUM_SHORTCUTS = 12
private const val MAXIMUM_ROWS = 5
