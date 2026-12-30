package com.headliners.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path

const val INK = 0xFF11131C.toInt()

/** Reads the small part of SVG path language that the art is written in: M L C Q Z, absolute only. */
fun path(d: String): Path {
    val out = Path(); val tok = d.replace(",", " ").trim().split(Regex("\\s+")); var i = 0; var op = 'M'
    fun n() = tok[i++].toFloat()
    while (i < tok.size) {
        if (tok[i][0].isLetter()) op = tok[i++][0]
        when (op) {
            'M' -> { out.moveTo(n(), n()); op = 'L' }
            'L' -> out.lineTo(n(), n())
            'C' -> out.cubicTo(n(), n(), n(), n(), n(), n())
            'Q' -> out.quadTo(n(), n(), n(), n())
            'Z' -> out.close()
        }
    }
    return out
}

fun mix(a: Int, b: Int, k: Float) = Color.argb(
    (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * k).toInt(), (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(),
    (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt())
fun fade(c: Int, a: Float) = (c and 0xFFFFFF) or ((Color.alpha(c) * a.coerceIn(0f, 1f)).toInt() shl 24)
fun shade(c: Int, k: Float = .34f) = mix(c, fade(0xFF161233.toInt(), 1f), k)

/** Two paints and the handful of strokes everything is drawn with. */
class Pen {
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val limb = Path()

    fun fill(c: Canvas, p: Path, col: Int) { fill.color = col; c.drawPath(p, fill) }
    fun line(c: Canvas, p: Path, col: Int, w: Float) { line.color = col; line.strokeWidth = w; c.drawPath(p, line) }
    fun both(c: Canvas, p: Path, col: Int, w: Float = 4f, ink: Int = INK) { line(c, p, ink, w); fill(c, p, col) }
    fun dot(c: Canvas, x: Float, y: Float, r: Float, col: Int) { fill.color = col; c.drawCircle(x, y, r, fill) }
    fun oval(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, col: Int) { fill.color = col; c.drawOval(x - rx, y - ry, x + rx, y + ry, fill) }
    fun rect(c: Canvas, l: Float, t: Float, r: Float, b: Float, col: Int) { fill.color = col; c.drawRect(l, t, r, b, fill) }
    fun stroke(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, col: Int, w: Float) { line.color = col; line.strokeWidth = w; c.drawLine(x0, y0, x1, y1, line) }

    /** A tapered sausage from one joint to the next. */
    fun bone(c: Canvas, x0: Float, y0: Float, r0: Float, x1: Float, y1: Float, r1: Float, col: Int) {
        val dx = x1 - x0; val dy = y1 - y0; val d = maxOf(.01f, kotlin.math.hypot(dx, dy)); val nx = -dy / d; val ny = dx / d
        fill.color = col
        limb.rewind(); limb.moveTo(x0 + nx * r0, y0 + ny * r0); limb.lineTo(x1 + nx * r1, y1 + ny * r1); limb.lineTo(x1 - nx * r1, y1 - ny * r1); limb.lineTo(x0 - nx * r0, y0 - ny * r0); limb.close()
        c.drawPath(limb, fill); c.drawCircle(x0, y0, r0, fill); c.drawCircle(x1, y1, r1, fill)
    }
}
