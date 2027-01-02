package io.github.joynix28.browser.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.HistoryEntry
import io.github.joynix28.browser.home.Shortcut
import io.github.joynix28.browser.home.ShortcutStore
import io.github.joynix28.browser.pages.AddressInput
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.tabs.Tab
import kotlinx.coroutines.delay
import kotlinx.serialization.json.add
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What a new tab shows: the sites that the user goes to, and where the user was last. */
@Composable
fun HomePage(browser: Browser, settings: BrowserSettings, tab: Tab?, actions: BrowserActions, modifier: Modifier = Modifier) {
    if (tab?.isPrivate == true) return PrivateHomePage(modifier)
    val home = settings.look.home
    val icons by browser.icons.collectAsStateWithLifecycle()
    val bookmarks by browser.database.bookmarks().all().collectAsStateWithLifecycle(emptyList())
    val visited by remember { browser.database.history().mostVisited(MAXIMUM_SHORTCUTS) }.collectAsStateWithLifecycle(emptyList())
    val latest by remember { browser.database.history().latest(MAXIMUM_ROWS) }.collectAsStateWithLifecycle(emptyList())
    val shortcuts by browser.shortcuts.all.collectAsStateWithLifecycle()
    val picture by browser.homePicture.image.collectAsStateWithLifecycle()

    fun open(url: String) {
        if (tab == null) browser.tabs.open(url) else browser.tabs.load(tab.id, url)
    }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).testTag("home")) {
        val hasPicture = home.hasPicture && picture != null
        picture?.takeIf { home.hasPicture }?.let {
            Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            // The same color over all of the picture, for what is written on it to be read.
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)) {
            item("name") { NameRow(onPrivate = { browser.tabs.open(url = null, isPrivate = true) }) }
            if (home.showsClock) item("clock") { Clock() }
            if (home.showsShortcuts) {
                item("shortcuts") {
                    Shortcuts(
                        shortcuts = shortcuts,
                        visited = visited.filter { entry -> shortcuts.none { it.url == entry.url } },
                        icons = icons,
                        onOpen = ::open,
                        onOpenInNewTab = { browser.tabs.open(it) },
                        edits = browser.shortcuts,
                        hasPicture = hasPicture,
                    )
                }
            }
            val last = latest.firstOrNull()
            if (home.showsLastPage && last != null) {
                item("last-title") { SectionTitle(stringResource(R.string.home_last_page)) }
                item("last") { PageRow(last.title, last.url, icons, onClick = { open(last.url) }) }
            }
            if (home.showsBookmarks && bookmarks.isNotEmpty()) {
                item("bookmarks-title") {
                    SectionHeader(stringResource(R.string.bookmarks), "home_bookmarks") { actions.open(Screen.Bookmarks) }
                }
                val first = bookmarks.sortedByDescending { it.isPinned }.take(MAXIMUM_ROWS)
                items(first, key = { "bookmark-${it.id}" }) { PageRow(it.title, it.url, icons, onClick = { open(it.url) }) }
            }
            if (home.showsHistory && latest.size > 1) {
                item("history-title") { SectionHeader(stringResource(R.string.history), "home_history") { actions.open(Screen.History) } }
                items(latest.drop(if (home.showsLastPage) 1 else 0), key = { "history-${it.url}" }) {
                    PageRow(it.title, it.url, icons, onClick = { open(it.url) })
                }
            }
            item("customize") {
                TextButton(
                    onClick = { actions.open(Screen.Settings(SettingsPage.Home)) },
                    modifier = Modifier.padding(start = 4.dp, top = 16.dp).testTag("home_customize"),
                ) { Text(stringResource(R.string.home_customize)) }
            }
        }
    }
}

/** The name of the browser, and the way to tabs that keep nothing. */
@Composable
private fun NameRow(onPrivate: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Image(
        painterResource(R.drawable.ic_logo),
        contentDescription = null,
        modifier = Modifier.size(24.dp),
        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
    )
    Text(
        stringResource(R.string.app_name),
        Modifier.weight(1f).padding(start = 10.dp),
        style = MaterialTheme.typography.titleLarge,
    )
    IconButton(onPrivate, Modifier.testTag("home_private")) {
        BrowserIcon(R.drawable.ic_private, stringResource(R.string.action_new_private_tab))
    }
}

@Composable
private fun SectionHeader(title: String, tag: String, onShowAll: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(top = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    SectionTitle(title, Modifier.weight(1f))
    TextButton(onShowAll, Modifier.padding(end = 4.dp, top = 10.dp).testTag(tag)) { Text(stringResource(R.string.action_show_all)) }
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
        modifier.fillMaxWidth().combinedClickable(onLongClick = onLongClick, onClick = onClick).heightIn(min = 56.dp)
            .padding(start = 16.dp, end = if (trailing == null) 16.dp else 4.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SiteIconImage(address.host?.let(icons::get), address.host, Modifier.padding(end = 16.dp), size = 28.dp)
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

/** A site in the grid: one that the user put there, or one that the user goes to often. */
private data class Tile(val shortcut: Shortcut, val isOwn: Boolean)

@Composable
private fun Shortcuts(
    shortcuts: List<Shortcut>,
    visited: List<HistoryEntry>,
    icons: Map<String, ByteArray>,
    onOpen: (String) -> Unit,
    onOpenInNewTab: (String) -> Unit,
    edits: ShortcutStore,
    hasPicture: Boolean,
) {
    val tiles = shortcuts.map { Tile(it, isOwn = true) } +
        visited.take((MAXIMUM_SHORTCUTS - 1 - shortcuts.size).coerceAtLeast(0)).map { entry ->
            Tile(Shortcut(PageAddress(entry.url).site.removePrefix("www."), entry.url), isOwn = false)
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
                                        Modifier.size(TILE_SIZE).border(
                                            1.5.dp,
                                            MaterialTheme.colorScheme.outlineVariant,
                                            RoundedCornerShape(TILE_SIZE * 0.22f),
                                        ),
                                        contentAlignment = Alignment.Center,
                                    ) { BrowserIcon(R.drawable.ic_add, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                            } else {
                                ShortcutTile(
                                    tile = tile,
                                    icon = PageAddress(tile.shortcut.url).host?.let(icons::get),
                                    hasPicture = hasPicture,
                                    onOpen = { onOpen(tile.shortcut.url) },
                                    onOpenInNewTab = { onOpenInNewTab(tile.shortcut.url) },
                                    onKeep = { edits.add(tile.shortcut) },
                                    onRename = { renamed = tile.shortcut },
                                    onRemove = { edits.remove(tile.shortcut) },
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
            edits.add(shortcut)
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
                edits.replace(shortcut, shortcut.copy(title = name))
                renamed = null
            },
        )
    }
}

@Composable
private fun ShortcutTile(
    tile: Tile,
    icon: ByteArray?,
    hasPicture: Boolean,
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
            SiteTile(
                icon,
                host,
                TILE_SIZE,
                if (hasPicture) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(TILE_SIZE * 0.22f)) else Modifier,
            )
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
                onClick = { if (url != null) onSave(Shortcut(name.trim().ifEmpty { PageAddress(url).site.removePrefix("www.") }, url)) },
                enabled = url != null,
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun Clock() {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay((60 - now.second) * 1000L)
        }
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(now.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)), style = MaterialTheme.typography.displayMedium)
        Text(
            now.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** What a private tab keeps, and what it does not. */
@Composable
private fun PrivateHomePage(modifier: Modifier) = Column(
    modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp, vertical = 32.dp).testTag("home"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    BrowserIcon(R.drawable.ic_private, null, Modifier.size(36.dp), MaterialTheme.colorScheme.primary)
    Text(stringResource(R.string.private_title), style = MaterialTheme.typography.headlineSmall)
    Text(stringResource(R.string.private_forgets), style = MaterialTheme.typography.bodyLarge)
    Text(
        stringResource(R.string.private_keeps),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private val TILE_SIZE = 52.dp
private val SHORTCUT_WIDTH = 92.dp
private const val MAXIMUM_SHORTCUTS = 12
private const val MAXIMUM_ROWS = 5
