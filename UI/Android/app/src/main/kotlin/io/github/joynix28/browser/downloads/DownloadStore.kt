// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.downloads

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.util.Locale

/** Hands finished downloads over to the system, which keeps them where other applications find them. */
class DownloadStore(private val context: Context) {
    data class StoredFile(val uri: Uri, val mimeType: String)

    /**
     * Moves a file into the downloads of the device, or into a folder that the user chose. The system numbers a name that is
     * taken.
     */
    fun store(file: File, folder: Uri? = null): StoredFile {
        val mimeType = mimeTypeOf(file.name)
        if (folder != null) storeInFolder(file, folder, mimeType)?.let { return it }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw IOException("The system made no file for ${file.name}")
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("The file of the system cannot be written")
            output.use { FileInputStream(file).use { input -> input.copyTo(it) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (error: IOException) {
            resolver.delete(uri, null, null)
            throw error
        }
        file.delete()
        return StoredFile(uri, mimeType)
    }

    /** Returns null if the folder is gone, or no longer open to the browser. */
    private fun storeInFolder(file: File, folder: Uri, mimeType: String): StoredFile? = try {
        val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val document = DocumentsContract.createDocument(context.contentResolver, parent, mimeType, file.name)
        document?.let { uri ->
            val output = context.contentResolver.openOutputStream(uri) ?: throw IOException("The file cannot be written")
            output.use { FileInputStream(file).use { input -> input.copyTo(it) } }
            file.delete()
            StoredFile(uri, mimeType)
        }
    } catch (error: IOException) {
        Log.w(TAG, "The chosen folder cannot be used", error)
        null
    } catch (error: SecurityException) {
        Log.w(TAG, "The chosen folder is not open to the browser", error)
        null
    } catch (error: IllegalArgumentException) {
        Log.w(TAG, "The chosen folder is gone", error)
        null
    }

    /** Deletes a file that the browser put on the device. Returns whether it was there and is gone. */
    fun delete(uri: Uri): Boolean = try {
        if (DocumentsContract.isDocumentUri(context, uri)) {
            DocumentsContract.deleteDocument(context.contentResolver, uri)
        } else {
            context.contentResolver.delete(uri, null, null) > 0
        }
    } catch (_: SecurityException) {
        false
    } catch (_: FileNotFoundException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }

    companion object {
        private const val TAG = "DownloadStore"

        fun mimeTypeOf(fileName: String): String {
            val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "application/octet-stream"
        }

        /**
         * A name for a file that a site suggests, without what would put it elsewhere or hide what it is.
         *
         * NB: Characters that turn the direction of text make "photo\u202Egnp.apk" read as "photokpa.png".
         */
        fun safeFileName(suggested: String): String {
            val name = suggested.substringAfterLast('/').substringAfterLast('\\')
                .filterNot { it.isISOControl() || it in "\"*:<>?|" || it.category == CharCategory.FORMAT }
                .trim(' ', '.')
            if (name.isEmpty()) return "download"
            if (name.length <= MAXIMUM_NAME_LENGTH) return name
            val extension = name.substringAfterLast('.', "").take(MAXIMUM_EXTENSION_LENGTH)
            val stem = name.substringBeforeLast('.').take(MAXIMUM_NAME_LENGTH - extension.length - 1)
            return if (extension.isEmpty()) stem else "$stem.$extension"
        }

        /** The name, with a number if there is a file of that name in the directory. */
        fun unusedFile(directory: File, name: String): File {
            val file = File(directory, name)
            if (!file.exists()) return file
            val extension = file.extension.let { if (it.isEmpty()) "" else ".$it" }
            return generateSequence(1) { it + 1 }
                .map { File(directory, "${file.nameWithoutExtension} ($it)$extension") }
                .first { !it.exists() }
        }

        private const val MAXIMUM_NAME_LENGTH = 120
        private const val MAXIMUM_EXTENSION_LENGTH = 16
    }
}
