package com.daytekremote

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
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

/** Glowing digits. Segments fade in and out like lamps; the unlit ones stay faintly visible. Null shows none lit. */
@Composable
fun Digits(value: Int?, ink: Color, modifier: Modifier) {
    val lamps = List(14) { i ->
        val lit = value?.let { SEGMENTS[if (i < 7) it / 10 % 10 else it % 10] } ?: 0
        animateFloatAsState(if (lit shr (i % 7) and 1 != 0) 1f else 0f, tween(200), label = "segment")
    }
    Canvas(modifier) {
        val gap = size.width * 0.1f
        val w = (size.width - gap) / 2
        for (i in 0..1) digit(Offset(i * (w + gap), 0f), Size(w, size.height), ink) { lamps[i * 7 + it].value }
    }
}

private fun DrawScope.digit(at: Offset, s: Size, ink: Color, lit: (Int) -> Float) {
    val t = s.width * 0.19f
    val half = s.height / 2
    val e = t * 0.12f
    fun bar(lamp: Int, horizontal: Boolean, x: Float, y: Float, length: Float) {
        val p = Path()
        // A bar with pointed ends, centred on the line between two corners.
        val pts = listOf(0f to 0f, t / 2 to -t / 2, length - t / 2 to -t / 2, length to 0f, length - t / 2 to t / 2, t / 2 to t / 2)
        pts.forEachIndexed { i, (a, b) ->
            val q = at + if (horizontal) Offset(x + a, y + b) else Offset(x + b, y + a)
            if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y)
        }
        p.close()
        drawPath(p, ink.copy(alpha = ink.alpha * (0.09f + 0.91f * lit(lamp))))
    }
    val l = t / 2; val r = s.width - t / 2; val top = t / 2; val low = s.height - t / 2
    val across = r - l - 2 * e; val down = half - top - 2 * e
    bar(0, true, l + e, top, across)
    bar(1, false, r, top + e, down)
    bar(2, false, r, half + e, down)
    bar(3, true, l + e, low, across)
    bar(4, false, l, half + e, down)
    bar(5, false, l, top + e, down)
    bar(6, true, l + e, half, across)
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
        drawRoundRect(if (i < level) ink else ink.copy(alpha = ink.alpha * 0.25f), Offset(i * w * 1.5f, size.height - h), Size(w, h), CornerRadius(w * 0.2f))
    }
}

/** The phone's infrared light and the waves it sends out, one after the other as [strength] goes from 0 to 1. */
@Composable
fun SendingIcon(strength: () -> Float, ink: Color, modifier: Modifier) = Canvas(modifier) {
    val w = size.minDimension * 0.1f
    val from = Offset(w, center.y)
    for (i in 0..2) {
        val color = ink.copy(alpha = ink.alpha * (0.3f + 0.7f * (strength() * 3 - i).coerceIn(0f, 1f)))
        val r = size.width * 0.36f * i
        if (i == 0) drawCircle(color, w * 1.1f, from)
        else drawArc(color, -42f, 84f, false, from - Offset(r, r), Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Round))
    }
}

/** One mark per degree around the ring, cold to hot, lit up to the set temperature. */
@Composable
fun Dial(temps: IntRange, temp: Int?, strength: Float, unlit: Color, modifier: Modifier) {
    val level by animateFloatAsState(temp?.toFloat() ?: (temps.first - 1f), label = "dial")
    Canvas(modifier) {
        val r = size.minDimension / 2
        val steps = temps.last - temps.first
        for (t in temps) {
            val at = (t - temps.first).toFloat() / steps
            val lit = (level - t + 1).coerceIn(0f, 1f)
            val current = (1 - kotlin.math.abs(level - t)).coerceIn(0f, 1f)
            rotate(-135f + 270f * at) {
                val length = (7 + 5 * current).dp.toPx()
                val width = (3.5f + 1.5f * current).dp.toPx()
                drawLine(lerp(unlit, heat(at), lit * strength), Offset(center.x, center.y - r + width / 2), Offset(center.x, center.y - r + width / 2 + length), width, StrokeCap.Round)
            }
        }
    }
}

private val HEAT = listOf(Color(0xFF2F7DE8), Color(0xFF17A8BE), Color(0xFF4DB36B), Color(0xFFF0A51C), Color(0xFFE2452B))
private fun heat(t: Float): Color {
    val x = t * (HEAT.size - 1)
    val i = x.toInt().coerceAtMost(HEAT.size - 2)
    return lerp(HEAT[i], HEAT[i + 1], x - i)
}

enum class Glyph { Eco, Turbo, Sleep, Timer, Display, Heater, Health }

@Composable
fun GlyphIcon(glyph: Glyph, ink: Color, modifier: Modifier) = Canvas(modifier) {
    val s = size.minDimension
    val pen = Stroke(s * 0.1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun draw(build: Path.() -> Unit) = drawPath(Path().apply(build), ink, style = pen)
    fun Path.from(x: Float, y: Float) = moveTo(x * s, y * s)
    fun Path.to(x: Float, y: Float) = lineTo(x * s, y * s)
    fun Path.curve(a: Float, b: Float, c: Float, d: Float, x: Float, y: Float) = cubicTo(a * s, b * s, c * s, d * s, x * s, y * s)
    when (glyph) {
        Glyph.Eco -> draw {
            from(0.24f, 0.76f); curve(0.02f, 0.36f, 0.36f, 0.12f, 0.9f, 0.1f); curve(0.92f, 0.62f, 0.64f, 0.98f, 0.24f, 0.76f)
            from(0.1f, 0.92f); curve(0.26f, 0.68f, 0.42f, 0.52f, 0.62f, 0.38f)
        }
        Glyph.Turbo -> draw {
            from(0.14f, 0.2f); to(0.46f, 0.5f); to(0.14f, 0.8f)
            from(0.52f, 0.2f); to(0.84f, 0.5f); to(0.52f, 0.8f)
        }
        Glyph.Sleep -> draw {
            from(0.42f, 0.1f); curve(0.28f, 0.5f, 0.5f, 0.72f, 0.9f, 0.6f)
            curve(0.76f, 0.94f, 0.36f, 1.0f, 0.18f, 0.72f); curve(0.0f, 0.42f, 0.16f, 0.16f, 0.42f, 0.1f); close()
        }
        Glyph.Timer -> {
            drawCircle(ink, s * 0.4f, style = pen)
            draw { from(0.5f, 0.27f); to(0.5f, 0.52f); to(0.66f, 0.62f) }
        }
        Glyph.Display -> draw {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(s * 0.08f, s * 0.2f, s * 0.92f, s * 0.8f, CornerRadius(s * 0.14f)))
            from(0.34f, 0.38f); to(0.34f, 0.62f)
            from(0.54f, 0.38f); to(0.68f, 0.38f); to(0.68f, 0.62f); to(0.54f, 0.62f); close()
        }
        Glyph.Heater -> draw {
            for (x in listOf(0.2f, 0.5f, 0.8f)) { from(x, 0.9f); curve(x - 0.2f, 0.64f, x + 0.2f, 0.38f, x, 0.1f) }
        }
        Glyph.Health -> draw {
            from(0.5f, 0.88f); curve(-0.14f, 0.5f, 0.1f, 0.1f, 0.32f, 0.14f); curve(0.42f, 0.16f, 0.48f, 0.24f, 0.5f, 0.32f)
            curve(0.52f, 0.24f, 0.58f, 0.16f, 0.68f, 0.14f); curve(0.9f, 0.1f, 1.14f, 0.5f, 0.5f, 0.88f); close()
        }
    }
}
