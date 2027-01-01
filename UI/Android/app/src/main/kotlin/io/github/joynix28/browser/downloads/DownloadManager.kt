package io.github.joynix28.browser.downloads

import android.util.Log
import io.github.joynix28.browser.data.DownloadDao
import io.github.joynix28.browser.data.FinishedDownload
import io.github.joynix28.browser.engine.DownloadState
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.Question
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

/** Follows the downloads of the engine, and hands each over to the system once all of it is there. */
class DownloadManager(
    private val commands: EngineCommands,
    private val store: DownloadStore,
    private val dao: DownloadDao,
    private val directory: File,
    private val notifications: DownloadNotifications,
    private val scope: CoroutineScope,
) {
    private val _active = MutableStateFlow<List<DownloadState>>(emptyList())

    /** The downloads that go on, that wait, or that failed, the newest first. */
    val active: StateFlow<List<DownloadState>> = _active.asStateFlow()
    val finished: Flow<List<FinishedDownload>> = dao.all()

    private val stored = mutableSetOf<Long>()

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
        notifications.show(download)
    }

    private suspend fun finish(download: DownloadState) {
        val file = File(download.destination)
        try {
            val size = file.length()
            val storedFile = withContext(Dispatchers.IO) { store.store(file) }
            val finished = FinishedDownload(
                fileName = file.name,
                url = if (download.isPrivate) "" else download.url,
                size = size,
                mimeType = storedFile.mimeType,
                contentUri = storedFile.uri.toString(),
                finishedAt = System.currentTimeMillis(),
            )
            dao.add(finished)
            forget(download.id)
            commands.removeDownload(download.id)
            notifications.showFinished(download.id, finished)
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

    /** Takes a finished download off the list. The file stays where it is. */
    fun removeFromList(id: Long) {
        scope.launch { dao.remove(id) }
    }

    fun clearList() {
        scope.launch { dao.removeAll() }
    }
}
