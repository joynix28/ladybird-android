// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.downloads

import android.util.Log
import androidx.core.net.toUri
import io.github.joynix28.browser.data.DownloadDao
import io.github.joynix28.browser.data.FinishedDownload
import io.github.joynix28.browser.engine.DownloadState
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.Question
import io.github.joynix28.browser.settings.BrowserSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** What the user hears of a download while it runs, and once it is there. */
data class DownloadNotice(
    val id: Long,
    val fileName: String,
    val downloadedSize: Long = 0,
    val totalSize: Long? = null,
    val progress: Float? = null,
    val hasFailed: Boolean = false,
    val finished: FinishedDownload? = null,
    /** Whether the browser refused it, as a list warns of where it comes from. */
    val isBlocked: Boolean = false,
) {
    /** Whether opening the file can bring an application onto the device. */
    val mayInstall: Boolean get() = fileName.substringAfterLast('.').lowercase() in PACKAGES

    private companion object {
        val PACKAGES = setOf("apk", "apks", "apkm", "xapk")
    }
}

/** Follows the downloads of the engine, and hands each over to the system once all of it is there. */
class DownloadManager(
    private val commands: EngineCommands,
    private val store: DownloadStore,
    private val dao: DownloadDao,
    private val directory: File,
    private val notifications: DownloadNotifications,
    private val scope: CoroutineScope,
    private val settings: () -> BrowserSettings,
    /** Hears of each file that is there. */
    private val onFinished: (FinishedDownload) -> Unit,
    /** Whether a list warns of an address. */
    private val isDangerous: (url: String) -> Boolean,
    /** Hands an address to another application that downloads, and returns whether there is one. */
    private val downloadElsewhere: (url: String) -> Boolean,
) {
    private val _active = MutableStateFlow<List<DownloadState>>(emptyList())

    /** The downloads that go on, that wait, or that failed, the newest first. */
    val active: StateFlow<List<DownloadState>> = _active.asStateFlow()
    val finished: Flow<List<FinishedDownload>> = dao.all()

    private val stored = mutableSetOf<Long>()

    private val _notice = MutableStateFlow<DownloadNotice?>(null)

    /** The download that the user started last, until the user has seen that it is there. */
    val notice: StateFlow<DownloadNotice?> = _notice.asStateFlow()

    /** The downloads that the user heard of already. */
    private val announced = mutableSetOf<Long>()

    fun dismissNotice() {
        _notice.value = null
    }

    private fun announce(download: DownloadState) {
        val isNew = announced.add(download.id)
        if (!isNew && _notice.value?.id != download.id) return
        _notice.value = DownloadNotice(
            id = download.id,
            fileName = download.fileName,
            downloadedSize = download.downloadedSize,
            totalSize = download.totalSize,
            progress = download.progress,
            hasFailed = download.status == DownloadState.Status.Failed,
        )
    }

    fun handle(event: EngineEvent) {
        when (event) {
            is EngineEvent.DownloadChanged -> follow(event.download)
            is EngineEvent.DownloadRemoved -> forget(event.id)
            EngineEvent.Stopped -> {
                _active.value.forEach { notifications.cancel(it.id) }
                _active.value = emptyList()
            }
            else -> {}
        }
    }

    /** The engine asks where to put a file. It goes into the storage of the application until it is complete. */
    fun answer(question: Question.DownloadPath) {
        directory.mkdirs()
        val file = DownloadStore.unusedFile(directory, DownloadStore.safeFileName(question.fileName))
        commands.answer(question, file.path)
    }

    private fun follow(download: DownloadState) {
        val isNew = download.id !in announced && download.status == DownloadState.Status.InProgress
        if (isNew && isDangerous(download.url)) {
            announced += download.id
            _notice.value = DownloadNotice(download.id, download.fileName, isBlocked = true)
            commands.cancelDownload(download.id)
            return
        }
        if (isNew && settings().downloadsElsewhere && !download.isPrivate && downloadElsewhere(download.url)) {
            announced += download.id
            commands.cancelDownload(download.id)
            return
        }
        when (download.status) {
            DownloadState.Status.Completed -> {
                if (stored.add(download.id)) scope.launch { finish(download) }
                return
            }
            DownloadState.Status.Canceled -> {
                forget(download.id)
                commands.removeDownload(download.id)
                File(download.destination).takeIf(::isOurs)?.delete()
                return
            }
            else -> {}
        }
        _active.update { downloads ->
            if (downloads.any { it.id == download.id }) {
                downloads.map { if (it.id == download.id) download else it }
            } else {
                listOf(download) + downloads
            }
        }
        announce(download)
        notifications.show(download)
    }

    private suspend fun finish(download: DownloadState) {
        val file = File(download.destination)
        try {
            val size = file.length()
            val folder = settings().downloadFolder.ifEmpty { null }?.toUri()
            val storedFile = withContext(Dispatchers.IO) { store.store(file, folder) }
            val finished = FinishedDownload(
                fileName = file.name,
                url = if (download.isPrivate) "" else download.url,
                size = size,
                mimeType = storedFile.mimeType,
                contentUri = storedFile.uri.toString(),
                finishedAt = System.currentTimeMillis(),
            )
            val kept = finished.copy(id = dao.add(finished))
            // One that is there before the user heard of it is new to the user as well.
            if (announced.add(download.id) || _notice.value?.id == download.id) {
                _notice.value = DownloadNotice(download.id, kept.fileName, finished = kept)
            }
            forget(download.id)
            commands.removeDownload(download.id)
            notifications.showFinished(download.id, finished)
            onFinished(kept)
        } catch (error: IOException) {
            Log.w("DownloadManager", "A download could not be handed over to the system", error)
            val failed = download.copy(status = DownloadState.Status.Failed, canRetry = false, canResume = false)
            _active.update { downloads -> listOf(failed) + downloads.filterNot { it.id == failed.id } }
            notifications.show(failed)
        }
    }

    private fun isOurs(file: File) = file.canonicalFile.parentFile == directory.canonicalFile

    private fun forget(id: Long) {
        _active.update { downloads -> downloads.filterNot { it.id == id } }
        _notice.update { notice -> notice.takeUnless { it?.id == id && it.finished == null } }
        notifications.cancel(id)
    }

    fun pause(id: Long) = commands.pauseDownload(id)

    fun resume(id: Long) = commands.resumeDownload(id)

    fun retry(id: Long) = commands.retryDownload(id)

    fun cancel(id: Long) {
        val download = _active.value.find { it.id == id } ?: return
        if (download.status == DownloadState.Status.Failed) {
            commands.removeDownload(id)
            forget(id)
        } else {
            commands.cancelDownload(id)
        }
    }

    /** Takes a finished download off the list, and the file off the device as well if the user wants that. */
    fun remove(download: FinishedDownload, deletesFile: Boolean) {
        scope.launch {
            if (deletesFile) withContext(Dispatchers.IO) { store.delete(download.contentUri.toUri()) }
            dao.remove(download.id)
        }
    }

    fun clearList() {
        scope.launch { dao.removeAll() }
    }
}
