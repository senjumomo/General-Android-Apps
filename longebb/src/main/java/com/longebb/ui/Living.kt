package com.longebb.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import com.longebb.game.Light
import com.longebb.game.World
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** One stroke of a pen, sharp at both ends. */
private fun Path.stroke(x: Float, y: Float, angle: Float, len: Float, w: Float, bend: Float) {
    val ux = cos(angle); val uy = sin(angle)
    val x0 = x - ux * len / 2; val y0 = y - uy * len / 2
    val mx = x - uy * bend; val my = y + ux * bend
    moveTo(x0, y0); quadTo(mx - uy * w, my + ux * w, x0 + ux * len, y0 + uy * len); quadTo(mx + uy * w, my - ux * w, x0, y0); close()
}

/**
 * The same picture as if it had been inked three times over: a loose grid of
 * points, each nudged a little differently from take to take. Whatever touches
 * the ground barely moves, so nothing looks as if it is sliding about.
 */
class Shiver(s: Sprite) {
    val cols = (s.w / 15).toInt().coerceIn(3, 14)
    val rows = (s.h / 15).toInt().coerceIn(3, 22)
    private val wide = s.bmp.width / s.res
    private val tall = s.bmp.height / s.res
    val takes = Array(TAKES) { take ->
        FloatArray((cols + 1) * (rows + 1) * 2) { i ->
            val cx = i / 2 % (cols + 1); val cy = i / 2 / (cols + 1)
            val y = s.top + cy * tall / rows
            val give = REACH * (-y / 26f).coerceIn(.2f, 1f) * 2
            if (i % 2 == 0) s.left + cx * wide / cols + (World.hash(cx + s.bmp.width, cy, 71 + take) - .5f) * give
            else y + (World.hash(cx + s.bmp.width, cy, 81 + take) - .5f) * give
        }
    }

    companion object {
        const val TAKES = 3
        /** How far a line can stray, in world units. */
        const val REACH = 1.1f
        /** Takes a second. Slow enough to feel like breathing, not static. */
        const val PACE = 5.5f
    }
}

/** What a picture throws on the ground: solid at the foot, gone to loose strokes at the far end. */
class Cast(s: Sprite) {
    val res = s.res / 2
    val bmp: Bitmap

    init {
        val w = (s.w * res).toInt().coerceAtLeast(1); val h = (s.h * res).toInt().coerceAtLeast(1)
        val full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(full)
        c.drawBitmap(s.bmp, null, android.graphics.RectF(0f, 0f, w.toFloat(), h.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        c.scale(res, res); c.translate(-s.left, -s.top)
        val fade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = LinearGradient(0f, 0f, 0f, s.top, intArrayOf(0xF0000000.toInt(), 0xC8000000.toInt(), 0x50000000), floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(s.left, s.top, s.left + s.w, s.top + s.h, fade)
        // Lift strokes back out of it, more of them the further it falls.
        val r = Random(s.bmp.width * 31 + s.bmp.height)
        val gaps = Path()
        repeat((s.w * s.h / 95f).toInt()) {
            val far = r.nextFloat()
            if (r.nextFloat() > far * 1.15f) return@repeat
            gaps.stroke(s.left + r.nextFloat() * s.w, s.top * far, -.62f + (r.nextFloat() - .5f) * .2f, 14f + r.nextFloat() * 26f, .5f + far * 1.5f, r.nextFloat() * 2 - 1)
        }
        c.drawPath(gaps, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT); alpha = 225 })
        bmp = full.extractAlpha()
        full.recycle()
    }
}

/** Something standing up, for a flame to throw a shadow from. */
class Caster(val x: Float, val y: Float, val sprite: Sprite)

/** Long shadows, thrown away from every flame and never quite still. */
class Shadows {
    private val m = Matrix()
    private val v = FloatArray(9)
    private val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    fun draw(c: Canvas, lights: List<Light>, casters: List<Caster>, dark: Float, t: Float) {
        for ((n, l) in lights.withIndex()) {
            if (l.flame <= 0f) continue
            val steady = l.flame > 200f // the great lamp does not gutter
            // By day a fire still throws a little; at night it is all there is.
            val strong = maxOf(dark, if (l.warm && !steady) .2f else 0f)
            if (strong < .04f) continue
            val beat = floor(t * 9).toInt()
            val lx = l.x + if (steady) 0f else (World.hash(beat, n, 91) - .5f) * 7f
            val ly = l.y + if (steady) 0f else (World.hash(beat, n, 92) - .5f) * 7f
            val leap = if (steady) 1f else 1f + (World.hash(beat, n, 93) - .5f) * .13f
            for (k in casters) {
                val dx = k.x - lx; val dy = k.y - ly
                val d = hypot(dx, dy)
                // Nothing is lit from inside itself, the tower under the great lamp least of all.
                if (d < (if (steady) 75f else 27f) || d > l.r * 1.1f) continue
                val tall = -k.sprite.top
                val near = 1f - (d / (l.r * 1.1f)) * (d / (l.r * 1.1f))
                val len = minOf(.45f + d / (l.flame * 2f), 2f, l.r * 1.25f / tall) * leap
                p.color = Ink.LINE; p.alpha = (255 * .74f * strong * minOf(1f, near * 1.5f)).toInt()
                throwOne(c, k, dx / d, dy / d, len)
            }
        }
    }

    /** Tips the cut-out over backwards onto the ground, and turns it to face the light. */
    private fun throwOne(c: Canvas, k: Caster, ux: Float, uy: Float, len: Float) {
        val cast = k.sprite.cast; val s = k.sprite; val q = cast.res
        val a = -uy; val b = -ux * len; val e = ux * Scene.TILT; val f = -uy * len * Scene.TILT
        v[0] = a / q; v[1] = b / q; v[2] = k.x + a * s.left + b * s.top
        v[3] = e / q; v[4] = f / q; v[5] = k.y * Scene.TILT + e * s.left + f * s.top
        v[6] = 0f; v[7] = 0f; v[8] = 1f
        m.setValues(v)
        c.drawBitmap(cast.bmp, m, p)
    }
}

/**
 * Darkness, laid on with a pen. One tile holds every stroke, each at its own
 * strength: strong ones show in half light, faint ones only once it is truly
 * dark. A layer holds how dark each spot is; adding the tile to it and keeping
 * only what tips over the edge leaves crossed strokes that thicken as the light
 * goes. It is a layer and a colour filter, so it needs no shaders.
 */
class Hatching(scale: Float) {
    private val tile = Paint().apply {
        val px = (SIZE * scale).toInt()
        shader = BitmapShader(strokes(px), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply { setLocalMatrix(Matrix().apply { setScale(SIZE / px, SIZE / px) }) }
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD); isFilterBitmap = true
    }
    private val lit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(Color.BLACK, Color.BLACK, 0xD8000000.toInt(), 0x78000000, 0), floatArrayOf(0f, .4f, .62f, .84f, 1f), Shader.TileMode.CLAMP)
    }
    private val layer = Paint()
    private var tint = 0

    /** [deep] is how dark it is away from any light, 0 to 1. */
    fun draw(c: Canvas, left: Float, top: Float, w: Float, h: Float, deep: Float, ink: Int, lights: List<Light>, x: Float, y: Float, held: Boolean, t: Float) {
        if (ink != tint) {
            tint = ink
            layer.colorFilter = ColorMatrixColorFilter(floatArrayOf(
                0f, 0f, 0f, 0f, Color.red(ink).toFloat(), 0f, 0f, 0f, 0f, Color.green(ink).toFloat(), 0f, 0f, 0f, 0f, Color.blue(ink).toFloat(),
                0f, 0f, 0f, SHARP, (FULL - SHARP) * 255))
        }
        c.saveLayer(left, top, left + w, top + h, layer)
        // A touch over, so that far from any light the strokes close up and stop being busy.
        c.drawColor(Color.argb((deep * 1.04f * 255).toInt().coerceAtMost(255), 0, 0, 0))
        for ((n, l) in lights.withIndex()) {
            // The edge of the light breathes with the flame.
            val r = l.r * SPREAD * if (l.flame in 1f..200f) 1f + (World.noise(t * 2.6f, n * 7f, 95) - .5f) * .07f else 1f
            c.save(); c.translate(l.x, l.y * Scene.TILT); c.scale(r, r * Scene.TILT); c.drawCircle(0f, 0f, 1f, lit); c.restore()
        }
        if (held) { c.save(); c.translate(x, y * Scene.TILT - 58); c.scale(125f, 125f); c.drawCircle(0f, 0f, 1f, lit); c.restore() }
        c.drawRect(left, top, left + w, top + h, tile)
        c.restore()
    }

    private fun strokes(px: Int): Bitmap {
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.scale(px / SIZE, px / SIZE)
        val r = Random(4711)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }
        // Faintest first, so the bold strokes lie on top. Each set leans its own way.
        fun set(angle: Float, cell: Float, len: Float, w: Float, from: Float, to: Float) {
            val n = (SIZE / cell).toInt()
            val all = List(n * n) { it }.shuffled(r).mapIndexed { k, i -> Triple(i, k / (n * n - 1f), r.nextFloat()) }
            for ((i, k, q) in all) {
                val x = (i % n + r.nextFloat()) * SIZE / n; val y = (i / n + r.nextFloat()) * SIZE / n
                val turn = angle + (q - .5f) * .16f; val long = len * (.6f + r.nextFloat() * .8f); val fat = w * (.7f + r.nextFloat() * .6f); val bend = (r.nextFloat() - .5f) * 5f
                p.color = Color.argb((255 * (from + (to - from) * k)).toInt(), 0, 0, 0)
                // Anything over an edge is drawn again on the far side, so the tile has no seams.
                val over = long / 2 + 4
                for (ox in -1..1) for (oy in -1..1) if (x + ox * SIZE in -over..SIZE + over && y + oy * SIZE in -over..SIZE + over)
                    c.drawPath(Path().apply { stroke(x + ox * SIZE, y + oy * SIZE, turn, long, fat, bend) }, p)
            }
        }
        set(1.35f, 11f, 44f, 1.7f, .06f, .2f)
        set(-.12f, 12f, 50f, 1.6f, .2f, .36f)
        set(.62f, 14f, 58f, 1.5f, .36f, .54f)
        set(-.95f, 15f, 64f, 1.4f, .54f, .8f)
        return bmp
    }

    private companion object {
        const val SIZE = 380f
        /** How abruptly a stroke appears as its spot darkens. */
        const val SHARP = 6f
        /** Ink is never quite solid, so shapes can still be made out under it. */
        const val FULL = .92f
        /** The half light reaches a little past the safe ring, and starts well inside it. */
        const val SPREAD = 1.16f
    }
}
