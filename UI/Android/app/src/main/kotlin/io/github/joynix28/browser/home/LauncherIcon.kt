// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.home

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import io.github.joynix28.browser.settings.AppIcon

/** The icon among the other applications, each of which is a name of its own for the browser in the manifest. */
object LauncherIcon {
    fun use(context: Context, icon: AppIcon) {
        // NB: The new one comes first, as the launcher forgets an application that has none for a moment.
        AppIcon.entries.sortedByDescending { it == icon }.forEach { entry ->
            context.packageManager.setComponentEnabledSetting(
                ComponentName(context, "io.github.joynix28.browser.${entry.alias}"),
                if (entry == icon) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                },
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
