// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.notifications

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.core.app.NotificationCompat
import io.github.joynix28.browser.BrowserApplication
import io.github.joynix28.browser.MainActivity
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.WebNotification

/** Shows the notifications of sites that the user allowed to send some. */
class WebNotifications(
    private val context: Context,
    private val notifier: Notifier,
    private val commands: EngineCommands,
) {
    fun handle(event: EngineEvent) {
        when (event) {
            is EngineEvent.NotificationShown -> show(event.notification)
            is EngineEvent.NotificationClosed -> notifier.cancel(TAG, event.id.toInt())
            else -> {}
        }
    }

    private fun show(notification: WebNotification) {
        notification.replaces?.let { notifier.cancel(TAG, it.toInt()) }
        // NB: The site is the one that the engine knows the page by, never one that the page names.
        val builder = NotificationCompat.Builder(context, NotificationChannels.SITES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(notification.title)
            .setContentText(notification.body)
            .setSubText(notification.site)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notification.body))
            .setSilent(notification.isSilent)
            .setAutoCancel(true)
            .setContentIntent(openTab(notification.id))
            .setDeleteIntent(dismiss(notification.id))
        notification.icon?.let { icon ->
            val png = Base64.decode(icon, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(png, 0, png.size)?.let(builder::setLargeIcon)
        }
        if (notifier.show(TAG, notification.id.toInt(), builder.build())) {
            commands.notificationShown(notification.id)
        } else {
            commands.notificationFailed(notification.id)
        }
    }

    private fun openTab(id: Long) = PendingIntent.getActivity(
        context,
        id.toInt(),
        Intent(context, MainActivity::class.java)
            .setAction(MainActivity.ACTION_OPEN_NOTIFICATION)
            .putExtra(MainActivity.EXTRA_NOTIFICATION_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun dismiss(id: Long) = PendingIntent.getBroadcast(
        context,
        id.toInt(),
        Intent(context, DismissReceiver::class.java).putExtra(MainActivity.EXTRA_NOTIFICATION_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** The user swiped a notification away. */
    class DismissReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val id = intent.getLongExtra(MainActivity.EXTRA_NOTIFICATION_ID, 0)
            (context.applicationContext as BrowserApplication).browser.engine.commands
                .notificationClosed(id, byUser = true)
        }
    }

    private companion object {
        const val TAG = "site"
    }
}
