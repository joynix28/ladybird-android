package io.github.joynix28.browser

import android.app.Application
import android.content.res.Configuration
import io.github.joynix28.browser.notifications.NotificationChannels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class BrowserApplication : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val browser: Browser by lazy { Browser(this, scope) }

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.create(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        browser.updateEnvironment()
    }
}
