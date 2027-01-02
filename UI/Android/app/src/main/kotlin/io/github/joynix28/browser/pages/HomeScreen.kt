// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import androidx.core.net.toUri
import io.github.joynix28.browser.MainActivity
import java.security.MessageDigest

/** Puts pages on the home screen of the device, next to the applications. */
object HomeScreen {
    fun canPin(context: Context): Boolean = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    /** Asks the system to add a page, which asks the user where to. */
    fun pin(context: Context, url: String, title: String, icon: ByteArray?) {
        val address = PageAddress(url)
        val name = title.ifBlank { address.site }
        val shortcut = ShortcutInfoCompat.Builder(context, idOf(url))
            .setShortLabel(name.take(MAXIMUM_LABEL_LENGTH))
            .setLongLabel(name)
            .setIcon(IconCompat.createWithAdaptiveBitmap(draw(context, address.host.orEmpty(), icon)))
            .setIntent(Intent(Intent.ACTION_VIEW, url.toUri(), context, MainActivity::class.java))
            .build()
        ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }

    private fun idOf(url: String): String =
        MessageDigest.getInstance("SHA-256").digest(url.encodeToByteArray()).take(8).joinToString("", "page-") { "%02x".format(it) }

    /** The icon of a site in the middle of a picture, of which the launcher cuts the edges off in a shape of its own. */
    private fun draw(context: Context, host: String, icon: ByteArray?): Bitmap {
        val size = (ICON_SIZE_IN_DP * context.resources.displayMetrics.density).toInt()
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val picture = icon?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        if (picture != null) {
            canvas.drawColor(Color.WHITE)
            val edge = size * (1 - SIZE_OF_PICTURE) / 2
            canvas.drawBitmap(picture, null, RectF(edge, edge, size - edge, size - edge), Paint(Paint.FILTER_BITMAP_FLAG))
            return bitmap
        }
        val name = host.removePrefix("www.")
        val hue = name.fold(7) { sum, character -> sum * 31 + character.code }.mod(360).toFloat()
        canvas.drawColor(Color.HSVToColor(floatArrayOf(hue, 0.62f, 0.78f)))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = size * 0.36f
            typeface = Typeface.DEFAULT_BOLD
        }
        val letter = name.firstOrNull(Char::isLetterOrDigit)?.uppercase() ?: "•"
        canvas.drawText(letter, size / 2f, size / 2f - (paint.ascent() + paint.descent()) / 2, paint)
        return bitmap
    }

    private const val MAXIMUM_LABEL_LENGTH = 24
    private const val ICON_SIZE_IN_DP = 108
    private const val SIZE_OF_PICTURE = 0.42f
}
