package com.longebb.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import com.longebb.game.Light
import com.longebb.game.World
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Which way each part of a picture faces, worked out from its outline as if every
 * stretch of it were rounded like a barrel: one mask for what faces right, one for
 * left, one for what faces the viewer, and shade for either side. Light only
 * catches the washes: the masks leave every ink line in the picture as dark as it was.
 */
class Relief(s: Sprite) {
    val right: Bitmap
    val left: Bitmap
    val face: Bitmap
    /** What falls dark when the light is on the left, and on the right. */
    val rightShade: Bitmap
    val leftShade: Bitmap
    /** The whole of it, for when the light is behind. */
    val back: Bitmap

    init {
        val res = s.res / 2
        val w = (s.w * res).toInt().coerceAtLeast(1); val h = (s.h * res).toInt().coerceAtLeast(1)
        val small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(small).drawBitmap(s.bmp, null, RectF(0f, 0f, w.toFloat(), h.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        val px = IntArray(w * h); small.getPixels(px, 0, w, 0, 0, w, h); small.recycle()
        val turn = FloatArray(w * h) { 9f }
        for (y in 0 until h) {
            var x = 0
            while (x < w) {
                if (px[y * w + x] ushr 24 < 96) { x++; continue }
                val from = x
                while (x < w && px[y * w + x] ushr 24 >= 96) x++
                for (i in from until x) turn[y * w + i] = (i + .5f - from) / (x - from) * 2 - 1
            }
        }
        val out = Array(6) { IntArray(w * h) }
        for (y in 0 until h) for (x in 0 until w) {
            if (turn[y * w + x] > 2f) continue
            // Neighbouring rows are averaged, so a ragged edge doesn't comb the light.
            var sum = 0f; var n = 0
            for (k in -4..4) { val q = y + k; if (q in 0 until h) { val v = turn[q * w + x]; if (v < 2f) { sum += v; n++ } } }
            val nx = sum / n
            val q = px[y * w + x]; val a = q ushr 24
            val bright = (Color.red(q) * .3f + Color.green(q) * .59f + Color.blue(q) * .11f) / 255f
            val wash = ((bright - .09f) * 4.2f).coerceIn(0f, 1f) // nothing for ink, all of it for paper
            // Loose strokes, all leaning one way, a little uneven.
            val at = (x * .8f + y * .6f) / res / 7.5f + World.noise(x / res / 40f, y / res / 40f, 61) * 1.6f
            val gap = abs((at - floor(at)) * 2 - 1)
            fun put(k: Int, much: Float, inked: Float) {
                val i = much.coerceIn(0f, 1f)
                val stroke = ((i * 1.3f - gap) * 3f).coerceIn(0f, 1f)
                out[k][y * w + x] = Color.argb((a * i * (1 - inked + inked * stroke)).toInt().coerceIn(0, 255), 0, 0, 0)
            }
            val r = nx.coerceAtLeast(0f); val l = (-nx).coerceAtLeast(0f)
            put(0, r.pow(1.7f) * wash, .3f); put(1, l.pow(1.7f) * wash, .3f)
            put(2, sqrt((1 - nx * nx).coerceAtLeast(0f)) * wash, .2f)
            put(3, ((nx + .1f) / 1.1f).coerceAtLeast(0f).pow(1.35f) * wash, .6f); put(4, ((.1f - nx) / 1.1f).coerceAtLeast(0f).pow(1.35f) * wash, .6f); put(5, wash, 0f)
        }
        val done = out.map { q -> Bitmap.createBitmap(q, w, h, Bitmap.Config.ARGB_8888).let { b -> b.extractAlpha().also { b.recycle() } } }
        right = done[0]; left = done[1]; face = done[2]; rightShade = done[3]; leftShade = done[4]; back = done[5]
    }
}

/** The strongest light falling on whatever is about to be drawn, and the ink to show it with. */
class Lamp {
    private var side = 0f
    private var front = 0f
    private var power = 0f
    private var tone = 0
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
    private val gloom = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    val on get() = power > .04f
    fun off() { power = 0f }
    /** Call when the canvas is mirrored, so the light stays where it is. */
    fun mirror() { side = -side }
    /** Whoever you are playing has to stay easy to see. */
    fun soften() { power *= .8f }

    fun aim(lights: List<Light>, x: Float, y: Float, dark: Float, t: Float) {
        power = 0f
        for ((n, l) in lights.withIndex()) {
            val dx = l.x - x; val dy = l.y - y; val d = hypot(dx, dy)
            val great = l.flame > 200f
            if (d < (if (great) 75f else 24f) || d > l.r * 1.15f) continue
            val fall = 1 - (d / (l.r * 1.15f)).pow(2)
            val q = fall * (if (l.flame > 0) 1f else .45f) * maxOf(dark, if (l.warm && !great) .3f else 0f) *
                if (l.flame in 1f..200f) .88f + World.hash(floor(t * 9).toInt(), n, 94) * .24f else 1f
            if (q <= power) continue
            power = q.coerceAtMost(1f)
            side = dx / d; front = dy / d
            tone = if (l.flame > 0) 0xE79A4B else 0x8FA088
        }
    }

    private val box = RectF()

    /** Goes over [s] where it was just drawn. */
    fun touch(c: Canvas, s: Sprite, x: Float, y: Float, alpha: Int) {
        val r = s.relief; val k = power * alpha
        // Laid flat, not through the shivering mesh: a mesh ignores how see-through its paint is. It doesn't
        // show, because none of this touches the ink lines, and they are wider than the shiver.
        box.set(x + s.left, y + s.top, x + s.left + s.w, y + s.top + s.h)
        fun lay(b: Bitmap, p: Paint, rgb: Int, a: Float) {
            if (a < 6f) return
            p.color = rgb or 0xFF000000.toInt(); p.alpha = a.toInt().coerceAtMost(255)
            c.drawBitmap(b, null, box, p)
        }
        // First the dark goes on the far side, then the fire catches the near one.
        lay(if (side > 0) r.leftShade else r.rightShade, gloom, DARK, k * abs(side) * .9f)
        if (front < 0) lay(r.back, gloom, DARK, k * -front * .5f)
        lay(if (side > 0) r.right else r.left, glow, tone, k * abs(side))
        if (front > 0) lay(r.face, glow, tone, k * front * .6f)
    }

    private companion object { const val DARK = 0x100B09 }
}
