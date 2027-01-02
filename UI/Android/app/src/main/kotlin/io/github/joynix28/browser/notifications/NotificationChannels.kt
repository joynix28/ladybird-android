// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import io.github.joynix28.browser.R

/** The kinds of notifications, each of which the user can turn off in the settings of the system. */
object NotificationChannels {
    const val DOWNLOADS = "downloads"
    const val FINISHED_DOWNLOADS = "finished_downloads"
    const val SITES = "sites"
    const val MEDIA = "media"
    const val PRIVATE_TABS = "private_tabs"

    fun create(context: Context) {
        fun channel(id: String, name: Int, description: Int, importance: Int) =
            NotificationChannel(id, context.getString(name), importance).apply {
                this.description = context.getString(description)
                setShowBadge(id == SITES || id == FINISHED_DOWNLOADS)
            }

        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                channel(
                    DOWNLOADS,
                    R.string.channel_downloads,
                    R.string.channel_downloads_description,
                    NotificationManager.IMPORTANCE_LOW,
                ),
                channel(
                    FINISHED_DOWNLOADS,
                    R.string.channel_finished_downloads,
                    R.string.channel_finished_downloads_description,
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
                channel(
                    SITES,
                    R.string.channel_sites,
                    R.string.channel_sites_description,
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
                channel(
                    MEDIA,
                    R.string.channel_media,
                    R.string.channel_media_description,
                    NotificationManager.IMPORTANCE_LOW,
                ),
                channel(
                    PRIVATE_TABS,
                    R.string.channel_private_tabs,
                    R.string.channel_private_tabs_description,
                    NotificationManager.IMPORTANCE_LOW,
                ),
            ),
        )
    }
}
