package io.github.joynix28.browser.ui

import android.content.ActivityNotFoundException
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.Bookmark
import io.github.joynix28.browser.data.FinishedDownload
import io.github.joynix28.browser.data.HistoryEntry
import io.github.joynix28.browser.downloads.DownloadNotifications
import io.github.joynix28.browser.engine.DownloadState
import io.github.joynix28.browser.pages.LocalFiles
import io.github.joynix28.browser.pages.PageAddress
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun BookmarksScreen(browser: Browser, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val bookmarks by remember(browser) { browser.database.bookmarks().all() }.collectAsStateWithLifecycle(null)
    val icons by browser.icons.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    var edited by remember { mutableStateOf<Bookmark?>(null) }

    BrowserPage(stringResource(R.string.bookmarks), onBack, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        val items = bookmarks ?: return@BrowserPage
        if (items.isEmpty()) {
            EmptyPage(
                R.drawable.ic_bookmark,
                stringResource(R.string.bookmarks_empty_title),
                stringResource(R.string.bookmarks_empty_text),
                Modifier.padding(padding),
            )
            return@BrowserPage
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            items(items, key = Bookmark::id) { bookmark ->
                PageRow(
                    title = bookmark.title,
                    url = bookmark.url,
                    icons = icons,
                    onClick = { onOpen(bookmark.url) },
                    modifier = Modifier.animateItem(),
                ) {
                    Row {
                        IconButton(onClick = { edited = bookmark }) {
                            BrowserIcon(R.drawable.ic_edit, stringResource(R.string.bookmark_edit))
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    browser.database.bookmarks().remove(bookmark.url)
                                    val result = snackbar.showSnackbar(
                                        resources.getString(R.string.bookmark_removed),
                                        resources.getString(R.string.action_undo),
                                        duration = SnackbarDuration.Long,
                                    )
                                    if (result == SnackbarResult.ActionPerformed) browser.database.bookmarks().add(bookmark)
                                }
                            },
                        ) { BrowserIcon(R.drawable.ic_delete, stringResource(R.string.bookmark_remove)) }
                    }
                }
            }
        }
    }
    edited?.let { bookmark ->
        EditBookmarkDialog(
            bookmark,
            onSave = { title ->
                scope.launch { browser.database.bookmarks().update(bookmark.copy(title = title)) }
                edited = null
            },
            onDismiss = { edited = null },
        )
    }
}

@Composable
private fun EditBookmarkDialog(bookmark: Bookmark, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf(bookmark.title) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(onClick = { onSave(title.trim()) }, enabled = title.isNotBlank()) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        title = { Text(stringResource(R.string.bookmark_edit)) },
        text = {
            OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.bookmark_title)) }, singleLine = true)
        },
    )
}

@Composable
fun HistoryScreen(browser: Browser, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val history by remember(browser) { browser.database.history().latest(MAXIMUM_ENTRIES) }.collectAsStateWithLifecycle(null)
    val icons by browser.icons.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var isClearing by remember { mutableStateOf(false) }

    BrowserPage(
        stringResource(R.string.history),
        onBack,
        actions = {
            if (!history.isNullOrEmpty()) {
                IconButton(onClick = { isClearing = true }) {
                    BrowserIcon(R.drawable.ic_delete, stringResource(R.string.history_clear))
                }
            }
        },
    ) { padding ->
        val entries = history ?: return@BrowserPage
        if (entries.isEmpty()) {
            EmptyPage(
                R.drawable.ic_history,
                stringResource(R.string.history_empty_title),
                stringResource(R.string.history_empty_text),
                Modifier.padding(padding),
            )
            return@BrowserPage
        }
        val zone = remember { ZoneId.systemDefault() }
        val days = remember(entries) { entries.groupBy { dayOf(it, zone) } }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            days.forEach { (day, entriesOfDay) ->
                item(key = "day $day") {
                    val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
                    SectionTitle(
                        DateUtils.getRelativeTimeSpanString(start, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString(),
                    )
                }
                items(entriesOfDay, key = HistoryEntry::url) { entry ->
                    PageRow(entry.title, entry.url, icons, { onOpen(entry.url) }, Modifier.animateItem()) {
                        IconButton(onClick = { scope.launch { browser.database.history().remove(entry.url) } }) {
                            BrowserIcon(R.drawable.ic_close, stringResource(R.string.history_remove))
                        }
                    }
                }
            }
        }
    }
    if (isClearing) {
        AlertDialog(
            onDismissRequest = { isClearing = false },
            confirmButton = {
                Button(
                    onClick = {
                        isClearing = false
                        scope.launch { browser.clearBrowsingData(history = true, icons = false) }
                    },
                ) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { isClearing = false }) { Text(stringResource(R.string.action_cancel)) } },
            title = { Text(stringResource(R.string.history_clear_title)) },
            text = { Text(stringResource(R.string.history_clear_text)) },
        )
    }
}

private const val MAXIMUM_ENTRIES = 1000

private fun dayOf(entry: HistoryEntry, zone: ZoneId): LocalDate = Instant.ofEpochMilli(entry.lastVisit).atZone(zone).toLocalDate()

@Composable
private fun PageRow(
    title: String,
    url: String,
    icons: Map<String, ByteArray>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit,
) {
    val address = remember(url) { PageAddress(url) }
    ListRow(
        headlineContent = { Text(title.ifBlank { address.site }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = modifier.clickable(onClick = onClick),
        supportingContent = { Text(url, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingContent = { SiteIconImage(icons[address.host], address.host) },
        trailingContent = trailing,
    )
}

@Composable
fun DownloadsScreen(browser: Browser, onShowPage: () -> Unit, onBack: () -> Unit) {
    val pickDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { document ->
        if (document != null) {
            browser.openDocument(document)
            onShowPage()
        }
    }
    val active by browser.downloads.active.collectAsStateWithLifecycle()
    val finished by remember(browser) { browser.downloads.finished }.collectAsStateWithLifecycle(null)
    BrowserPage(
        stringResource(R.string.downloads),
        onBack,
        actions = {
            IconButton(onClick = { pickDocument.launch(LocalFiles.types) }) {
                BrowserIcon(R.drawable.ic_folder, stringResource(R.string.downloads_open_file))
            }
            if (!finished.isNullOrEmpty()) {
                IconButton(onClick = browser.downloads::clearList) {
                    BrowserIcon(R.drawable.ic_clear_all, stringResource(R.string.downloads_clear))
                }
            }
        },
    ) { padding ->
        val files = finished ?: return@BrowserPage
        if (active.isEmpty() && files.isEmpty()) {
            EmptyPage(
                R.drawable.ic_download,
                stringResource(R.string.downloads_empty_title),
                stringResource(R.string.downloads_empty_text),
                Modifier.padding(padding),
            )
            return@BrowserPage
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            items(active, key = { "active ${it.id}" }) { ActiveDownloadRow(browser, it, Modifier.animateItem()) }
            items(files, key = { "file ${it.id}" }) { FinishedDownloadRow(browser, it, Modifier.animateItem()) }
        }
    }
}

@Composable
private fun ActiveDownloadRow(browser: Browser, download: DownloadState, modifier: Modifier) {
    val context = LocalContext.current
    val downloaded = Formatter.formatShortFileSize(context, download.downloadedSize)
    val status = when (download.status) {
        DownloadState.Status.Paused -> stringResource(R.string.download_paused)
        DownloadState.Status.Failed -> stringResource(R.string.download_failed)
        else -> download.totalSize?.let {
            stringResource(R.string.download_progress, downloaded, Formatter.formatShortFileSize(context, it))
        } ?: downloaded
    }
    Column(modifier.fillMaxWidth()) {
        ListRow(
            headlineContent = { Text(download.fileName, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) },
            supportingContent = { Text(status) },
            leadingContent = { BrowserIcon(R.drawable.ic_download, null) },
            trailingContent = {
                Row {
                    when {
                        download.status == DownloadState.Status.InProgress -> IconButton(onClick = { browser.downloads.pause(download.id) }) {
                            BrowserIcon(R.drawable.ic_pause, stringResource(R.string.action_pause))
                        }
                        download.status == DownloadState.Status.Paused -> IconButton(onClick = { browser.downloads.resume(download.id) }) {
                            BrowserIcon(R.drawable.ic_play, stringResource(R.string.action_resume))
                        }
                        download.canRetry -> IconButton(onClick = { browser.downloads.retry(download.id) }) {
                            BrowserIcon(R.drawable.ic_refresh, stringResource(R.string.action_retry))
                        }
                    }
                    IconButton(onClick = { browser.downloads.cancel(download.id) }) {
                        BrowserIcon(R.drawable.ic_close, stringResource(R.string.action_cancel))
                    }
                }
            },
        )
        if (download.status == DownloadState.Status.InProgress) {
            val progress = download.progress
            val barModifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            if (progress != null) LinearWavyProgressIndicator({ progress }, barModifier) else LinearWavyProgressIndicator(barModifier)
        }
    }
}

@Composable
private fun FinishedDownloadRow(browser: Browser, download: FinishedDownload, modifier: Modifier) {
    val context = LocalContext.current
    var cannotOpen by remember { mutableStateOf(false) }
    ListRow(
        headlineContent = { Text(download.fileName, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) },
        modifier = modifier.clickable {
            try {
                context.startActivity(DownloadNotifications.viewIntent(download.contentUri.toUri(), download.mimeType))
            } catch (_: ActivityNotFoundException) {
                cannotOpen = true
            } catch (_: SecurityException) {
                // The user deleted the file, or moved it elsewhere.
                cannotOpen = true
            }
        },
        supportingContent = {
            Text(
                if (cannotOpen) {
                    stringResource(R.string.download_cannot_open)
                } else {
                    Formatter.formatShortFileSize(context, download.size)
                },
            )
        },
        leadingContent = { BrowserIcon(R.drawable.ic_download_done, null) },
        trailingContent = {
            IconButton(onClick = { browser.downloads.removeFromList(download.id) }) {
                BrowserIcon(R.drawable.ic_close, stringResource(R.string.downloads_remove))
            }
        },
    )
}
