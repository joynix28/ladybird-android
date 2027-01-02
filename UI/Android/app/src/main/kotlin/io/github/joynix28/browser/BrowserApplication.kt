// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser

import android.app.Application
import android.content.res.Configuration
import android.os.Process
import io.github.joynix28.browser.notifications.NotificationChannels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class BrowserApplication : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val browser: Browser by lazy { Browser(this, scope) }

    // NB: The process that draws a PDF has this class as well, and may not reach any of the browser.
    private val isBrowser = !Process.isIsolated()

    override fun onCreate() {
        super.onCreate()
        if (isBrowser) NotificationChannels.create(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (isBrowser) browser.updateEnvironment()
    }
}
