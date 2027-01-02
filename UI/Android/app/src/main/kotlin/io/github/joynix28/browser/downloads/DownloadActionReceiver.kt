// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.downloads

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.joynix28.browser.BrowserApplication

/** The buttons in the notification of a download. */
class DownloadActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, 0)
        val downloads = (context.applicationContext as BrowserApplication).browser.downloads
        when (intent.action) {
            PAUSE -> downloads.pause(id)
            RESUME -> downloads.resume(id)
            CANCEL -> downloads.cancel(id)
            RETRY -> downloads.retry(id)
        }
    }

    companion object {
        const val EXTRA_ID = "id"
        const val PAUSE = "pause"
        const val RESUME = "resume"
        const val CANCEL = "cancel"
        const val RETRY = "retry"
    }
}
