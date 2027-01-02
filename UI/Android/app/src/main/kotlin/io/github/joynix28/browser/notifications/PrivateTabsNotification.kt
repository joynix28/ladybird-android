// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.notifications

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import io.github.joynix28.browser.BrowserApplication
import io.github.joynix28.browser.MainActivity
import io.github.joynix28.browser.R

/** Says that there are private tabs for as long as there are, and closes them all with one press. */
class PrivateTabsNotification(private val context: Context, private val notifier: Notifier) {
    /** NB: Pressing the notification closes the tabs, after which there is no window to open. */
    @SuppressLint("LaunchActivityFromNotification")
    fun update(count: Int) {
        if (count == 0) return notifier.cancel(TAG, ID)
        val close = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, CloseReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_SHOW_PAGE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // NB: It says how many tabs there are and nothing of what is in them, as anyone can see it on the lock screen.
        val notification = NotificationCompat.Builder(context, NotificationChannels.PRIVATE_TABS)
            .setSmallIcon(R.drawable.ic_private)
            .setColor(context.getColor(R.color.icon_deep_water))
            .setContentTitle(context.resources.getQuantityString(R.plurals.private_tabs_open, count, count))
            .setContentText(context.getString(R.string.private_tabs_close_text))
            .setContentIntent(close)
            .addAction(R.drawable.ic_close, context.getString(R.string.private_tabs_close), close)
            .addAction(R.drawable.ic_open_in_new, context.getString(R.string.private_tabs_show), open)
            .setOngoing(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        notifier.show(TAG, ID, notification)
    }

    class CloseReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) =
            (context.applicationContext as BrowserApplication).browser.closePrivateTabs()
    }

    private companion object {
        const val TAG = "private-tabs"
        const val ID = 1
    }
}
