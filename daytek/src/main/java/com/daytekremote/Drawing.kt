package com.daytekremote

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.cos
import kotlin.math.sin

enum class Side(val degrees: Float) { Up(-90f), Right(0f), Down(90f), Left(180f) }

/** One key of the ring, filling its own box. [inner] is the hole's radius over the ring's. */
class RingKeyShape(private val side: Side, private val inner: Float, private val halfAngle: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val wide = side == Side.Up || side == Side.Down
        val r = (if (wide) size.width else size.height) / (2 * sin(Math.toRadians(halfAngle.toDouble())).toFloat())
        val c = when (side) {
            Side.Up -> Offset(size.width / 2, r)
            Side.Down -> Offset(size.width / 2, size.height - r)
            Side.Left -> Offset(r, size.height / 2)
            Side.Right -> Offset(size.width - r, size.height / 2)
        }
        return Outline.Generic(Path().apply {
            arcTo(Rect(c, r), side.degrees - halfAngle, halfAngle * 2, true)
            arcTo(Rect(c, r * inner), side.degrees + halfAngle, -halfAngle * 2, false)
            close()
        })
    }

    companion object {
        /** Long and short side of a key's box, over the ring's radius. */
        fun extent(inner: Float, halfAngle: Float): Pair<Float, Float> {
            val a = Math.toRadians(halfAngle.toDouble())
            return (2 * sin(a)).toFloat() to (1 - inner * cos(a)).toFloat()
        }
    }
}

/** Which of the seven segments (top, upper right, lower right, bottom, lower left, upper left, middle) are lit. */
private val SEGMENTS = intArrayOf(0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F)

/** LCD digits, with the unlit segments faintly visible as on the real thing. Null shows none lit. */
@Composable
fun LcdNumber(value: Int?, ink: Color, modifier: Modifier) = Canvas(modifier) {
    val gap = size.width * 0.1f
    val w = (size.width - gap) / 2
    for (i in 0..1) {
        val lit = value?.let { SEGMENTS[if (i == 0) it / 10 % 10 else it % 10] } ?: 0
        digit(Offset(i * (w + gap), 0f), Size(w, size.height), lit, ink)
    }
}

private fun DrawScope.digit(at: Offset, s: Size, lit: Int, ink: Color) {
    val t = s.width * 0.19f
    val half = s.height / 2
    val e = t * 0.12f
    fun bar(horizontal: Boolean, x: Float, y: Float, length: Float, on: Boolean) {
        val p = Path()
        // A bar with pointed ends, centred on the line between two corners.
        val pts = listOf(0f to 0f, t / 2 to -t / 2, length - t / 2 to -t / 2, length to 0f, length - t / 2 to t / 2, t / 2 to t / 2)
        pts.forEachIndexed { i, (a, b) ->
            val q = at + if (horizontal) Offset(x + a, y + b) else Offset(x + b, y + a)
            if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y)
        }
        p.close()
        drawPath(p, if (on) ink else ink.copy(alpha = 0.06f))
    }
    val l = t / 2; val r = s.width - t / 2; val top = t / 2; val low = s.height - t / 2
    val across = r - l - 2 * e; val down = half - top - 2 * e
    bar(true, l + e, top, across, lit and 1 != 0)
    bar(false, r, top + e, down, lit and 2 != 0)
    bar(false, r, half + e, down, lit and 4 != 0)
    bar(true, l + e, low, across, lit and 8 != 0)
    bar(false, l, half + e, down, lit and 16 != 0)
    bar(false, l, top + e, down, lit and 32 != 0)
    bar(true, l + e, half, across, lit and 64 != 0)
}

@Composable
fun ModeIcon(mode: Mode, ink: Color, modifier: Modifier) = Canvas(modifier) {
    val c = center; val r = size.minDimension / 2; val w = size.minDimension * 0.09f
    fun line(a: Offset, b: Offset) = drawLine(ink, a, b, w, StrokeCap.Round)
    fun polar(angle: Int, d: Float) = Math.toRadians(angle.toDouble()).let { c + Offset((cos(it) * d * r).toFloat(), (sin(it) * d * r).toFloat()) }
    when (mode) {
        Mode.Cool -> for (i in 0 until 6) rotate(i * 60f) {
            line(c, c - Offset(0f, r * 0.9f))
            line(c - Offset(0f, r * 0.5f), c + Offset(-r * 0.27f, -r * 0.77f))
            line(c - Offset(0f, r * 0.5f), c + Offset(r * 0.27f, -r * 0.77f))
        }
        Mode.Heat -> {
            drawCircle(ink, r * 0.4f, c, style = Stroke(w))
            for (i in 0 until 8) line(polar(i * 45, 0.68f), polar(i * 45, 0.92f))
        }
        Mode.Dry -> drawPath(Path().apply {
            moveTo(c.x, c.y - r * 0.9f)
            cubicTo(c.x + r * 0.3f, c.y - r * 0.4f, c.x + r * 0.66f, c.y, c.x + r * 0.66f, c.y + r * 0.28f)
            arcTo(Rect(Offset(c.x, c.y + r * 0.28f), r * 0.66f), 0f, 180f, false)
            cubicTo(c.x - r * 0.66f, c.y, c.x - r * 0.3f, c.y - r * 0.4f, c.x, c.y - r * 0.9f)
            close()
        }, ink, style = Stroke(w))
        Mode.Fan -> {
            for (i in 0 until 3) rotate(i * 120f) {
                drawPath(Path().apply {
                    moveTo(c.x, c.y - r * 0.12f)
                    cubicTo(c.x - r * 0.5f, c.y - r * 0.55f, c.x - r * 0.2f, c.y - r, c.x + r * 0.25f, c.y - r * 0.88f)
                    cubicTo(c.x + r * 0.55f, c.y - r * 0.7f, c.x + r * 0.15f, c.y - r * 0.5f, c.x, c.y - r * 0.12f)
                }, ink, style = Stroke(w))
            }
        }
        Mode.Auto -> {
            line(c + Offset(-r * 0.55f, r * 0.7f), c + Offset(0f, -r * 0.75f))
            line(c + Offset(r * 0.55f, r * 0.7f), c + Offset(0f, -r * 0.75f))
            line(c + Offset(-r * 0.34f, r * 0.2f), c + Offset(r * 0.34f, r * 0.2f))
        }
    }
}

@Composable
fun PowerIcon(ink: Color, modifier: Modifier) = Canvas(modifier) {
    val w = size.minDimension * 0.1f; val r = size.minDimension / 2 - w
    drawArc(ink, -60f, 300f, false, center - Offset(r, r), Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Round))
    drawLine(ink, center - Offset(0f, r * 1.1f), center - Offset(0f, r * 0.15f), w, StrokeCap.Round)
}

/** Two arrowheads pointing apart (a swing key) or one (a temperature key). */
@Composable
fun Arrows(sides: List<Side>, ink: Color, modifier: Modifier) = Canvas(modifier) {
    for (side in sides) rotate(side.degrees) {
        val s = size.minDimension
        val x = center.x + if (sides.size > 1) s * 0.14f else -s * 0.12f
        drawPath(Path().apply {
            moveTo(x, center.y - s * 0.26f); lineTo(x + s * 0.3f, center.y); lineTo(x, center.y + s * 0.26f); close()
        }, ink)
    }
}

/** Fan strength as rising bars; Auto lights none of them and is named beside it. */
@Composable
fun FanBars(level: Int, ink: Color, modifier: Modifier) = Canvas(modifier) {
    val w = size.width / 4
    for (i in 0 until 3) {
        val h = size.height * (0.4f + 0.3f * i)
        drawRoundRect(if (i < level) ink else ink.copy(alpha = 0.15f), Offset(i * w * 1.5f, size.height - h), Size(w, h), CornerRadius(w * 0.2f))
    }
}
