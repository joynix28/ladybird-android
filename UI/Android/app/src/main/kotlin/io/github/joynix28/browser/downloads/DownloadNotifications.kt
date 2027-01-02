// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.downloads

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import io.github.joynix28.browser.MainActivity
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.FinishedDownload
import io.github.joynix28.browser.engine.DownloadState
import io.github.joynix28.browser.notifications.NotificationChannels
import io.github.joynix28.browser.notifications.Notifier

/** Shows how far downloads are, with what the user can do about them. */
class DownloadNotifications(private val context: Context, private val notifier: Notifier) {
    private val lastShown = mutableMapOf<Long, Pair<DownloadState.Status, Int>>()

    fun show(download: DownloadState) {
        // The system drops notifications that change many times a second.
        val step = download.progress?.let { (it * 100).toInt() } ?: (download.downloadedSize / STEP_IN_BYTES).toInt()
        if (lastShown.put(download.id, download.status to step) == (download.status to step)) return

        val isActive = download.status == DownloadState.Status.InProgress
        val builder = NotificationCompat.Builder(context, NotificationChannels.DOWNLOADS)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(if (download.isPrivate) context.getString(R.string.download_private) else download.fileName)
            .setContentText(statusText(download))
            .setContentIntent(openDownloads())
            .setOngoing(isActive)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        when (download.status) {
            DownloadState.Status.InProgress -> {
                builder.setProgress(100, step, download.progress == null)
                builder.addAction(action(R.string.action_pause, DownloadActionReceiver.PAUSE, download.id))
                builder.addAction(action(R.string.action_cancel, DownloadActionReceiver.CANCEL, download.id))
            }
            DownloadState.Status.Paused -> {
                builder.addAction(action(R.string.action_resume, DownloadActionReceiver.RESUME, download.id))
                builder.addAction(action(R.string.action_cancel, DownloadActionReceiver.CANCEL, download.id))
            }
            DownloadState.Status.Failed ->
                if (download.canRetry) {
                    builder.addAction(action(R.string.action_retry, DownloadActionReceiver.RETRY, download.id))
                }
            else -> {}
        }
        notifier.show(TAG, download.id.toInt(), builder.build())
    }

    private fun statusText(download: DownloadState): String = when (download.status) {
        DownloadState.Status.Paused -> context.getString(R.string.download_paused)
        DownloadState.Status.Failed -> context.getString(R.string.download_failed)
        else -> {
            val downloaded = Formatter.formatShortFileSize(context, download.downloadedSize)
            download.totalSize?.let {
                context.getString(R.string.download_progress, downloaded, Formatter.formatShortFileSize(context, it))
            } ?: downloaded
        }
    }

    fun showFinished(id: Long, download: FinishedDownload) {
        cancel(id)
        val notification = NotificationCompat.Builder(context, NotificationChannels.FINISHED_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_download_done)
            .setContentTitle(download.fileName)
            .setContentText(
                context.getString(R.string.download_finished, Formatter.formatShortFileSize(context, download.size)),
            )
            .setContentIntent(openFile(download) ?: openDownloads())
            .setAutoCancel(true)
            .build()
        notifier.show(FINISHED_TAG, id.toInt(), notification)
    }

    fun cancel(id: Long) {
        lastShown.remove(id)
        notifier.cancel(TAG, id.toInt())
    }

    private fun openDownloads(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_SHOW_DOWNLOADS),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openFile(download: FinishedDownload): PendingIntent? {
        val intent = viewIntent(download.contentUri.toUri(), download.mimeType)
        if (intent.resolveActivity(context.packageManager) == null) return null
        return PendingIntent.getActivity(
            context,
            download.contentUri.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun action(title: Int, name: String, id: Long): NotificationCompat.Action {
        val intent = Intent(context, DownloadActionReceiver::class.java)
            .setAction(name)
            .putExtra(DownloadActionReceiver.EXTRA_ID, id)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            id.toInt(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Action.Builder(0, context.getString(title), pendingIntent).build()
    }

    companion object {
        private const val TAG = "download"
        private const val FINISHED_TAG = "finished_download"
        private const val STEP_IN_BYTES = 1024 * 1024

        fun viewIntent(uri: Uri, mimeType: String): Intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
