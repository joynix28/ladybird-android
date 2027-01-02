// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.updates

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageInstaller.SessionParams
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import java.io.File

/** Hands an APK over to Android, which checks its signature, asks the user if it has to, and starts the browser anew. */
class UpdateInstaller(private val context: Context) {
    /** @param onRefused called if the update is not installed, as when the user says no. */
    fun install(apk: File, onRefused: () -> Unit) {
        val installer = context.packageManager.packageInstaller
        val parameters = SessionParams(SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            // Android still asks the first time, and whenever the user did not let the browser install applications.
            setRequireUserAction(SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(parameters)
        installer.openSession(id).use { session ->
            session.openWrite(apk.name, 0, apk.length()).use { target ->
                apk.inputStream().use { it.copyTo(target) }
                session.fsync(target)
            }
            listen(onRefused)
            session.commit(resultReceiver(id).intentSender)
        }
    }

    /** NB: The system writes the result into the intent, so it has to be one that can change. It names this application alone. */
    private fun resultReceiver(id: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        id,
        Intent(ACTION_RESULT).setPackage(context.packageName),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )

    private fun listen(onRefused: () -> Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                        ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    return
                }
                context.unregisterReceiver(this)
                // After a success the system has already stopped this process.
                if (status != PackageInstaller.STATUS_SUCCESS) {
                    Log.w(TAG, "Not installed: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                    onRefused()
                }
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(ACTION_RESULT), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private companion object {
        const val TAG = "UpdateInstaller"
        const val ACTION_RESULT = "io.github.joynix28.browser.UPDATE_RESULT"
    }
}
