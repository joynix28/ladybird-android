// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui.water

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.core.graphics.PathParser
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.random.Random

/** The manta ray of the browser, seen from above and with its head up. Its middle is at 0, and its wings reach to 39 on each side. */
object RayShape {
    const val PATH = "M0,-15.5 C-2.2,-15.5 -3.6,-16.2 -4.6,-18 C-5.5,-19.8 -6.2,-22.2 -7.8,-22.6 C-9.6,-23 -10.2,-20.6 -9.9,-18.4 " +
        "C-9.6,-16.2 -10.6,-15 -12.6,-13.8 C-20.5,-9.6 -28.6,-4.4 -34.6,3.2 C-37.4,6.8 -39.6,11.4 -39.2,13 C-38.8,14.4 -36.6,13 -34,11.6 " +
        "C-28.4,8.6 -21.6,7.8 -15.8,9.8 C-11.4,11.4 -8.2,14.2 -5.6,17 C-3.6,19.2 -2.2,20.6 -1.5,23 L-0.55,42 C-0.4,44.4 0.4,44.4 0.55,42 " +
        "L1.5,23 C2.2,20.6 3.6,19.2 5.6,17 C8.2,14.2 11.4,11.4 15.8,9.8 C21.6,7.8 28.4,8.6 34,11.6 C36.6,13 38.8,14.4 39.2,13 " +
        "C39.6,11.4 37.4,6.8 34.6,3.2 C28.6,-4.4 20.5,-9.6 12.6,-13.8 C10.6,-15 9.6,-16.2 9.9,-18.4 C10.2,-20.6 9.6,-23 7.8,-22.6 " +
        "C6.2,-22.2 5.5,-19.8 4.6,-18 C3.6,-16.2 2.2,-15.5 0,-15.5 Z"

    private const val SIDE = 256
    private const val WIDTH = 92f

    /** A small picture that has the edges of the large one out of focus. */
    private const val SOFT_SIDE = 22

    /** What the program of the water reads: the ray in red, and its shadow in green. */
    fun mask(): Shader {
        val shape = createBitmap(SIDE, SIDE)
        val path: Path = PathParser.createPathFromPathData(PATH)
        path.transform(
            Matrix().apply {
                postScale(SIDE / WIDTH, SIDE / WIDTH)
                postTranslate(SIDE / 2f, SIDE * 0.4375f)
            },
        )
        Canvas(shape).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        val shapes = pixelsOf(shape)
        val soft = shape.scale(SOFT_SIDE, SOFT_SIDE).scale(SIDE, SIDE)
        val shadows = pixelsOf(soft)
        val colors = IntArray(SIDE * SIDE) { Color.rgb(Color.alpha(shapes[it]), Color.alpha(shadows[it]), 0) }
        val mask = Bitmap.createBitmap(colors, SIDE, SIDE, Bitmap.Config.ARGB_8888)
        return BitmapShader(mask, Shader.TileMode.DECAL, Shader.TileMode.DECAL).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }
    }

    private fun pixelsOf(picture: Bitmap) = IntArray(SIDE * SIDE).also { picture.getPixels(it, 0, SIDE, 0, 0, SIDE, SIDE) }
}

/**
 * Where the ray is.
 *
 * @param center in widths of the water.
 * @param angle where it swims, from 0 for up, clockwise.
 * @param size how wide the picture of it is, in widths of the water.
 * @param spread how far its wings are out, up to 1.
 */
data class RayPosition(val center: Offset, val angle: Float, val size: Float, val spread: Float)

/** The ways that the ray takes through the water, one after the other, with a while between them. */
internal class RayJourney(private val random: Random = Random.Default) {
    private class Way(val start: Float, val duration: Float, val from: Offset, val bend: Offset, val to: Offset, val size: Float)

    private var way: Way? = null
    private var next = Float.NaN

    fun at(time: Float, height: Float): RayPosition? {
        if (next.isNaN()) next = time + 2f + random.nextFloat() * 4f
        if (way == null && time >= next) way = newWay(time, height)
        val way = way ?: return null
        val part = (time - way.start) / way.duration
        if (part >= 1f) {
            this.way = null
            next = time + 14f + random.nextFloat() * 20f
            return null
        }
        val rest = 1f - part
        val center = way.from * (rest * rest) + way.bend * (2f * rest * part) + way.to * (part * part)
        val direction = (way.bend - way.from) * rest + (way.to - way.bend) * part
        return RayPosition(
            center = center,
            angle = atan2(direction.x, -direction.y),
            size = way.size,
            spread = 0.88f + 0.12f * cos((time - way.start) * 2f * PI.toFloat() * BEATS_PER_SECOND),
        )
    }

    private fun newWay(time: Float, height: Float): Way {
        val goesRight = random.nextBoolean()
        val size = 0.26f + random.nextFloat() * 0.12f
        val from = Offset(if (goesRight) -size else 1f + size, height * (0.55f + random.nextFloat() * 0.3f))
        val to = Offset(if (goesRight) 1f + size else -size, height * (0.05f + random.nextFloat() * 0.45f))
        val bend = Offset(0.35f + random.nextFloat() * 0.3f, height * (0.1f + random.nextFloat() * 0.8f))
        val length = hypot(to.x - from.x, to.y - from.y)
        return Way(time, duration = length / SPEED, from, bend, to, size)
    }

    private companion object {
        /** In widths of the water for each second. */
        const val SPEED = 0.115f
        const val BEATS_PER_SECOND = 0.36f
    }
}
