package com.longebb.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** The six inks everything is printed in, plus a few mixes. */
object Ink {
    val LINE = Color.parseColor("#1B2440")
    val PAPER = Color.parseColor("#F4EAD2")
    val CORAL = Color.parseColor("#E4603F")
    val ROSE = Color.parseColor("#F09A80")
    val TEAL = Color.parseColor("#1F7A7A")
    val MINT = Color.parseColor("#7CC0AE")
    val MUSTARD = Color.parseColor("#F0B83A")
    val WOOD = Color.parseColor("#B9794B")
    val SLATE = Color.parseColor("#8796A8")
    val PLUM = Color.parseColor("#6B4A78")
    val GHOST = Color.parseColor("#BFF3E4")
}

class Sprite(val bmp: Bitmap, val left: Float, val top: Float, val w: Float, val h: Float)

/**
 * Draws like a linocut: flat ink laid slightly off-register from a heavy, uneven
 * key line, with shadow and highlight cut in as tapered gouge marks.
 */
class Lino(val c: Canvas, seed: Int) {
    private val rnd = Random(seed)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }

    fun j(a: Float) = (rnd.nextFloat() - 0.5f) * 2 * a

    fun path(pts: FloatArray, smooth: Boolean, wobble: Float = 1.2f): Path {
        val n = pts.size / 2
        val q = FloatArray(pts.size) { pts[it] + j(wobble) }
        val p = Path()
        if (!smooth) {
            p.moveTo(q[0], q[1])
            for (i in 1 until n) p.lineTo(q[i * 2], q[i * 2 + 1])
        } else {
            p.moveTo((q[2 * n - 2] + q[0]) / 2, (q[2 * n - 1] + q[1]) / 2)
            for (i in 0 until n) {
                val k = (i + 1) % n
                p.quadTo(q[i * 2], q[i * 2 + 1], (q[i * 2] + q[k * 2]) / 2, (q[i * 2 + 1] + q[k * 2 + 1]) / 2)
            }
        }
        p.close()
        return p
    }

    fun print(p: Path, color: Int, shade: Float = 0.38f, out: Float = 3.4f) {
        fill.color = color
        c.save(); c.translate(1.3f, 0.9f); c.drawPath(p, fill); c.restore()
        val b = android.graphics.RectF().also { @Suppress("DEPRECATION") p.computeBounds(it, true) }
        if (shade > 0) {
            c.save(); c.clipPath(p)
            var y = b.top + 3
            while (y < b.bottom + b.width() * 0.4f) {
                val len = b.width() * shade * (0.55f + rnd.nextFloat() * 0.6f)
                gouge(b.right + 3, y - len * 0.35f, b.right - len, y + j(1f), 2.5f + rnd.nextFloat() * 1.3f, Ink.LINE)
                if (rnd.nextFloat() < 0.6f) {
                    val l2 = b.width() * 0.22f
                    gouge(b.left + b.width() * 0.1f, y, b.left + b.width() * 0.1f + l2, y - l2 * 0.3f, 1.7f, Ink.PAPER)
                }
                y += 6.4f + rnd.nextFloat() * 2f
            }
            c.restore()
        }
        if (out > 0) {
            line.color = Ink.LINE
            line.strokeWidth = out; c.drawPath(p, line)
            // A second, thinner pass off to one side makes the line swell and thin.
            c.save(); c.translate(0.9f, 1.1f); line.strokeWidth = out * 0.7f; c.drawPath(p, line); c.restore()
        }
    }

    fun blob(color: Int, vararg pts: Float, shade: Float = 0.38f, out: Float = 3.4f) = print(path(pts, true), color, shade, out)
    fun slab(color: Int, vararg pts: Float, shade: Float = 0.38f, out: Float = 3.4f) = print(path(pts, false), color, shade, out)

    fun oval(color: Int, x: Float, y: Float, rx: Float, ry: Float, shade: Float = 0.38f, out: Float = 3.4f) {
        val n = 9
        val p = FloatArray(n * 2) { i ->
            val a = (i / 2) * World_TAU / n
            if (i % 2 == 0) x + cos(a) * rx * 1.06f else y + sin(a) * ry * 1.06f
        }
        print(path(p, true, minOf(rx, ry) * 0.05f), color, shade, out)
    }

    fun dot(color: Int, x: Float, y: Float, r: Float) { fill.color = color; c.drawCircle(x, y, r, fill) }

    /** One cut of the tool: a sliver, fat in the middle and sharp at both ends. */
    fun gouge(x0: Float, y0: Float, x1: Float, y1: Float, w: Float, color: Int) {
        val dx = x1 - x0; val dy = y1 - y0
        val d = hypot(dx, dy).coerceAtLeast(0.1f)
        val nx = -dy / d * w; val ny = dx / d * w
        val mx = x0 + dx * 0.4f; val my = y0 + dy * 0.4f
        val p = Path().apply {
            moveTo(x0, y0); quadTo(mx + nx, my + ny, x1, y1); quadTo(mx - nx, my - ny, x0, y0); close()
        }
        fill.color = color; c.drawPath(p, fill)
    }

    /** A thick bent limb: kelp stalks, legs, rope. */
    fun limb(color: Int, w: Float, x0: Float, y0: Float, cx: Float, cy: Float, x1: Float, y1: Float) {
        val p = Path().apply { moveTo(x0, y0); quadTo(cx, cy, x1, y1) }
        line.color = Ink.LINE; line.strokeWidth = w + 5.5f; c.drawPath(p, line)
        line.color = color; line.strokeWidth = w; c.drawPath(p, line)
    }

    fun frond(color: Int, x: Float, y: Float, len: Float, angle: Float, fat: Float) {
        c.save(); c.translate(x, y); c.rotate(angle)
        blob(color, 0f, 0f, len * .3f, -fat, len * .65f, -fat * .8f, len * 1.1f, fat * .5f, len * .6f, fat * .7f, len * .25f, fat * .8f, shade = 0f)
        gouge(4f, 0f, len * .85f, 0f, 1.6f, Ink.LINE)
        c.restore()
    }

    /** Salt in the ink: tiny unprinted flecks. */
    fun fleck(left: Float, top: Float, w: Float, h: Float) {
        val p = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP); color = Ink.PAPER }
        repeat((w * h / 160).toInt()) {
            p.alpha = 60 + rnd.nextInt(90)
            c.drawCircle(left + rnd.nextFloat() * w, top + rnd.nextFloat() * h, 0.4f + rnd.nextFloat() * 0.6f, p)
        }
    }
}

private const val World_TAU = 6.2831855f

/** Cuts each block once, at screen resolution, and keeps the print. */
class PrintShop(private val scale: Float) {
    private val done = HashMap<String, Sprite>()

    fun get(key: String, left: Float, top: Float, right: Float, bottom: Float, draw: Lino.() -> Unit): Sprite =
        done.getOrPut(key) {
            val w = right - left; val h = bottom - top
            val bmp = Bitmap.createBitmap((w * scale).toInt() + 1, (h * scale).toInt() + 1, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.scale(scale, scale); c.translate(-left, -top)
            Lino(c, key.hashCode()).apply { draw(); fleck(left, top, w, h) }
            Sprite(bmp, left, top, w, h)
        }
}
