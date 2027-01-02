package io.github.joynix28.browser.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.Bookmark
import io.github.joynix28.browser.data.BookmarkFile
import io.github.joynix28.browser.data.BookmarkFolder
import io.github.joynix28.browser.pages.HomeScreen
import io.github.joynix28.browser.pages.PageAddress
import kotlinx.coroutines.launch

/** The pages that the user kept, in folders. */
@Composable
fun BookmarksScreen(browser: Browser, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val dao = browser.database.bookmarks()
    val bookmarks by remember(browser) { dao.all() }.collectAsStateWithLifecycle(null)
    val folders by remember(browser) { dao.folders() }.collectAsStateWithLifecycle(emptyList())
    val icons by browser.icons.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    var folderId by rememberSaveable { mutableStateOf<Long?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var dialog by remember { mutableStateOf<BookmarkDialog?>(null) }
    val folder = folders.find { it.id == folderId }

    fun goUp() {
        if (query.isNotEmpty()) query = "" else if (folder != null) folderId = folder.parent else onBack()
    }
    BackHandler(enabled = query.isNotEmpty() || folder != null, onBack = ::goUp)

    fun remove(bookmark: Bookmark) = scope.launch {
        dao.remove(bookmark.url)
        val result = snackbar.showSnackbar(
            resources.getString(R.string.bookmark_removed),
            resources.getString(R.string.action_undo),
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) dao.add(bookmark)
    }

    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) scope.launch { snackbar.showSnackbar(describeImport(browser, file, folderId, resources::getQuantityString)) }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { file ->
        if (file != null) {
            scope.launch {
                val isDone = browser.exportBookmarks(file)
                snackbar.showSnackbar(resources.getString(if (isDone) R.string.bookmarks_exported else R.string.file_failed))
            }
        }
    }

    BrowserPage(
        folder?.name ?: stringResource(R.string.bookmarks),
        ::goUp,
        actions = {
            IconButton(onClick = { dialog = BookmarkDialog.NewFolder }) {
                BrowserIcon(R.drawable.ic_new_folder, stringResource(R.string.bookmarks_new_folder))
            }
            IconButton(onClick = { dialog = BookmarkDialog.More }, Modifier.testTag("bookmarks_more")) {
                BrowserIcon(R.drawable.ic_more, stringResource(R.string.action_menu))
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val all = bookmarks ?: return@BrowserPage
        if (all.isEmpty() && folders.isEmpty()) {
            EmptyPage(
                R.drawable.ic_bookmark,
                stringResource(R.string.bookmarks_empty_title),
                stringResource(R.string.bookmarks_empty_text),
                Modifier.padding(padding),
            )
            return@BrowserPage
        }
        Library(
            shown = shownIn(all, folders, folder?.id, query),
            all = all,
            icons = icons,
            query = query,
            onQuery = { query = it },
            onOpenFolder = { folderId = it.id },
            onEditFolder = { dialog = BookmarkDialog.EditFolder(it) },
            onOpen = { onOpen(it.url) },
            onShowMore = { dialog = BookmarkDialog.Actions(it) },
            padding = padding,
        )
    }

    fun close() {
        dialog = null
    }
    when (val shown = dialog) {
        null -> {}
        BookmarkDialog.More -> BrowserSheet(::close) {
            RowGroup(Modifier.padding(bottom = 24.dp)) {
                MenuRow(R.drawable.ic_download, R.string.bookmarks_import, {
                    close()
                    import.launch(arrayOf("text/html", "application/xhtml+xml", "application/octet-stream"))
                })
                MenuRow(R.drawable.ic_share, R.string.bookmarks_export, {
                    close()
                    export.launch("${resources.getString(R.string.bookmarks)}.html")
                })
            }
        }
        BookmarkDialog.NewFolder -> NameDialog(R.string.bookmarks_new_folder, "", ::close) { name ->
            close()
            scope.launch { dao.addFolder(BookmarkFolder(name = name, parent = folderId, createdAt = System.currentTimeMillis())) }
        }
        is BookmarkDialog.EditFolder -> FolderDialog(
            shown.folder,
            onRename = { name ->
                close()
                scope.launch { dao.updateFolder(shown.folder.copy(name = name)) }
            },
            onRemove = {
                close()
                scope.launch { dao.removeFolder(shown.folder) }
            },
            onDismiss = ::close,
        )
        is BookmarkDialog.Actions -> BookmarkSheet(
            browser,
            shown.bookmark,
            icons,
            onChoose = { dialog = it },
            onRemove = {
                close()
                remove(shown.bookmark)
            },
            onDismiss = ::close,
        )
        is BookmarkDialog.Edit -> EditBookmarkDialog(shown.bookmark, ::close) { bookmark ->
            close()
            scope.launch { dao.update(bookmark) }
        }
        is BookmarkDialog.Move -> MoveDialog(shown.bookmark.folder, folders, ::close) { target ->
            close()
            scope.launch { dao.update(shown.bookmark.copy(folder = target)) }
        }
    }
}

private suspend fun describeImport(browser: Browser, file: Uri, folder: Long?, describe: (Int, Int, Int) -> String): String {
    val count = browser.importBookmarks(file, folder)
    return describe(R.plurals.bookmarks_imported, count, count)
}

/** What the user is asked about a bookmark or a folder. */
private sealed interface BookmarkDialog {
    data object More : BookmarkDialog

    data object NewFolder : BookmarkDialog

    data class EditFolder(val folder: BookmarkFolder) : BookmarkDialog

    data class Actions(val bookmark: Bookmark) : BookmarkDialog

    data class Edit(val bookmark: Bookmark) : BookmarkDialog

    data class Move(val bookmark: Bookmark) : BookmarkDialog
}

/** What the screen shows of all there is. */
data class ShownBookmarks(val folders: List<BookmarkFolder>, val pages: List<Bookmark>)

/** What is in a folder, or what goes with the words that the user looks for, wherever it is. */
fun shownIn(bookmarks: List<Bookmark>, folders: List<BookmarkFolder>, folder: Long?, query: String): ShownBookmarks {
    val words = query.trim().split(Regex("""\s+""")).filter(String::isNotEmpty)
    if (words.isEmpty()) {
        // A bookmark whose folder is gone must not be out of reach.
        val known = folders.map(BookmarkFolder::id).toSet()
        return ShownBookmarks(
            folders.filter { it.parent.takeIf(known::contains) == folder },
            bookmarks.filter { it.folder.takeIf(known::contains) == folder },
        )
    }
    return ShownBookmarks(
        folders.filter { candidate -> words.all { candidate.name.contains(it, ignoreCase = true) } },
        bookmarks.filter { candidate ->
            words.all { candidate.title.contains(it, ignoreCase = true) || candidate.url.contains(it, ignoreCase = true) }
        },
    )
}

@Composable
private fun Library(
    shown: ShownBookmarks,
    all: List<Bookmark>,
    icons: Map<String, ByteArray>,
    query: String,
    onQuery: (String) -> Unit,
    onOpenFolder: (BookmarkFolder) -> Unit,
    onEditFolder: (BookmarkFolder) -> Unit,
    onOpen: (Bookmark) -> Unit,
    onShowMore: (Bookmark) -> Unit,
    padding: PaddingValues,
) = LazyVerticalGrid(
    GridCells.Adaptive(160.dp),
    Modifier.fillMaxSize().testTag("bookmarks"),
    contentPadding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = padding.calculateTopPadding(),
        bottom = padding.calculateBottomPadding() + 24.dp,
    ),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    item(key = "search", span = { GridItemSpan(maxLineSpan) }) {
        SearchField(query, onQuery, stringResource(R.string.bookmarks_search))
    }
    items(shown.folders, key = { "folder ${it.id}" }) { folder ->
        FolderCard(
            folder,
            all.filter { it.folder == folder.id },
            icons,
            onOpen = { onOpenFolder(folder) },
            onEdit = { onEditFolder(folder) },
            Modifier.animateItem(),
        )
    }
    items(shown.pages, key = { "page ${it.id}" }, span = { GridItemSpan(maxLineSpan) }) { bookmark ->
        BookmarkCard(bookmark, icons, onOpen = { onOpen(bookmark) }, onShowMore = { onShowMore(bookmark) }, Modifier.animateItem())
    }
}

/** A field to look for something in a list. */
@Composable
fun SearchField(query: String, onQuery: (String) -> Unit, label: String, modifier: Modifier = Modifier) = TextField(
    value = query,
    onValueChange = onQuery,
    modifier = modifier.fillMaxWidth().testTag("search_field"),
    placeholder = { Text(label) },
    leadingIcon = { BrowserIcon(R.drawable.ic_search, null) },
    trailingIcon = if (query.isEmpty()) {
        null
    } else {
        { IconButton(onClick = { onQuery("") }) { BrowserIcon(R.drawable.ic_close, stringResource(R.string.action_clear)) } }
    },
    singleLine = true,
    shape = MaterialTheme.shapes.extraLarge,
    colors = TextFieldDefaults.colors(
        focusedContainerColor = cardColor,
        unfocusedContainerColor = cardColor,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
    ),
)

@Composable
private fun FolderCard(
    folder: BookmarkFolder,
    pages: List<Bookmark>,
    icons: Map<String, ByteArray>,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier,
) {
    val shape = MaterialTheme.shapes.extraLarge
    Column(
        modifier.clip(shape).background(cardColor).lightEdge(shape).clickable(onClick = onOpen).padding(start = 16.dp, top = 16.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.padding(end = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (pages.isEmpty()) {
                BrowserIcon(R.drawable.ic_folder, null, Modifier.size(32.dp), MaterialTheme.colorScheme.primary)
            }
            pages.take(MAXIMUM_ICONS_OF_FOLDER).forEach { page ->
                val host = PageAddress(page.url).host
                SiteTile(icons[host], host, 32.dp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    folder.name,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    pluralStringResource(R.plurals.bookmarks_count, pages.size, pages.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onEdit) { BrowserIcon(R.drawable.ic_more, stringResource(R.string.bookmarks_edit_folder, folder.name)) }
        }
    }
}

private const val MAXIMUM_ICONS_OF_FOLDER = 3

@Composable
private fun BookmarkCard(
    bookmark: Bookmark,
    icons: Map<String, ByteArray>,
    onOpen: () -> Unit,
    onShowMore: () -> Unit,
    modifier: Modifier,
) {
    val address = remember(bookmark.url) { PageAddress(bookmark.url) }
    val shape = MaterialTheme.shapes.extraLarge
    Row(
        modifier.fillMaxWidth().clip(shape).background(cardColor).lightEdge(shape).clickable(onClick = onOpen)
            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SiteTile(icons[address.host], address.host, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(
                bookmark.title.ifBlank { address.site },
                style = MaterialTheme.typography.titleSmallEmphasized,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                address.site,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
            )
        }
        if (bookmark.isPinned) BrowserIcon(R.drawable.ic_pin, null, Modifier.size(18.dp), MaterialTheme.colorScheme.primary)
        IconButton(onClick = onShowMore) { BrowserIcon(R.drawable.ic_more, stringResource(R.string.bookmark_more, bookmark.title)) }
    }
}

/** What can be done with a page that the user kept. */
@Composable
private fun BookmarkSheet(
    browser: Browser,
    bookmark: Bookmark,
    icons: Map<String, ByteArray>,
    onChoose: (BookmarkDialog) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val address = PageAddress(bookmark.url)

    fun choose(action: () -> Unit): () -> Unit = {
        onDismiss()
        action()
    }

    BrowserSheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                Modifier.padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SiteTile(icons[address.host], address.host, 48.dp)
                Column {
                    Text(bookmark.title, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        address.site,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            RowGroup {
                MenuRow(R.drawable.ic_tab, R.string.menu_open_link, choose { browser.tabs.open(bookmark.url) })
                MenuRow(R.drawable.ic_private, R.string.menu_open_link_private, choose { browser.tabs.open(bookmark.url, isPrivate = true) })
            }
            RowGroup {
                MenuRow(
                    R.drawable.ic_pin,
                    if (bookmark.isPinned) R.string.bookmark_unpin else R.string.bookmark_pin,
                    choose { scope.launch { browser.database.bookmarks().update(bookmark.copy(isPinned = !bookmark.isPinned)) } },
                )
                if (HomeScreen.canPin(context)) {
                    MenuRow(R.drawable.ic_add_to_home, R.string.add_to_home_screen, choose {
                        HomeScreen.pin(context, bookmark.url, bookmark.title, icons[address.host])
                    })
                }
                MenuRow(R.drawable.ic_edit, R.string.bookmark_edit, { onChoose(BookmarkDialog.Edit(bookmark)) })
                MenuRow(R.drawable.ic_folder, R.string.bookmark_move, { onChoose(BookmarkDialog.Move(bookmark)) })
            }
            RowGroup {
                MenuRow(R.drawable.ic_link, R.string.menu_copy_link, choose { browser.clipboard.copy(bookmark.url) })
                MenuRow(R.drawable.ic_share, R.string.action_share, choose { share(context, bookmark.url, bookmark.title) })
                MenuRow(R.drawable.ic_delete, R.string.bookmark_remove, onRemove)
            }
        }
    }
}

@Composable
private fun NameDialog(title: Int, name: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(onClick = { onSave(text.trim()) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                text,
                { text = it },
                Modifier.fillMaxWidth().testTag("name"),
                label = { Text(stringResource(R.string.bookmark_title)) },
                singleLine = true,
            )
        },
    )
}

@Composable
private fun FolderDialog(folder: BookmarkFolder, onRename: (String) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var isRenaming by remember { mutableStateOf(false) }
    if (isRenaming) return NameDialog(R.string.bookmarks_rename_folder, folder.name, onDismiss, onRename)
    BrowserSheet(onDismiss) {
        Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(folder.name, Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleLargeEmphasized)
            RowGroup {
                MenuRow(R.drawable.ic_edit, R.string.bookmarks_rename_folder, { isRenaming = true })
                MenuRow(R.drawable.ic_delete, R.string.bookmarks_remove_folder, onRemove)
            }
            Text(
                stringResource(R.string.bookmarks_remove_folder_text),
                Modifier.padding(horizontal = 24.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EditBookmarkDialog(bookmark: Bookmark, onDismiss: () -> Unit, onSave: (Bookmark) -> Unit) {
    var title by rememberSaveable { mutableStateOf(bookmark.title) }
    var url by rememberSaveable { mutableStateOf(bookmark.url) }
    val isUsable = PageAddress(url.trim()).run { host != null && (scheme == "https" || scheme == "http") }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(onClick = { onSave(bookmark.copy(title = title.trim(), url = url.trim())) }, enabled = title.isNotBlank() && isUsable) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        title = { Text(stringResource(R.string.bookmark_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.bookmark_title)) }, singleLine = true)
                OutlinedTextField(
                    url,
                    { url = it },
                    label = { Text(stringResource(R.string.search_engine_address)) },
                    isError = !isUsable,
                    singleLine = true,
                )
            }
        },
    )
}

@Composable
private fun MoveDialog(current: Long?, folders: List<BookmarkFolder>, onDismiss: () -> Unit, onMove: (Long?) -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    title = { Text(stringResource(R.string.bookmark_move)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            val choices = listOf<Pair<Long?, String>>(null to stringResource(R.string.bookmarks)) + folders.map { it.id to it.name }
            choices.forEach { (id, name) ->
                Row(
                    Modifier.fillMaxWidth().selectable(id == current, role = Role.RadioButton) { onMove(id) }.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(id == current, onClick = null)
                    Box(Modifier.weight(1f)) { Text(name, style = MaterialTheme.typography.bodyLarge) }
                }
            }
        }
    },
)
