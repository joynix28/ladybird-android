// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.notifications

import android.Manifest
import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Shows notifications, for as long as the user lets the browser do so. */
class Notifier(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    val isAllowed: Boolean
        get() = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
            manager.areNotificationsEnabled()

    /** Returns whether the notification is shown. */
    fun show(tag: String, id: Int, notification: Notification): Boolean {
        if (!isAllowed) return false
        return try {
            manager.notify(tag, id, notification)
            true
        } catch (_: SecurityException) {
            // The user can take the permission back at any time, as between the check and this.
            false
        }
    }

    fun cancel(tag: String, id: Int) = manager.cancel(tag, id)
}
