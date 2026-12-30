package com.headliners.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path

const val INK = 0xFF11131C.toInt()

fun mix(a: Int, b: Int, k: Float) = Color.argb(
    (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * k).toInt(), (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(),
    (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt())
fun fade(c: Int, a: Float) = (c and 0xFFFFFF) or ((Color.alpha(c) * a.coerceIn(0f, 1f)).toInt() shl 24)

/** Two paints and the handful of strokes everything is drawn with. */
class Pen {
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    fun fill(c: Canvas, p: Path, col: Int) { fill.color = col; c.drawPath(p, fill) }
    fun line(c: Canvas, p: Path, col: Int, w: Float) { line.color = col; line.strokeWidth = w; c.drawPath(p, line) }
    fun dot(c: Canvas, x: Float, y: Float, r: Float, col: Int) { fill.color = col; c.drawCircle(x, y, r, fill) }
    fun oval(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, col: Int) { fill.color = col; c.drawOval(x - rx, y - ry, x + rx, y + ry, fill) }
    fun rect(c: Canvas, l: Float, t: Float, r: Float, b: Float, col: Int) { fill.color = col; c.drawRect(l, t, r, b, fill) }
    fun stroke(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, col: Int, w: Float) { line.color = col; line.strokeWidth = w; c.drawLine(x0, y0, x1, y1, line) }
}
