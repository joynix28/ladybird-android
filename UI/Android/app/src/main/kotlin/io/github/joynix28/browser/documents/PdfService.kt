// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.documents

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.core.graphics.createBitmap
import java.io.IOException

/**
 * Draws the pages of a PDF, in a process that has no rights of its own: it sees no files, no network and nothing of the browser.
 * A PDF that makes the reader of the system do something else gets nowhere from there.
 *
 * Each document has a process of its own, which ends with it. See [PdfDocumentReader], which talks to it.
 */
class PdfService : Service() {
    private var document: PdfRenderer? = null
    private val messenger by lazy { Messenger(Handler(Looper.getMainLooper(), ::handle)) }

    override fun onBind(intent: Intent): IBinder = messenger.binder

    override fun onDestroy() {
        document?.close()
        super.onDestroy()
    }

    private fun handle(message: Message): Boolean {
        val answer = Message.obtain(null, message.what, message.arg1, 0)
        answer.data = when (message.what) {
            OPEN -> open(message.data)
            DRAW -> draw(message.data)
            READ -> read(message.data)
            else -> return false
        }
        try {
            message.replyTo.send(answer)
        } catch (_: RemoteException) {
            // The browser is gone, and this process goes along with it.
        }
        return true
    }

    private fun open(request: Bundle): Bundle = Bundle().apply {
        val file = request.getParcelable(FILE, ParcelFileDescriptor::class.java) ?: return@apply
        val password = request.getString(PASSWORD)
        try {
            val opened = if (password != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                PdfRenderer(file, LoadParams.Builder().setPassword(password).build())
            } else {
                PdfRenderer(file)
            }
            document = opened
            putFloatArray(SHAPES, FloatArray(opened.pageCount) { index -> opened.openPage(index).use { it.height.toFloat() / it.width } })
        } catch (_: SecurityException) {
            putBoolean(IS_LOCKED, true)
        } catch (_: IOException) {
            // NB: No shapes say that this is no PDF.
        }
    }

    private fun draw(request: Bundle): Bundle = Bundle().apply {
        val document = document ?: return@apply
        document.openPage(request.getInt(PAGE)).use { page ->
            val width = request.getInt(WIDTH)
            val picture = createBitmap(width, (width.toLong() * page.height / page.width).toInt().coerceIn(1, MAXIMUM_HEIGHT))
            // A page has no paper of its own.
            picture.eraseColor(Color.WHITE)
            page.render(picture, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            putParcelable(PICTURE, picture.asShared())
        }
    }

    private fun read(request: Bundle): Bundle = Bundle().apply {
        val document = document ?: return@apply
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return@apply
        putString(TEXT, document.openPage(request.getInt(PAGE)).use { page -> page.textContents.joinToString("\n") { it.text } })
    }

    internal companion object {
        const val OPEN = 1
        const val DRAW = 2
        const val READ = 3
        const val FILE = "file"
        const val PASSWORD = "password"
        const val SHAPES = "shapes"
        const val IS_LOCKED = "is-locked"
        const val PAGE = "page"
        const val WIDTH = "width"
        const val PICTURE = "picture"
        const val TEXT = "text"

        /** Some PDFs are one page that is as long as a roll of paper. */
        const val MAXIMUM_HEIGHT = 16_000
    }
}
