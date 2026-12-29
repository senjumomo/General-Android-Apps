package com.longebb.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import com.longebb.game.World
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** Thin washes under black ink. Nothing here is bright; only fire is allowed to be warm. */
object Ink {
    val LINE = Color.parseColor("#17120F")
    val PAPER = Color.parseColor("#C6B892")
    val BONE = Color.parseColor("#D6CBAE")
    val RUST = Color.parseColor("#673D31")
    val FLESH = Color.parseColor("#8C7262")
    val MOSS = Color.parseColor("#45473A")
    val LICHEN = Color.parseColor("#717056")
    val BRASS = Color.parseColor("#94753F")
    val WOOD = Color.parseColor("#64503C")
    val SLATE = Color.parseColor("#66645F")
    val PLUM = Color.parseColor("#443B3D")
    val GHOST = Color.parseColor("#A4ADA0")
    val SEPIA = Color.parseColor("#5B3B28")
    val EMBER = Color.parseColor("#B5602B")
    val FLAME = Color.parseColor("#D9A44E")
}

/** A finished picture. [res] is how many pixels it has to a world unit. */
class Sprite(val bmp: Bitmap, val left: Float, val top: Float, val w: Float, val h: Float, val res: Float) {
    val shiver by lazy { Shiver(this) }
    val cast by lazy { Cast(this) }
    val relief by lazy { Relief(this) }

    /** Makes the shadow and the light on it ahead of time. */
    fun ready() { cast; relief }
}

/** How a part of a creature moves. */
enum class Move {
    /** Swings with each pace, and rests when standing. */ STEP,
    /** Hangs or drifts, all the time. */ TRAIL,
    /** Opens when it is about to bite. */ BITE,
}
class Joint(val x: Float, val y: Float, val move: Move, val swing: Float, val phase: Float, val front: Boolean)

/** A creature in pieces: a body, and a picture for each joint. */
class Rig(val body: Sprite, val joints: List<Joint>, val parts: List<Sprite>)

/**
 * Draws like a dip pen on damp paper: a muddy wash that gathers toward the lower
 * right, cross-hatching over it, then a nervous outline that swells, thins and
 * is gone over twice without quite landing in the same place.
 */
class Pen(val c: Canvas, private val seed: Int, private val only: Int? = null) {
    /** Every part that can move, in the order they were drawn. */
    val joints = ArrayList<Joint>()
    /** Drawing one part, or everything but the parts, means keeping the nib off the paper for the rest. */
    private var up = only != null && only >= 0

    /**
     * Draws a leg, claw or jaw that turns about ([x], [y]). Drawn whole, it is just part of the picture;
     * drawn as a [Rig], each joint gets a picture of its own. [front] puts it over the body and not behind it.
     */
    fun joint(x: Float, y: Float, move: Move, swing: Float, phase: Float = 0f, front: Boolean = false, draw: Pen.() -> Unit) {
        val me = joints.size
        joints += Joint(x, y, move, swing, phase, front)
        if (only == null) { draw(); return }
        val was = up; up = only != me; draw(); up = was
    }

    private val rnd = Random(seed)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    /** What the outline is drawn in. Ghosts swap it for something pale. */
    var key = Ink.LINE
    /** How fat the nib is; small copies of big drawings need a fatter one. */
    var nib = 1f

    fun j(a: Float) = (rnd.nextFloat() - 0.5f) * 2 * a
    private fun drift(s: Float) = World.noise(s, 0.5f, seed)

    private fun path(pts: FloatArray, smooth: Boolean, wobble: Float): Path {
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

    fun ink(p: Path, color: Int, shade: Float = 0.5f, out: Float = 2.3f) {
        if (up) return
        fill.color = color
        c.drawPath(p, fill)
        if (shade > 0) {
            val b = RectF().also { @Suppress("DEPRECATION") p.computeBounds(it, true) }
            c.save(); c.clipPath(p); hatch(b, shade); c.restore()
        }
        if (out > 0) outline(p, out)
    }

    private fun hatch(b: RectF, shade: Float) {
        val w = b.width(); val h = b.height()
        fill.shader = LinearGradient(b.left, b.top, b.left + w * .9f, b.top + h, intArrayOf(0x30FFF0CC, 0, 0xA0120D0A.toInt()), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP)
        fill.alpha = 255; c.drawRect(b, fill); fill.shader = null
        // One set leans in from the lit side's opposite, the other crosses it low down.
        var y = b.top - w * .15f
        while (y < b.bottom + w * .5f) {
            val len = w * shade * (.35f + rnd.nextFloat() * .95f)
            scratch(b.right + 2, y, b.right - len, y + len * .5f + j(1.5f), .55f + rnd.nextFloat() * .55f)
            y += 2.6f + rnd.nextFloat() * 2.2f
        }
        var x = b.left + w * .3f
        while (x < b.right + h * .2f) {
            val len = h * shade * (.2f + rnd.nextFloat() * .7f)
            scratch(x, b.bottom + 2, x - len * .3f, b.bottom - len, .5f + rnd.nextFloat() * .45f)
            x += 3f + rnd.nextFloat() * 3.2f
        }
    }

    fun outline(p: Path, w: Float) {
        if (up) return
        line.color = key
        val m = PathMeasure(p, false)
        val at = FloatArray(2); val tan = FloatArray(2)
        do {
            val len = m.length
            for (pass in 0..1) {
                val off = rnd.nextInt(5000).toFloat()
                val amp = if (pass == 0) .9f else 2.1f
                val fat = (if (pass == 0) w else w * .4f) * nib
                var px = Float.NaN; var py = 0f; var s = 0f
                while (s <= len) {
                    m.getPosTan(s, at, tan)
                    val d = (drift(s / 9 + off) * 2 - 1) * amp
                    val x = at[0] - tan[1] * d; val y = at[1] + tan[0] * d
                    val lifted = pass == 1 && drift(s / 26 + off + 900) < .45f
                    if (!px.isNaN() && !lifted) {
                        line.strokeWidth = fat * (.4f + 1.25f * drift(s / 17 + off + 400))
                        c.drawLine(px, py, x, y, line)
                    }
                    px = if (lifted) Float.NaN else x; py = y
                    // Now and then the nib overshoots a turn.
                    if (pass == 0 && rnd.nextFloat() < .022f) scratch(x, y, x + tan[0] * 7 + j(2f), y + tan[1] * 7 + j(2f), .7f, key)
                    s += 1.8f
                }
            }
        } while (m.nextContour())
    }

    fun blob(color: Int, vararg pts: Float, shade: Float = .5f, out: Float = 2.3f) = ink(path(pts, true, 1.6f), color, shade, out)
    fun slab(color: Int, vararg pts: Float, shade: Float = .5f, out: Float = 2.3f) = ink(path(pts, false, 1.4f), color, shade, out)

    fun oval(color: Int, x: Float, y: Float, rx: Float, ry: Float, shade: Float = .5f, out: Float = 2.3f) {
        val n = 8
        val p = FloatArray(n * 2) { i ->
            val a = (i / 2) * World.TAU / n
            if (i % 2 == 0) x + cos(a) * rx * 1.08f else y + sin(a) * ry * 1.08f
        }
        ink(path(p, true, minOf(rx, ry) * .1f), color, shade, out)
    }

    fun dot(color: Int, x: Float, y: Float, r: Float) { if (up) return; fill.color = color; c.drawCircle(x, y, r, fill) }

    /** A single flick of the nib: sharp at both ends, never quite straight. */
    fun scratch(x0: Float, y0: Float, x1: Float, y1: Float, w: Float, color: Int = Ink.LINE) {
        if (up) return
        val dx = x1 - x0; val dy = y1 - y0
        val d = hypot(dx, dy).coerceAtLeast(.1f)
        val nx = -dy / d * nib; val ny = dx / d * nib
        val bend = j(d * .05f) / nib
        val mx = x0 + dx * .4f + nx * bend; val my = y0 + dy * .4f + ny * bend
        val p = Path().apply {
            moveTo(x0, y0); quadTo(mx + nx * w, my + ny * w, x1, y1); quadTo(mx - nx * w, my - ny * w, x0, y0); close()
        }
        fill.color = color; c.drawPath(p, fill)
    }

    /** Anything long and bony: it tapers from [w] to [w1] along a bend. */
    fun limb(color: Int, w: Float, x0: Float, y0: Float, cx: Float, cy: Float, x1: Float, y1: Float, w1: Float = w * .6f, shade: Float = .5f, out: Float = 1.9f) {
        val n = 7
        val side = FloatArray((n + 1) * 4)
        for (i in 0..n) {
            val t = i / n.toFloat(); val u = 1 - t
            val x = u * u * x0 + 2 * u * t * cx + t * t * x1; val y = u * u * y0 + 2 * u * t * cy + t * t * y1
            val tx = 2 * u * (cx - x0) + 2 * t * (x1 - cx); val ty = 2 * u * (cy - y0) + 2 * t * (y1 - cy)
            val d = hypot(tx, ty).coerceAtLeast(.01f)
            val r = (w + (w1 - w) * t) / 2 * (1 + j(.14f))
            side[i * 2] = x - ty / d * r; side[i * 2 + 1] = y + tx / d * r
            val k = (2 * n + 1 - i) * 2
            side[k] = x + ty / d * r; side[k + 1] = y - tx / d * r
        }
        ink(path(side, false, .25f), color, if (w < 4) 0f else shade, out)
    }

    /** A leaf that has been through a lot: torn along both edges. */
    fun rag(color: Int, x: Float, y: Float, len: Float, angle: Float, fat: Float, out: Float = 1.7f) {
        c.save(); c.translate(x, y); c.rotate(angle)
        slab(color, 0f, 0f, len * .16f, -fat * .5f, len * .28f, -fat, len * .36f, -fat * .55f, len * .55f, -fat * .9f, len * .62f, -fat * .4f, len * .8f, -fat * .5f,
            len * 1.05f, fat * .3f, len * .74f, fat * .35f, len * .6f, fat * .95f, len * .5f, fat * .45f, len * .3f, fat * .85f, len * .14f, fat * .4f, shade = .3f, out = out)
        scratch(2f, 0f, len * .85f, 0f, .9f)
        c.restore()
    }

    /** Old paper shows through: blots, damp and a little grit. */
    fun stain(left: Float, top: Float, w: Float, h: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) }
        repeat((w * h / 420).toInt()) {
            p.color = if (rnd.nextFloat() < .7f) 0x1A120D0A else 0x14E8D9B0
            c.drawCircle(left + rnd.nextFloat() * w, top + rnd.nextFloat() * h, 2f + rnd.nextFloat() * 9f, p)
        }
        repeat((w * h / 210).toInt()) {
            p.color = 0x70120D0A
            c.drawCircle(left + rnd.nextFloat() * w, top + rnd.nextFloat() * h, .3f + rnd.nextFloat() * .55f, p)
        }
    }
}

/** Draws each picture once, at screen resolution, and keeps it. */
class Sketchbook(private val scale: Float) {
    private val done = java.util.concurrent.ConcurrentHashMap<String, Sprite>()

    fun get(key: String, left: Float, top: Float, right: Float, bottom: Float, stained: Boolean = true, draw: Pen.() -> Unit): Sprite =
        done.getOrPut(key) {
            val w = right - left; val h = bottom - top
            val bmp = Bitmap.createBitmap((w * scale).toInt() + 1, (h * scale).toInt() + 1, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.scale(scale, scale); c.translate(-left, -top)
            Pen(c, key.hashCode()).apply { draw(); if (stained) stain(left, top, w, h) }
            Sprite(bmp, left, top, w, h, scale)
        }

    private val rigs = java.util.concurrent.ConcurrentHashMap<String, Rig>()

    /** The same drawing as [get], taken apart at its joints. */
    fun rig(key: String, left: Float, top: Float, right: Float, bottom: Float, draw: Pen.() -> Unit): Rig = rigs.getOrPut(key) {
        val w = ((right - left) * scale).toInt() + 1; val h = ((bottom - top) * scale).toInt() + 1
        val px = IntArray(w * h)
        var joints: List<Joint> = emptyList()
        fun lay(only: Int): Sprite {
            val full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(full); c.scale(scale, scale); c.translate(-left, -top)
            val pen = Pen(c, key.hashCode(), only).apply(draw); joints = pen.joints
            // Trim to what was drawn: a claw does not need a page to itself.
            full.getPixels(px, 0, w, 0, 0, w, h)
            var x0 = w; var x1 = 0; var y0 = h; var y1 = 0
            for (y in 0 until h) for (x in 0 until w) if (px[y * w + x] ushr 24 != 0) { if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y }
            if (x1 < x0) { x0 = 0; x1 = 0; y0 = 0; y1 = 0 }
            val bmp = Bitmap.createBitmap(x1 - x0 + 1, y1 - y0 + 1, Bitmap.Config.ARGB_8888)
            bmp.setPixels(px, y0 * w + x0, w, 0, 0, bmp.width, bmp.height); full.recycle()
            val l = left + x0 / scale; val t = top + y0 / scale; val pw = bmp.width / scale; val ph = bmp.height / scale
            val on = Canvas(bmp); on.scale(scale, scale); on.translate(-l, -t)
            Pen(on, key.hashCode() + only).stain(l, t, pw, ph)
            return Sprite(bmp, l, t, pw, ph, scale)
        }
        val body = lay(-1)
        Rig(body, joints, joints.indices.map { lay(it) })
    }
}
