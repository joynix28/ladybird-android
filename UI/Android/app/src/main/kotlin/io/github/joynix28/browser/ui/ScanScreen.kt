// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.Manifest
import android.content.pm.PackageManager
import android.view.Surface as CameraSurface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.joynix28.browser.R
import io.github.joynix28.browser.pages.AddressInput
import io.github.joynix28.browser.pages.CodeScanner
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.pages.ScannedCode
import kotlinx.coroutines.launch

/** Reads a code with the camera, and shows what is in it before anything opens. */
@Composable
fun ScanScreen(onOpen: (String) -> Unit, onCopy: (String) -> Unit, onSearch: (String) -> Unit, onBack: () -> Unit) {
    var found by rememberSaveable { mutableStateOf<String?>(null) }
    CodeReader(isLooking = found == null, onFound = { found = it.text }, onBack) {
        found?.let { text ->
            CodeCard(text, Modifier.align(Alignment.BottomCenter), onOpen, onCopy, onSearch, onAgain = { found = null })
        }
    }
}

/** Looks for a code with the camera, once the browser may use it. */
@Composable
fun CodeReader(isLooking: Boolean, onFound: (ScannedCode) -> Unit, onBack: () -> Unit, content: @Composable BoxScope.() -> Unit = {}) {
    val context = LocalContext.current
    var isAllowed by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isAllowed = it }
    LaunchedEffect(Unit) { if (!isAllowed) ask.launch(Manifest.permission.CAMERA) }
    Box(Modifier.fillMaxSize().background(Color.Black).testTag("scan")) {
        if (isAllowed) {
            Camera(isLooking, onFound)
        } else {
            Column(Modifier.align(Alignment.Center).padding(32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.scan_needs_camera), color = Color.White, style = MaterialTheme.typography.titleLarge)
                OtherButton({ ask.launch(Manifest.permission.CAMERA) }) { Text(stringResource(R.string.scan_allow), color = Color.White) }
            }
        }
        IconButton(onBack, Modifier.statusBarsPadding().padding(8.dp).testTag("back")) {
            BrowserIcon(R.drawable.ic_arrow_left, stringResource(R.string.action_back), tint = Color.White)
        }
        content()
    }
}

/** What the camera sees, with the part in the middle where a code is read best. */
@Composable
private fun BoxScope.Camera(isLooking: Boolean, onFound: (ScannedCode) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(onFound)
    val looks by rememberUpdatedState(isLooking)
    var hasFailed by remember { mutableStateOf(false) }
    var isLit by rememberSaveable { mutableStateOf(false) }
    val scanner = remember { CodeScanner(context) { code -> scope.launch { if (looks) current(code) } } }
    var surface by remember { mutableStateOf<CameraSurface?>(null) }
    DisposableEffect(scanner) { onDispose(scanner::close) }
    Box(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
        // The camera is on its side in the device, so what it sees is as high here as it is wide there.
        AndroidView(
            factory = {
                SurfaceView(it).apply {
                    holder.setFixedSize(CodeScanner.SIZE.width, CodeScanner.SIZE.height)
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) = Unit

                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                            if (surface != null) return
                            surface = holder.surface
                            scanner.open(holder.surface) { scope.launch { hasFailed = true } }
                        }

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            surface = null
                        }
                    })
                }
            },
            modifier = Modifier.fillMaxWidth().aspectRatio(CodeScanner.SIZE.height / CodeScanner.SIZE.width.toFloat()),
        )
    }
    if (hasFailed) return Text(stringResource(R.string.scan_failed), Modifier.align(Alignment.Center), color = Color.White)
    Box(Modifier.align(Alignment.Center).size(248.dp).border(2.dp, Color.White, MaterialTheme.shapes.large))
    if (scanner.canLight) {
        IconButton(
            {
                isLit = !isLit
                surface?.let { scanner.show(it, isLit) }
            },
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp),
        ) { BrowserIcon(if (isLit) R.drawable.ic_light_on else R.drawable.ic_light_off, stringResource(R.string.scan_light), tint = Color.White) }
    }
}

/** NB: A code can lead anywhere, and nobody can read it. So the address is there to see before the page opens. */
@Composable
fun CodeCard(
    text: String,
    modifier: Modifier,
    onOpen: (String) -> Unit,
    onCopy: (String) -> Unit,
    onSearch: (String) -> Unit,
    onAgain: () -> Unit,
) = Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp))) {
    val address = (AddressInput.parse(text) as? AddressInput.Address)?.url?.let(::PageAddress)
    Column(Modifier.padding(20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState())) {
            if (address != null) Text(address.site, style = MaterialTheme.typography.headlineSmall)
            Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MainButton({ if (address != null) onOpen(address.url) else onSearch(text) }, Modifier.fillMaxWidth().testTag("scan_open")) {
            Text(stringResource(if (address != null) R.string.action_open else R.string.action_search))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OtherButton({ onCopy(text) }, Modifier.weight(1f)) { Text(stringResource(R.string.action_copy)) }
            OtherButton(onAgain, Modifier.weight(1f)) { Text(stringResource(R.string.scan_again)) }
        }
    }
}
