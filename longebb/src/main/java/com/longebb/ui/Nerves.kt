package com.longebb.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import com.longebb.game.World
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/**
 * A page that will not lie flat. It twists slowly about whoever is losing their
 * nerve and sways the further out you look; close by, where it matters, it holds.
 * All in page units: x as in the world, y already tilted.
 */
class Bend {
    var ox = 0f; private set
    var oy = 0f; private set
    /** How far something standing there leans, in degrees. */
    var lean = 0f; private set
    private var k = 0f; private var x0 = 0f; private var y0 = 0f; private var t = 0f
    val on get() = k > .01f

    fun set(dread: Float, x: Float, y: Float, t: Float) { k = dread; x0 = x; y0 = y; this.t = t }

    fun at(x: Float, y: Float) {
        if (!on) { ox = 0f; oy = 0f; lean = 0f; return }
        val dx = x - x0; val dy = y - y0
        val far = ((hypot(dx, dy) - 60f) / 460f).coerceIn(0f, 1.5f)
        val turn = k * .085f * sin(t * .55f) * far
        ox = -dy * turn + k * 15f * far * sin(dy * .0105f + t * .85f)
        oy = dx * turn + k * 10f * far * sin(dx * .0085f - t * .65f)
        lean = turn * 57.3f + k * 6f * far.coerceAtMost(1f) * cos(dy * .0105f + t * .85f)
    }

    /** Where on the flat page a bent point came from. */
    fun undo(x: Float, y: Float): Pair<Float, Float> {
        var u = x; var v = y
        repeat(6) { at(u, v); u = x - ox; v = y - oy }
        return u to v
    }
}

/** Ink soaking in from the edges of the page, further the worse things get. */
class Bleed {
    private val drift = Matrix()
    private val fibres = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        shader = BitmapShader(paper(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(0f, 0f, 1f, intArrayOf(0, 0, 0x90000000.toInt(), 0xFF000000.toInt()), floatArrayOf(0f, .46f, .76f, 1f), Shader.TileMode.CLAMP) }
    // Damp paper takes the ink abruptly: a spot is dry, and then it isn't.
    private val soak = Paint().apply { colorFilter = ColorMatrixColorFilter(floatArrayOf(0f, 0f, 0f, 0f, 13f, 0f, 0f, 0f, 0f, 9f, 0f, 0f, 0f, 0f, 15f, 0f, 0f, 0f, 9f, (.95f - 9f) * 255)) }

    fun draw(c: Canvas, vw: Float, vh: Float, dread: Float, t: Float) {
        val beat = t * 1.15f % 1f // it comes in with a pulse
        val throb = if (beat < .3f) sin(beat / .3f * 3.14f) * .022f * dread else 0f
        val open = 1.34f - dread * .44f - throb
        c.saveLayer(0f, 0f, vw, vh, soak)
        c.save(); c.translate(vw / 2, vh / 2); c.scale(vw * .62f * open, vh * .72f * open); c.drawRect(-3f, -3f, 3f, 3f, edge); c.restore()
        drift.setScale(2.3f, 2.3f); drift.postTranslate(sin(t * .13f) * 16f, t * 1.4f)
        fibres.shader.setLocalMatrix(drift)
        c.drawRect(0f, 0f, vw, vh, fibres)
        c.restore()
    }

    /** Blots within blots, with long fibres that carry ink ahead of the rest. */
    private fun paper(): Bitmap {
        val n = 256
        fun noise(x: Float, y: Float, wx: Int, wy: Int, s: Int): Float {
            val xi = floor(x).toInt(); val yi = floor(y).toInt()
            fun ease(q: Float) = q * q * (3 - 2 * q)
            fun h(a: Int, b: Int) = World.hash(Math.floorMod(a, wx), Math.floorMod(b, wy), s)
            val u = ease(x - xi); val v = ease(y - yi)
            return (h(xi, yi) * (1 - u) + h(xi + 1, yi) * u) * (1 - v) + (h(xi, yi + 1) * (1 - u) + h(xi + 1, yi + 1) * u) * v
        }
        val px = IntArray(n * n) { i ->
            val x = i % n / n.toFloat(); val y = i / n / n.toFloat()
            val blot = noise(x * 5, y * 5, 5, 5, 51) * .5f + noise(x * 13, y * 13, 13, 13, 52) * .28f + noise(x * 34, y * 34, 34, 34, 53) * .22f
            val fibre = 1 - abs(noise(x * 9, y * 9, 9, 9, 54) * 2 - 1) // bright along the creases of the noise
            Color.argb((255 * (.62f * blot + .34f * fibre * fibre * fibre * fibre)).toInt().coerceIn(0, 250), 0, 0, 0)
        }
        return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }
}
