package io.github.joynix28.browser.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Corners whose curve starts gently, and not all at once where the straight side ends, as that of a circle does.
 *
 * The curve is the one of https://www.figma.com/blog/desperately-seeking-squircles: an arc in the middle, with a Bézier
 * curve on each side that leads to the straight one.
 */
class SmoothCornerShape(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {
    constructor(radius: Dp) : this(CornerSize(radius), CornerSize(radius), CornerSize(radius), CornerSize(radius))

    override fun copy(topStart: CornerSize, topEnd: CornerSize, bottomEnd: CornerSize, bottomStart: CornerSize) =
        SmoothCornerShape(topStart, topEnd, bottomEnd, bottomStart)

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        if (topStart + topEnd + bottomEnd + bottomStart == 0f) return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        val isLtr = layoutDirection == LayoutDirection.Ltr
        val room = min(size.width, size.height) / 2
        val corners = listOf(
            if (isLtr) topStart else topEnd,
            if (isLtr) topEnd else topStart,
            if (isLtr) bottomEnd else bottomStart,
            if (isLtr) bottomStart else bottomEnd,
        ).map { Corner.of(it, room) }
        return Outline.Generic(pathOf(size, corners))
    }

    /**
     * One corner, in lengths along the sides that meet there.
     *
     * @param reach how far from the corner the curve starts.
     * @param arc how far the arc goes, on each side.
     * @param lead the handles and the end of the Bézier curve that leads to the arc.
     */
    private class Corner(val radius: Float, val reach: Float, val arc: Float, val lead: Lead) {
        class Lead(val a: Float, val b: Float, val c: Float, val d: Float)

        companion object {
            fun of(radius: Float, room: Float): Corner {
                val limited = min(radius, room)
                // Where there is no room for a longer curve, as in a pill, the corner is as round as that of a circle.
                val smoothing = if (limited <= 0f) 0f else min(SMOOTHING, room / limited - 1)
                val reach = (1 + smoothing) * limited
                val arcAngle = QUARTER * (1 - smoothing)
                val arc = sin(arcAngle / 2) * limited * sqrt(2f)
                val rest = (QUARTER - arcAngle) / 2
                val tangent = limited * tan(rest / 2)
                val turn = QUARTER / 2 * smoothing
                val c = tangent * cos(turn)
                val d = c * tan(turn)
                val b = (reach - arc - c - d) / 3
                return Corner(limited, reach, arc, Lead(2 * b, b, c, d))
            }

            private const val QUARTER = (PI / 2).toFloat()
        }
    }

    private companion object {
        const val SMOOTHING = 0.6f

        fun pathOf(size: Size, corners: List<Corner>): Path {
            val (width, height) = size
            val path = Path()
            val (topLeft, topRight, bottomRight, bottomLeft) = corners
            path.moveTo(topLeft.reach, 0f)
            path.lineTo(width - topRight.reach, 0f)
            path.corner(topRight, width - topRight.reach, 0f, along = Direction(1f, 0f), across = Direction(0f, 1f))
            path.lineTo(width, height - bottomRight.reach)
            path.corner(bottomRight, width, height - bottomRight.reach, along = Direction(0f, 1f), across = Direction(-1f, 0f))
            path.lineTo(bottomLeft.reach, height)
            path.corner(bottomLeft, bottomLeft.reach, height, along = Direction(-1f, 0f), across = Direction(0f, -1f))
            path.lineTo(0f, topLeft.reach)
            path.corner(topLeft, 0f, topLeft.reach, along = Direction(0f, -1f), across = Direction(1f, 0f))
            path.close()
            return path
        }

        /** The handle length of a Bézier curve that is a quarter of a circle, for a radius of one. */
        fun handleOfArc(angle: Float) = 4f / 3f * tan(angle / 4)

        /** Goes around a corner from where its curve starts, first along one side and then across it. */
        fun Path.corner(corner: Corner, x: Float, y: Float, along: Direction, across: Direction) {
            if (corner.radius <= 0f) return
            val lead = corner.lead
            val pen = Pen(this, x, y, along, across)
            pen.curve(lead.a, 0f, lead.a + lead.b, 0f, lead.a + lead.b + lead.c, lead.d)
            pen.arc(corner)
            pen.curve(lead.d, lead.c, lead.d, lead.b + lead.c, lead.d, lead.a + lead.b + lead.c)
        }
    }

    private class Direction(val x: Float, val y: Float)

    /** Draws in lengths along and across a side, whichever way the side goes. */
    private class Pen(val path: Path, var x: Float, var y: Float, val along: Direction, val across: Direction) {
        fun curve(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
            path.cubicTo(at(x1, y1).first, at(x1, y1).second, at(x2, y2).first, at(x2, y2).second, at(x3, y3).first, at(x3, y3).second)
            val end = at(x3, y3)
            x = end.first
            y = end.second
        }

        fun arc(corner: Corner) {
            if (corner.arc <= 0f) return
            // The arc goes as far along as across, and starts as steep as the curve before it ends.
            val angle = 2 * asin((corner.arc / (corner.radius * sqrt(2f))).coerceAtMost(1f))
            val start = ((PI / 2).toFloat() - angle) / 2
            val handle = handleOfArc(angle) * corner.radius
            val end = start + angle
            curve(
                handle * cos(start),
                handle * sin(start),
                corner.arc - handle * cos(end),
                corner.arc - handle * sin(end),
                corner.arc,
                corner.arc,
            )
        }

        private fun at(u: Float, v: Float) = x + u * along.x + v * across.x to y + u * along.y + v * across.y
    }
}
