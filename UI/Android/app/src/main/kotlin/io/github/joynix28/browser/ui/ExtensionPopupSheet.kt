package io.github.joynix28.browser.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.engine.EXTENSION_WINDOW
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.extensions.ExtensionPopup
import io.github.joynix28.browser.ui.page.PageView

/** The page that the button of an extension opens, on top of the page that it is about. */
@Composable
fun ExtensionPopupSheet(browser: Browser, popup: ExtensionPopup) {
    var view by remember { mutableStateOf<PageView?>(null) }

    LaunchedEffect(view, popup.viewId) {
        val pageView = view ?: return@LaunchedEffect
        browser.engine.events.collect { event ->
            if (event is EngineEvent.InputMethodChanged && event.viewId == popup.viewId) pageView.onInputMethodChanged(event.state)
        }
    }
    BrowserSheet(browser.extensions::closePopup) {
        BoxWithConstraints(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            // NB: Extensions measure their pages for a window next to their button, which a phone has no room for. The page gets
            //     all of the width, and as much of the height as it asks for.
            val tallest = LocalWindowInfo.current.containerDpSize.height * LARGEST_PART_OF_SCREEN
            Box(
                Modifier.fillMaxWidth().height(popup.height.dp.coerceIn(SMALLEST_HEIGHT, tallest)).testTag("extension_popup"),
                contentAlignment = Alignment.Center,
            ) {
                AndroidView(
                    factory = { context ->
                        PageView(context, browser.engine, EXTENSION_WINDOW) { size -> browser.engine.commands.setViewport(popup.viewId, size) }
                            .also { made ->
                                made.keepsTouches = true
                                view = made
                            }
                    },
                    modifier = Modifier.fillMaxSize(),
                    update = { pageView ->
                        pageView.viewId = popup.viewId
                        pageView.pixelRatio = pageView.resources.displayMetrics.density
                    },
                )
                if (!popup.isReady) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                        Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    }
                }
            }
        }
    }
}

private val SMALLEST_HEIGHT = 160.dp
private const val LARGEST_PART_OF_SCREEN = 0.8f
