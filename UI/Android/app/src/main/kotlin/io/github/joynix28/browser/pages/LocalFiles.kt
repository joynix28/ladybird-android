// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import io.github.joynix28.browser.downloads.DownloadStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Documents of the device that the user opens in a tab, such as a PDF or a page that was saved.
 *
 * NB: The engine only reads files that are its own, so it gets a copy. Each copy has a directory to itself, so that a page
 *     finds no other document next to it.
 */
class LocalFiles(
    private val context: Context,
    private val directory: File,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Copies a document, and returns the address of the copy, or null if the document cannot be read. */
    suspend fun import(document: Uri): String? = withContext(dispatcher) {
        try {
            val input = context.contentResolver.openInputStream(document) ?: return@withContext null
            val copy = File(File(directory, UUID.randomUUID().toString()), nameOf(document))
            input.use {
                copy.parentFile?.mkdirs()
                copy.outputStream().use { output -> input.copyTo(output) }
            }
            Uri.fromFile(copy).toString()
        } catch (error: IOException) {
            Log.w(TAG, "The document could not be read", error)
            null
        } catch (error: SecurityException) {
            Log.w(TAG, "The document is not for this application", error)
            null
        }
    }

    fun nameOf(document: Uri): String {
        val name = context.contentResolver.query(document, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: document.lastPathSegment.orEmpty()
        val safeName = DownloadStore.safeFileName(name)
        // The engine goes by the extension, and some applications leave it out of the name.
        val type = context.contentResolver.getType(document)
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(type)
        return if ('.' in safeName || extension == null) safeName else "$safeName.$extension"
    }

    /** Deletes the copies that no tab shows any more. */
    suspend fun removeUnused(openUrls: List<String>) = withContext(dispatcher) {
        directory.listFiles().orEmpty()
            .filterNot { copy -> openUrls.any { copy.name in it } }
            .forEach { it.deleteRecursively() }
    }

    companion object {
        private const val TAG = "LocalFiles"

        /** What the engine can show. */
        val types = arrayOf("text/*", "application/pdf", "application/xhtml+xml", "image/*", "audio/*", "video/*")
    }
}
