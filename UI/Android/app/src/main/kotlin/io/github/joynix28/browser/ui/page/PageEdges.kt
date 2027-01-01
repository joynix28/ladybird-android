package io.github.joynix28.browser.ui.page

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.annotation.ColorInt

/** The colors along the top and the bottom of a page, which the browser goes on with up to the edges of the screen. */
data class PageEdges(@param:ColorInt val top: Int, @param:ColorInt val bottom: Int) {
    companion object {
        private const val OPAQUE = 0xFF shl 24

        /** Colors that only differ in the lower bits look the same. */
        private const val SIMILAR = 0xF0F0F0

        /** The color that most of an edge has. */
        @ColorInt
        fun colorOf(pixels: IntArray): Int {
            val most = pixels.groupBy { it and SIMILAR }.values.maxByOrNull(List<Int>::size).orEmpty()
            return (most.getOrNull(most.size / 2) ?: 0) or OPAQUE
        }
    }
}

/**
 * Reads the edges of what a surface shows, some time after it may have changed.
 *
 * NB: A page does not tell when its headers come and go, and looking at every frame would cost more than it is worth.
 */
class PageEdgeReader(private val view: SurfaceView, private val onRead: (PageEdges) -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private val topPixels = Bitmap.createBitmap(WIDTH, 1, Bitmap.Config.ARGB_8888)
    private val bottomPixels = Bitmap.createBitmap(WIDTH, 1, Bitmap.Config.ARGB_8888)
    private var isReading = false
    private val read = Runnable { readTop() }

    /** Reads while a page moves. */
    fun follow() {
        if (!handler.hasCallbacks(read)) handler.postDelayed(read, INTERVAL_IN_MILLISECONDS)
    }

    /** Reads now, and again once the page had the time to come to rest. */
    fun settle() {
        handler.removeCallbacks(read)
        for (delay in SETTLING_IN_MILLISECONDS) handler.postDelayed(read, delay)
    }

    fun stop() = handler.removeCallbacks(read)

    private fun readTop() {
        if (isReading || view.height < 2 * HEIGHT || !view.holder.surface.isValid) return
        isReading = true
        copy(Rect(0, 0, view.width, HEIGHT), topPixels) { top ->
            copy(Rect(0, view.height - HEIGHT, view.width, view.height), bottomPixels) { bottom ->
                isReading = false
                onRead(PageEdges(top, bottom))
            }
        }
    }

    private fun copy(source: Rect, pixels: Bitmap, onCopied: (Int) -> Unit) {
        try {
            PixelCopy.request(view, source, pixels, { result ->
                if (result == PixelCopy.SUCCESS) onCopied(PageEdges.colorOf(pixels.toPixels())) else isReading = false
            }, handler)
        } catch (_: IllegalArgumentException) {
            // The surface went away in between.
            isReading = false
        }
    }

    private fun Bitmap.toPixels() = IntArray(width).also { getPixels(it, 0, width, 0, 0, width, 1) }

    private companion object {
        const val WIDTH = 24
        const val HEIGHT = 2
        const val INTERVAL_IN_MILLISECONDS = 120L
        val SETTLING_IN_MILLISECONDS = longArrayOf(60, 400, 1_200)
    }
}
