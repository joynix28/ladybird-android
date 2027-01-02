// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.content.Context
import android.content.Intent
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.FinishedDownload
import io.github.joynix28.browser.data.HistoryEntry
import io.github.joynix28.browser.data.escapeForLike
import io.github.joynix28.browser.engine.DownloadState
import io.github.joynix28.browser.pages.LocalFiles
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.DownloadRemoval
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun HistoryScreen(browser: Browser, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val dao = browser.database.history()
    var query by rememberSaveable { mutableStateOf("") }
    val history by remember(browser, query) {
        if (query.isBlank()) dao.latest(MAXIMUM_ENTRIES) else dao.find(escapeForLike(query.trim()), MAXIMUM_ENTRIES)
    }.collectAsStateWithLifecycle(null)
    val closed by browser.tabs.closed.collectAsStateWithLifecycle()
    val icons by browser.icons.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var isClearing by remember { mutableStateOf(false) }

    BrowserPage(
        stringResource(R.string.history),
        onBack,
        actions = {
            IconButton(onClick = { isClearing = true }, Modifier.testTag("history_clear")) {
                BrowserIcon(R.drawable.ic_clean, stringResource(R.string.clear_data))
            }
        },
    ) { padding ->
        val entries = history ?: return@BrowserPage
        if (entries.isEmpty() && query.isEmpty() && closed.isEmpty()) {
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
            item(key = "search") {
                SearchField(query, { query = it }, stringResource(R.string.history_search), Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            if (closed.isNotEmpty() && query.isEmpty()) {
                item(key = "closed") { SectionTitle(stringResource(R.string.history_closed_tabs)) }
                items(closed.take(MAXIMUM_CLOSED_TABS), key = { "closed ${it.id}" }) { tab ->
                    PageRow(tab.title, tab.url, icons, Modifier.animateItem(), trailing = {
                        BrowserIcon(R.drawable.ic_undo, stringResource(R.string.history_reopen))
                    }) { browser.tabs.reopenClosedTab(tab.id) }
                }
            }
            days.forEach { (day, entriesOfDay) ->
                item(key = "day $day") {
                    val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
                    SectionTitle(
                        DateUtils.getRelativeTimeSpanString(start, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString(),
                    )
                }
                items(entriesOfDay, key = HistoryEntry::url) { entry ->
                    PageRow(entry.title, entry.url, icons, Modifier.animateItem(), trailing = {
                        IconButton(onClick = { scope.launch { dao.remove(entry.url) } }) {
                            BrowserIcon(R.drawable.ic_close, stringResource(R.string.history_remove))
                        }
                    }) { onOpen(entry.url) }
                }
            }
        }
    }
    if (isClearing) {
        ClearDataSheet(
            onClear = { choices, period ->
                isClearing = false
                scope.launch { browser.clear(choices, period) }
            },
            onDismiss = { isClearing = false },
        )
    }
}

private const val MAXIMUM_CLOSED_TABS = 5
private const val MAXIMUM_ENTRIES = 1000

private fun dayOf(entry: HistoryEntry, zone: ZoneId): LocalDate = Instant.ofEpochMilli(entry.lastVisit).atZone(zone).toLocalDate()

@Composable
fun DownloadsScreen(browser: Browser, settings: BrowserSettings, onShowPage: () -> Unit, onBack: () -> Unit) {
    val pickDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { document ->
        if (document != null) {
            browser.openDocument(document)
            onShowPage()
        }
    }
    val active by browser.downloads.active.collectAsStateWithLifecycle()
    val finished by remember(browser) { browser.downloads.finished }.collectAsStateWithLifecycle(null)
    var removing by remember { mutableStateOf<FinishedDownload?>(null) }

    fun remove(download: FinishedDownload) = when (settings.downloadRemoval) {
        DownloadRemoval.Ask -> removing = download
        DownloadRemoval.DeleteFile -> browser.downloads.remove(download, deletesFile = true)
        DownloadRemoval.KeepFile -> browser.downloads.remove(download, deletesFile = false)
    }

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
            items(files, key = { "file ${it.id}" }) { FinishedDownloadRow(browser, it, Modifier.animateItem(), onRemove = { remove(it) }) }
        }
    }
    removing?.let { download ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.downloads_remove_title)) },
            text = { Text(download.fileName) },
            confirmButton = {
                TextButton({
                    browser.downloads.remove(download, deletesFile = true)
                    removing = null
                }) { Text(stringResource(R.string.downloads_removal_delete)) }
            },
            dismissButton = {
                TextButton({
                    browser.downloads.remove(download, deletesFile = false)
                    removing = null
                }) { Text(stringResource(R.string.downloads_removal_keep)) }
            },
        )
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
            if (progress != null) LinearProgressIndicator({ progress }, barModifier) else LinearProgressIndicator(barModifier)
        }
    }
}

@Composable
private fun FinishedDownloadRow(browser: Browser, download: FinishedDownload, modifier: Modifier, onRemove: () -> Unit) {
    val context = LocalContext.current
    var cannotOpen by remember { mutableStateOf(false) }
    ListRow(
        headlineContent = { Text(download.fileName, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) },
        modifier = modifier.clickable { cannotOpen = !browser.openDownload(context, download) },
        supportingContent = {
            Text(
                if (cannotOpen) {
                    stringResource(R.string.download_cannot_open)
                } else {
                    Formatter.formatShortFileSize(context, download.size)
                },
            )
        },
        leadingContent = { BrowserIcon(R.drawable.ic_document, null) },
        trailingContent = {
            Row {
                IconButton({ shareDownload(context, download) }) { BrowserIcon(R.drawable.ic_share, stringResource(R.string.action_share)) }
                IconButton(onRemove) { BrowserIcon(R.drawable.ic_close, stringResource(R.string.downloads_remove)) }
            }
        },
    )
}

private fun shareDownload(context: Context, download: FinishedDownload) {
    val intent = Intent(Intent.ACTION_SEND).setType(download.mimeType)
        .putExtra(Intent.EXTRA_STREAM, download.contentUri.toUri())
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, null))
}
