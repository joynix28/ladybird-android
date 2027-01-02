// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.documents

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import android.util.Log
import java.io.Closeable
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** An open PDF, whose pages another process draws: see [PdfService]. */
class PdfDocumentReader private constructor(
    private val context: Context,
    private val connection: ServiceConnection,
    private val service: Messenger,
) : Closeable {
    /** The height of each page for a width of 1. */
    var shapes: List<Float> = emptyList()
        private set

    private val answers = mutableMapOf<Int, CompletableDeferred<Bundle>>()
    private var nextRequest = 1
    private val inbox = Messenger(Handler(Looper.getMainLooper()) { message -> answers.remove(message.arg1)?.complete(message.data) == true })

    private suspend fun ask(what: Int, request: Bundle): Bundle? = withContext(Dispatchers.Main.immediate) {
        val number = nextRequest++
        val answer = CompletableDeferred<Bundle>()
        answers[number] = answer
        try {
            service.send(Message.obtain(null, what, number, 0).apply {
                data = request
                replyTo = inbox
            })
            withTimeoutOrNull(TIME_TO_ANSWER) { answer.await() }
        } catch (_: RemoteException) {
            null
        } finally {
            answers -= number
        }
    }

    suspend fun draw(page: Int, width: Int): Bitmap? {
        val request = Bundle().apply {
            putInt(PdfService.PAGE, page)
            putInt(PdfService.WIDTH, width)
        }
        return ask(PdfService.DRAW, request)?.getParcelable(PdfService.PICTURE, Bitmap::class.java)
    }

    /** The text of a page, or null if the system cannot tell. */
    suspend fun read(page: Int): String? =
        ask(PdfService.READ, Bundle().apply { putInt(PdfService.PAGE, page) })?.getString(PdfService.TEXT)?.ifBlank { null }

    override fun close() = context.unbindService(connection)

    sealed interface Result {
        class Open(val document: PdfDocumentReader) : Result

        /** It opens with a password alone. */
        data object Locked : Result

        data object Failed : Result
    }

    companion object {
        private val TIME_TO_ANSWER = 30.seconds
        private var documents = 0

        /** Whether the system opens PDFs with a password. */
        val takesPasswords: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

        suspend fun open(context: Context, file: Uri, password: String? = null): Result = withContext(Dispatchers.Main.immediate) {
            val descriptor = withContext(Dispatchers.IO) { descriptorOf(context, file) } ?: return@withContext Result.Failed
            val reader = descriptor.use { connect(context)?.also { reader -> reader.start(it, password)?.let { result -> return@withContext result } } }
            if (reader == null) Result.Failed else Result.Open(reader)
        }

        private suspend fun PdfDocumentReader.start(file: ParcelFileDescriptor, password: String?): Result? {
            val request = Bundle().apply {
                putParcelable(PdfService.FILE, file)
                putString(PdfService.PASSWORD, password)
            }
            val answer = ask(PdfService.OPEN, request)
            shapes = answer?.getFloatArray(PdfService.SHAPES)?.toList().orEmpty()
            if (shapes.isNotEmpty()) return null
            close()
            return if (answer?.getBoolean(PdfService.IS_LOCKED) == true) Result.Locked else Result.Failed
        }

        /** Starts a process for one document. */
        private suspend fun connect(context: Context): PdfDocumentReader? = suspendCancellableCoroutine { continuation ->
            val connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                    if (continuation.isActive) continuation.resume(PdfDocumentReader(context, this, Messenger(binder)))
                }

                override fun onServiceDisconnected(name: ComponentName) {}
            }
            val isBound = context.bindIsolatedService(
                Intent(context, PdfService::class.java), Context.BIND_AUTO_CREATE, "pdf${documents++}", context.mainExecutor, connection,
            )
            if (!isBound && continuation.isActive) continuation.resume(null)
            continuation.invokeOnCancellation { context.unbindService(connection) }
        }

        /** NB: The reader of the system goes back and forth in the file, which not every application can offer. So it gets a copy then. */
        private fun descriptorOf(context: Context, file: Uri): ParcelFileDescriptor? = try {
            val descriptor = context.contentResolver.openFileDescriptor(file, "r")
            if (descriptor == null || descriptor.statSize >= 0) {
                descriptor
            } else {
                val copy = File.createTempFile("document", ".pdf", context.cacheDir)
                ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { source -> copy.outputStream().use(source::copyTo) }
                ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY).also { copy.delete() }
            }
        } catch (error: IOException) {
            Log.w("PdfDocumentReader", "The document could not be read", error)
            null
        } catch (error: SecurityException) {
            Log.w("PdfDocumentReader", "The document is not for this application", error)
            null
        }
    }
}
