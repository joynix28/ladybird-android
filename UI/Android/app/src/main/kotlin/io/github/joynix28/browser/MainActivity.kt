// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser

import android.app.PictureInPictureParams
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.PageState
import io.github.joynix28.browser.pages.AddressInput
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.ui.BrowserWindow
import io.github.joynix28.browser.ui.Screen
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** The window of the browser. */
class MainActivity : ComponentActivity() {
    private val browser: Browser
        get() = (application as BrowserApplication).browser

    private val requestedScreens = Channel<Screen>(Channel.UNLIMITED)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        browser.start()
        splashScreen.setKeepOnScreenCondition { browser.settings.value == null }

        setContent {
            val settings by browser.settings.collectAsStateWithLifecycle()
            val tabs by browser.tabs.state.collectAsStateWithLifecycle()
            val currentSettings = settings ?: return@setContent
            val tab = tabs.selected

            LaunchedEffect(tab?.isFullscreen) { setFullscreen(tab?.isFullscreen == true) }
            LaunchedEffect(tab?.isFullscreen, tab?.page?.indicators) {
                // A video that fills the screen goes on in a small window once the user leaves.
                val isPlaying = tab?.isFullscreen == true && PageState.Indicator.PlayingAudio in tab.page.indicators
                setPictureInPictureParams(
                    PictureInPictureParams.Builder()
                        .setAutoEnterEnabled(isPlaying)
                        .setAspectRatio(SHAPE_OF_VIDEOS)
                        .setSourceRectHint(whereFullscreenVideoIs())
                        .build(),
                )
            }
            LaunchedEffect(tab?.isPrivate, currentSettings.hidesPrivateTabsInRecents) {
                setSecure(tab?.isPrivate == true && currentSettings.hidesPrivateTabsInRecents)
            }
            BrowserWindow(browser, currentSettings, requestedScreens = screens)
        }

        lifecycleScope.launch {
            browser.engine.events.collect { event ->
                if (event is EngineEvent.WakeLockChanged) keepScreenOn(event.isHeld)
            }
        }
        // The system hands over the same intent again when it makes the activity anew.
        if (savedInstanceState == null) handleIntent(intent)
    }

    private val screens = requestedScreens.receiveAsFlow()

    override fun onStart() {
        super.onStart()
        browser.privateLock.comeBack()
        browser.tabs.setInForeground(true)
        browser.passwordGate.handleForeground()
    }

    override fun onStop() {
        browser.tabs.takeSnapshotOfSelectedTab()
        browser.tabs.setInForeground(false)
        browser.passwordGate.handleBackground()
        browser.privateLock.leave()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /**
     * Does what another application, a widget or a notification asks for.
     *
     * NB: Any application can send these, so an address from one only ever opens in a tab of its own, and only if it is
     *     one of the web.
     */
    private fun handleIntent(intent: Intent) {
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.let { data ->
                val tab = browser.tabs.state.value.find(intent.getLongExtra(EXTRA_TAB, 0))
                when {
                    data.scheme == ContentResolver.SCHEME_CONTENT -> openDocument(data)
                    data.scheme == "widget" -> requestedScreens.trySend(Screen.Downloads)
                    tab != null && !tab.isPrivate && tab.url == data.toString() -> {
                        browser.tabs.select(tab.id)
                        requestedScreens.trySend(Screen.Page)
                    }
                    else -> openFromElsewhere(data.toString())
                }
            }
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let(::openOrSearch)
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.let { openOrSearch(it.toString()) }
            Intent.ACTION_WEB_SEARCH -> intent.getStringExtra(SearchManager.QUERY)?.let(::openOrSearch)
            ACTION_NEW_TAB -> {
                browser.openNewTab()
                requestedScreens.trySend(Screen.Page)
            }
            ACTION_NEW_PRIVATE_TAB -> {
                browser.tabs.open(url = null, isPrivate = true)
                requestedScreens.trySend(Screen.Page)
            }
            ACTION_SEARCH -> {
                browser.tabs.open(url = null, isPrivate = intent.getBooleanExtra(EXTRA_IS_PRIVATE, false))
                requestedScreens.trySend(Screen.Address(""))
            }
            ACTION_SHOW_BOOKMARKS -> requestedScreens.trySend(Screen.Bookmarks)
            ACTION_SHOW_DOWNLOADS -> requestedScreens.trySend(Screen.Downloads)
            ACTION_SHOW_HISTORY -> requestedScreens.trySend(Screen.History)
            ACTION_SHOW_PASSWORDS -> requestedScreens.trySend(Screen.Passwords)
            ACTION_SHOW_PROTECTION -> requestedScreens.trySend(Screen.Protection)
            ACTION_SHOW_EXTENSIONS -> requestedScreens.trySend(Screen.Extensions)
            ACTION_SHOW_TABS -> requestedScreens.trySend(Screen.Tabs)
            ACTION_SHOW_PAGE -> requestedScreens.trySend(Screen.Page)
            ACTION_SPEAK -> speak()
            // NB: The system only lets an application read what was copied once its window has the focus.
            ACTION_OPEN_COPIED -> window.decorView.postDelayed({ browser.clipboard.text()?.let(::openOrSearch) }, FOCUS_DELAY_IN_MILLISECONDS)
            ACTION_OPEN_NOTIFICATION ->
                browser.engine.commands.notificationClicked(intent.getLongExtra(EXTRA_NOTIFICATION_ID, 0))
        }
    }

    /** Opens what the user chose to open with the browser, which the system lets it read for that. */
    private fun openDocument(document: Uri) {
        browser.openDocument(document)
        requestedScreens.trySend(Screen.Page)
    }

    private val speech = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(::openOrSearch)
    }

    /** Has the device write down what the user says, and finds that on the web. */
    private fun speak() {
        try {
            speech.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH),
            )
        } catch (_: ActivityNotFoundException) {
            requestedScreens.trySend(Screen.Address(""))
        }
    }

    private fun openFromElsewhere(url: String) {
        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) return
        browser.tabs.open(url)
        requestedScreens.trySend(Screen.Page)
    }

    private fun openOrSearch(text: String) {
        // Other applications share an address along with the title of the page, or with a few words.
        val address = text.split(Regex("""\s+""")).firstOrNull { it.startsWith("https://") || it.startsWith("http://") }
        if (address != null) return openFromElsewhere(address)
        val settings = browser.settings.value ?: BrowserSettings()
        when (val input = AddressInput.parse(text)) {
            is AddressInput.Address -> openFromElsewhere(input.url)
            is AddressInput.Search -> openFromElsewhere(settings.searchUrl(input.query))
            AddressInput.Nothing -> {}
        }
    }

    /** Most videos have this shape, and are in the middle of the screen. The window shrinks from there. */
    private fun whereFullscreenVideoIs(): Rect {
        val window = windowManager.currentWindowMetrics.bounds
        val width = minOf(window.width(), window.height() * SHAPE_OF_VIDEOS.numerator / SHAPE_OF_VIDEOS.denominator)
        val height = width * SHAPE_OF_VIDEOS.denominator / SHAPE_OF_VIDEOS.numerator
        val left = (window.width() - width) / 2
        val top = (window.height() - height) / 2
        return Rect(left, top, left + width, top + height)
    }

    private fun setFullscreen(isFullscreen: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (isFullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    /** Keeps the window out of screenshots, and out of the list of recent applications. */
    private fun setSecure(isSecure: Boolean) = setWindowFlag(WindowManager.LayoutParams.FLAG_SECURE, isSecure)

    private fun keepScreenOn(isOn: Boolean) = setWindowFlag(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON, isOn)

    private fun setWindowFlag(flag: Int, isSet: Boolean) = if (isSet) window.addFlags(flag) else window.clearFlags(flag)

    companion object {
        private const val PREFIX = "io.github.joynix28.browser"
        private val SHAPE_OF_VIDEOS = Rational(16, 9)
        const val ACTION_NEW_TAB = "$PREFIX.NEW_TAB"
        const val ACTION_NEW_PRIVATE_TAB = "$PREFIX.NEW_PRIVATE_TAB"
        const val ACTION_SEARCH = "$PREFIX.SEARCH"
        const val ACTION_SHOW_BOOKMARKS = "$PREFIX.SHOW_BOOKMARKS"
        const val ACTION_SHOW_DOWNLOADS = "$PREFIX.SHOW_DOWNLOADS"
        const val ACTION_SHOW_HISTORY = "$PREFIX.SHOW_HISTORY"
        const val ACTION_SHOW_PASSWORDS = "$PREFIX.SHOW_PASSWORDS"
        const val ACTION_SHOW_PROTECTION = "$PREFIX.SHOW_PROTECTION"
        const val ACTION_SHOW_EXTENSIONS = "$PREFIX.SHOW_EXTENSIONS"
        const val ACTION_SHOW_TABS = "$PREFIX.SHOW_TABS"
        const val ACTION_SHOW_PAGE = "$PREFIX.SHOW_PAGE"
        const val ACTION_SPEAK = "$PREFIX.SPEAK"
        const val ACTION_OPEN_COPIED = "$PREFIX.OPEN_COPIED"
        const val ACTION_OPEN_NOTIFICATION = "$PREFIX.OPEN_NOTIFICATION"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val EXTRA_IS_PRIVATE = "is_private"
        const val EXTRA_TAB = "tab"
        private const val FOCUS_DELAY_IN_MILLISECONDS = 400L
    }
}
