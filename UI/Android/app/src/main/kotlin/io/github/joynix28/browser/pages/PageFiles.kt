// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.util.Log
import androidx.core.content.FileProvider
import io.github.joynix28.browser.downloads.DownloadStore
import io.github.joynix28.browser.engine.Engine
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.tabs.Tab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import kotlin.math.roundToInt

/** Turns pages into files, which stay the way that the page is now. */
class PageFiles(private val context: Context, private val engine: Engine, private val store: DownloadStore) {
    enum class Kind(val extension: String) { Picture("png"), Pdf("pdf"), Source("html") }

    private val directory = File(context.cacheDir, "pages")

    /** Writes the page of a tab into a file, or returns null if that did not work, as for a page without an end. */
    suspend fun make(kind: Kind, tab: Tab): File? {
        val viewId = tab.viewId ?: return null
        val name = DownloadStore.safeFileName(tab.title.ifBlank { tab.address.site }.replace('/', ' '))
        val file = withContext(Dispatchers.IO) {
            // Whatever was made before this was shared or kept by now.
            directory.deleteRecursively()
            directory.mkdirs()
            File(directory, "$name.${kind.extension}")
        }
        return when (kind) {
            Kind.Source -> file.takeIf { write(it) { path -> engine.commands.writeSource(viewId, path) } }
            Kind.Picture -> file.takeIf { write(it) { path -> engine.commands.writePicture(viewId, path) } }
            Kind.Pdf -> {
                val picture = File(directory, "page.png")
                if (!write(picture) { path -> engine.commands.writePicture(viewId, path) }) return null
                withContext(Dispatchers.Default) { file.takeIf { divide(picture, it) }.also { picture.delete() } }
            }
        }
    }

    /** Has the engine write a file, and waits for it. Returns whether all of the page is in it. */
    private suspend fun write(file: File, ask: (path: String) -> Unit): Boolean = withTimeoutOrNull(TIMEOUT_IN_MILLISECONDS) {
        engine.events.onSubscription { ask(file.path) }.mapNotNull { event ->
            when (event) {
                is EngineEvent.PictureWritten -> event.isComplete.takeIf { event.path == file.path }
                is EngineEvent.SourceWritten -> event.isComplete.takeIf { event.path == file.path }
                else -> null
            }
        }.first()
    } == true

    /** Lays the picture of a page out on sheets of paper. Only the part for one sheet is in the memory at a time. */
    private fun divide(picture: File, target: File): Boolean = try {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(picture.path, it) }
        val decoder = BitmapRegionDecoder.newInstance(picture.path)
        val scale = (SHEET_WIDTH - 2 * MARGIN) / size.outWidth.toFloat()
        val partHeight = ((SHEET_HEIGHT - 2 * MARGIN) / scale).roundToInt()
        val document = PdfDocument()
        for ((index, top) in (0 until size.outHeight step partHeight).withIndex()) {
            val part = Rect(0, top, size.outWidth, (top + partHeight).coerceAtMost(size.outHeight))
            val bitmap = decoder.decodeRegion(part, null)
            val sheet = document.startPage(PdfDocument.PageInfo.Builder(SHEET_WIDTH, SHEET_HEIGHT, index + 1).create())
            val height = (part.height() * scale).roundToInt()
            sheet.canvas.drawBitmap(bitmap, null, Rect(MARGIN, MARGIN, SHEET_WIDTH - MARGIN, MARGIN + height), null)
            document.finishPage(sheet)
            bitmap.recycle()
        }
        decoder.recycle()
        FileOutputStream(target).use(document::writeTo)
        document.close()
        true
    } catch (error: IOException) {
        Log.w(TAG, "The page could not be laid out on paper", error)
        false
    }

    /** Puts a file into the downloads of the device. Returns whether that worked. */
    suspend fun keep(file: File): Boolean = withContext(Dispatchers.IO) {
        try {
            store.store(file)
            true
        } catch (error: IOException) {
            Log.w(TAG, "The page could not be kept", error)
            false
        }
    }

    /** Hands a file to another application, which the user chooses. */
    fun send(activity: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_SEND).setType(DownloadStore.mimeTypeOf(file.name)).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        activity.startActivity(Intent.createChooser(intent, null))
    }

    /** Opens the preview of the system, from which the user prints. */
    fun print(activity: Context, file: File) = print(activity, file.nameWithoutExtension, file::inputStream)

    /** Opens that preview for a PDF that the system lets the browser read. */
    fun print(activity: Context, file: Uri, name: String) = print(activity, name.removeSuffix(".pdf")) {
        context.contentResolver.openInputStream(file) ?: throw IOException("The document is gone")
    }

    private fun print(activity: Context, name: String, open: () -> InputStream) {
        activity.getSystemService(PrintManager::class.java).print(name, PrintedFile(name, open), PrintAttributes.Builder().build())
    }

    /** A PDF that is there already, whatever paper the user has. */
    private class PrintedFile(private val name: String, private val open: () -> InputStream) : PrintDocumentAdapter() {
        override fun onLayout(
            before: PrintAttributes?,
            after: PrintAttributes,
            cancellation: CancellationSignal,
            callback: LayoutResultCallback,
            extras: Bundle?,
        ) {
            val info = PrintDocumentInfo.Builder("$name.pdf").setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build()
            callback.onLayoutFinished(info, before != after)
        }

        override fun onWrite(pages: Array<PageRange>, target: ParcelFileDescriptor, cancellation: CancellationSignal, callback: WriteResultCallback) {
            try {
                FileOutputStream(target.fileDescriptor).use { output -> open().use { it.copyTo(output) } }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (error: IOException) {
                callback.onWriteFailed(error.message)
            }
        }
    }

    private companion object {
        const val TAG = "PageFiles"
        const val TIMEOUT_IN_MILLISECONDS = 30_000L

        /** A4, in the units of PDF, of which there are 72 in an inch. */
        const val SHEET_WIDTH = 595
        const val SHEET_HEIGHT = 842
        const val MARGIN = 24
    }
}
