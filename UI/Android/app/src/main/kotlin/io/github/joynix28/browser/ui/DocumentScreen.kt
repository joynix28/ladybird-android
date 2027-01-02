// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.documents.PdfDocumentReader
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A PDF, which the browser shows without any part of another browser: the system draws it, in a process without rights. */
@Composable
fun DocumentScreen(file: Uri, name: String, onCopy: (String) -> Unit, onPrint: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by rememberSaveable { mutableStateOf<String?>(null) }
    val result by produceState<PdfDocumentReader.Result?>(null, file, password) {
        value = null
        val opened = PdfDocumentReader.open(context.applicationContext, file, password)
        value = opened
        awaitDispose { (opened as? PdfDocumentReader.Result.Open)?.document?.close() }
    }
    val list = rememberLazyListState()
    val page by remember { derivedStateOf { list.firstVisibleItemIndex } }
    val document = (result as? PdfDocumentReader.Result.Open)?.document

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh).testTag("document")) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).statusBarsPadding().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onBack, Modifier.testTag("back")) { BrowserIcon(R.drawable.ic_arrow_left, stringResource(R.string.action_back)) }
            Column(Modifier.weight(1f)) {
                Text(name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis, style = MaterialTheme.typography.titleMedium)
                if (document != null) {
                    Text(
                        stringResource(R.string.document_page, page + 1, document.shapes.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (document != null && PdfDocumentReader.takesPasswords) {
                IconButton({ scope.launch { document.read(page)?.let(onCopy) } }) {
                    BrowserIcon(R.drawable.ic_copy_all, stringResource(R.string.document_copy))
                }
            }
            IconButton(onPrint) { BrowserIcon(R.drawable.ic_print, stringResource(R.string.action_print)) }
            IconButton({ shareDocument(context, file) }) { BrowserIcon(R.drawable.ic_share, stringResource(R.string.action_share)) }
        }
        when (val current = result) {
            null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is PdfDocumentReader.Result.Open -> Pages(current.document, list)
            PdfDocumentReader.Result.Locked -> LockedDocument(wasWrong = password != null) { password = it }
            PdfDocumentReader.Result.Failed -> MessagePage(stringResource(R.string.document_failed), stringResource(R.string.document_failed_text))
        }
    }
}

@Composable
private fun Pages(document: PdfDocumentReader, list: LazyListState) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    val sideways = rememberScrollState()

    fun zoomBy(factor: Float, center: Offset) {
        val before = zoom
        zoom = (zoom * factor).coerceIn(1f, MAXIMUM_ZOOM)
        val change = zoom / before - 1
        // What is below the fingers stays there.
        sideways.dispatchRawDelta((sideways.value + center.x) * change)
        list.dispatchRawDelta((list.firstVisibleItemScrollOffset + center.y) * change)
    }
    LazyColumn(
        Modifier.fillMaxSize().onPinch(::zoomBy)
            .onDoubleTap { center -> scope.launch { zoomBy(if (zoom > 1.1f) 1 / zoom else DOUBLE_TAP_ZOOM, center) } }
            .horizontalScroll(sideways, enabled = zoom > 1f).width(maxWidth * zoom),
        list,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = WindowInsets.navigationBars.asPaddingValues(),
    ) {
        itemsIndexed(document.shapes, key = { index, _ -> index }) { index, shape ->
            val width = with(density) { (maxWidth * zoom).roundToPx() }.coerceAtMost(MAXIMUM_WIDTH)
            DocumentPage(document, index, shape, width)
        }
    }
}

@Composable
private fun DocumentPage(document: PdfDocumentReader, index: Int, shape: Float, width: Int) {
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    var text by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(width) {
        // While the fingers move, the picture that is there only gets larger.
        if (picture != null) delay(TIME_TO_SETTLE)
        document.draw(index, width)?.let { picture = it }
        if (text == null) text = document.read(index)
    }
    val number = stringResource(R.string.document_page, index + 1, document.shapes.size)
    Box(
        Modifier.fillMaxWidth().aspectRatio(1 / shape).background(Color.White).semantics { contentDescription = text ?: number },
        contentAlignment = Alignment.Center,
    ) {
        picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
    }
}

@Composable
private fun LockedDocument(wasWrong: Boolean, onOpen: (String) -> Unit) = Column(
    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
) {
    val password = rememberTextFieldState()
    Text(stringResource(R.string.document_locked), style = MaterialTheme.typography.titleLarge)
    if (!PdfDocumentReader.takesPasswords) return@Column Text(stringResource(R.string.document_locked_old), style = MaterialTheme.typography.bodyLarge)
    OutlinedSecureTextField(
        password,
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.passwords_password)) },
        supportingText = if (wasWrong) {
            { Text(stringResource(R.string.document_locked_wrong)) }
        } else {
            null
        },
        isError = wasWrong,
        shape = MaterialTheme.shapes.medium,
    )
    MainButton({ onOpen(password.text.toString()) }, Modifier.fillMaxWidth(), isEnabled = password.text.isNotEmpty()) { Text(stringResource(R.string.action_open)) }
}

/** NB: The gesture is taken before the list sees it, which would scroll with it. */
private fun Modifier.onPinch(onZoom: (factor: Float, center: Offset) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.count { it.pressed } > 1) {
                onZoom(event.calculateZoom(), event.calculateCentroid())
                event.changes.forEach { it.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
}

private fun Modifier.onDoubleTap(action: (Offset) -> Unit) = pointerInput(Unit) { detectTapGestures(onDoubleTap = action) }

private fun shareDocument(context: Context, file: Uri) {
    val intent = Intent(Intent.ACTION_SEND).setType(PDF_TYPE).putExtra(Intent.EXTRA_STREAM, file).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, null))
}

const val PDF_TYPE = "application/pdf"
private const val MAXIMUM_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.2f
private const val TIME_TO_SETTLE = 250L

/** NB: Larger pictures take too much memory, and only the finest print needs them. */
private const val MAXIMUM_WIDTH = 3_200
