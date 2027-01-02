// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri

/** The applications that have pages of the web for theirs, such as that of a video site. */
class AppLinks(private val context: Context) {
    data class Application(val name: String, val packageName: String)

    /** The application for an address, or null if only browsers open it. */
    fun find(url: String): Application? {
        if (PageAddress(url).scheme != "https") return null
        val manager = context.packageManager
        val browsers = manager.queryIntentActivities(viewIntent(ANY_SITE), PackageManager.MATCH_ALL).map { it.activityInfo.packageName }.toSet()
        val found = manager.queryIntentActivities(viewIntent(url), PackageManager.MATCH_DEFAULT_ONLY)
            .firstOrNull { it.activityInfo.packageName !in browsers && it.activityInfo.packageName != context.packageName } ?: return null
        return Application(found.loadLabel(manager).toString(), found.activityInfo.packageName)
    }

    /** Returns whether the application took the address. */
    fun open(url: String, application: Application): Boolean = try {
        context.startActivity(viewIntent(url).setPackage(application.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    companion object {
        private const val ANY_SITE = "https://example.org/"

        private fun viewIntent(url: String) = Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)

        /** Has the user choose the application that downloads a file. Returns whether the system could ask. */
        fun download(context: Context, url: String): Boolean = try {
            val chooser = Intent.createChooser(viewIntent(url), null)
                .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, ownComponents(context, url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }

        private fun ownComponents(context: Context, url: String) =
            context.packageManager.queryIntentActivities(viewIntent(url), PackageManager.MATCH_DEFAULT_ONLY)
                .filter { it.activityInfo.packageName == context.packageName }
                .map { android.content.ComponentName(it.activityInfo.packageName, it.activityInfo.name) }.toTypedArray()
    }
}
