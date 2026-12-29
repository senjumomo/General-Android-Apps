package com.longebb.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import com.longebb.game.Light
import com.longebb.game.World
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** Everything that lies on the ground, seen through moving water and a mind that will not hold still. */
class Ripples(private val bend: Bend) {
    private val at = FloatArray((ACROSS + 1) * (DOWN + 1) * 2)
    private var lights: List<Light> = emptyList()
    private var tide = 0f
    private var t = 0f

    fun set(tide: Float, lights: List<Light>, t: Float) { this.tide = tide; this.lights = lights; this.t = t }

    /** How much water stands over a spot. Light holds it back. */
    fun depth(x: Float, y: Float): Float {
        var k = tide
        if (k > .01f) for (l in lights) k = minOf(k, tide * ((hypot(x - l.x, y / Scene.TILT - l.y) / l.r - .84f) * 4f).coerceIn(0f, 1f))
        return k
    }

    /** Lays a flat drawing down, warped. Give [l] and [r] swapped to mirror it. False when there is nothing to warp. */
    fun lay(c: Canvas, b: Bitmap, l: Float, top: Float, r: Float, bottom: Float, p: Paint): Boolean {
        val deep = depth((l + r) / 2, (top + bottom) / 2) * SWELL
        if (deep < .05f && !bend.on) return false
        var i = 0
        for (row in 0..DOWN) for (col in 0..ACROSS) {
            val x = l + (r - l) * col / ACROSS; val y = top + (bottom - top) * row / DOWN
            bend.at(x, y)
            at[i++] = x + bend.ox + deep * sin(y * .058f + t * 1.7f + x * .013f)
            at[i++] = y + bend.oy + deep * .55f * sin(x * .043f - t * 1.25f + y * .02f)
        }
        c.drawBitmapMesh(b, ACROSS, DOWN, at, 0, null, 0, p)
        return true
    }

    private companion object { const val ACROSS = 6; const val DOWN = 5; const val SWELL = 4.2f }
}

/** A net of light on the water, and the foam that curls where it breaks. */
class Water(scale: Float) {
    private val slide = Matrix()
    private val net = Paint(Paint.FILTER_BITMAP_FLAG).apply { shader = BitmapShader(web(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }
    private val froth = Paint(Paint.ANTI_ALIAS_FLAG)
    private val curls = Sketchbook(scale)
    private val path = Path()

    /** Two nets crossing each other, brightest while the water is still thin. */
    fun shimmer(c: Canvas, left: Float, top: Float, w: Float, h: Float, tide: Float, clear: Boolean, t: Float) {
        val k = if (clear) tide * .8f else 4 * tide * (1 - tide) * .8f + tide * .13f
        for (n in 0..1) {
            slide.setScale(if (n == 0) 1.7f else 1.25f, if (n == 0) 1.15f else .85f)
            slide.postTranslate((if (n == 0) t * 9f else -t * 7f) + sin(t * .6f + n) * 9f, t * (if (n == 0) 4f else 6f) + sin(t * .8f + n * 2) * 6f)
            net.shader.setLocalMatrix(slide)
            net.alpha = (k * if (n == 0) 86 else 58).toInt()
            c.drawRect(left, top, left + w, top + h, net)
        }
    }

    private fun Pen.curl(v: Int) {
        val pale = 0xFFC3CDB8.toInt(); key = pale
        val turns = 1.25f + v * .22f; val n = 16
        var px = -17f; var py = 5f
        scratch(-30f, 7f, -14f, 4.5f, 1f, pale)
        for (i in 1..n) { // up, over, and in on itself
            val a = -2.7f + i / n.toFloat() * turns * World.TAU; val q = 11f * (1 - i / (n * 1.12f))
            val x = -4f + cos(a) * q * 1.25f; val y = -2f + sin(a) * q
            if (i > 1) scratch(px, py, x, y, 1.7f * (1 - i / (n * 1.5f)), pale)
            px = x; py = y
        }
        for (i in 0..2) dot(pale, 8f + i * 4.5f + j(2f), -7f + i * 3f + j(2f), 1.1f - i * .2f)
        scratch(4f, 8f, 22f, 6f + j(2f), .9f, pale)
    }

    /** The edge of the water: a broken crest that laps in and out, a thinner wash sliding up the sand, and curls riding along it. */
    fun foam(c: Canvas, lights: List<Light>, tide: Float, t: Float) {
        for ((n, l) in lights.withIndex()) {
            fun reach(a: Float, slow: Float) = 1 + .035f * sin(a * 3 + t * .9f + n * 2) + .022f * sin(a * 7 - t * 1.4f) + .03f * (World.noise(cos(a) * 3 + 9 + t * slow, sin(a) * 3 + 9, 96 + n % 7) - .5f)
            fun dry(x: Float, y: Float) = lights.any { it !== l && hypot(x - it.x, y - it.y) < it.r * .9f }
            // Three lines of torn strokes: the crest, a second pass over it, and the wash running ahead.
            for (pass in 0..2) {
                val lap = (t * .3f + n * .37f) % 1f
                val size = when (pass) { 0 -> .955f; 1 -> .985f; else -> .94f - .15f * lap }
                val fade = when (pass) { 0 -> 1f; 1 -> .6f; else -> sin(lap * 3.14f) * .7f }
                val many = (l.r / when (pass) { 0 -> 7f; 1 -> 9f; else -> 12f }).toInt().coerceIn(12, 44)
                path.rewind()
                for (i in 0 until many) {
                    // Each stroke swells and thins to nothing in its own time.
                    val life = World.noise(i * 1.7f + pass * 31, t * .55f + pass, 97 + n % 5)
                    val fat = (life - .27f) * (if (pass == 0) 6.4f else 3.4f)
                    if (fat < .25f) continue
                    val from = (i + World.hash(i, pass, 100 + n % 7) * .7f) * World.TAU / many + t * .02f * if (n % 2 == 0) 1 else -1
                    val span = World.TAU / many * (.55f + life * .75f)
                    fun x(a: Float, q: Float) = l.x + cos(a) * q
                    fun y(a: Float, q: Float) = (l.y + sin(a) * q) * Scene.TILT
                    val mid = from + span * .45f; val end = from + span
                    val q0 = l.r * size * reach(from, .25f); val q1 = l.r * size * reach(mid, .25f); val q2 = l.r * size * reach(end, .25f)
                    if (dry(l.x + cos(mid) * q1, l.y + sin(mid) * q1)) continue
                    val bow = 1 / cos(span * .45f)
                    path.moveTo(x(from, q0), y(from, q0)); path.quadTo(x(mid, q1 * bow + fat), y(mid, q1 * bow + fat), x(end, q2), y(end, q2))
                    path.quadTo(x(mid, q1 * bow - fat), y(mid, q1 * bow - fat), x(from, q0), y(from, q0)); path.close()
                }
                froth.color = Color.argb((tide * fade * 225).toInt(), 190, 203, 185)
                c.drawPath(path, froth)
            }
            // Curls drift round the edge, rolling over as they go.
            val many = (l.r / 17).toInt().coerceIn(5, 20)
            for (i in 0 until many) {
                val a = ((i + World.hash(i, n, 98) * .6f) / many * World.TAU + t * .035f * if (n % 2 == 0) 1 else -1) % World.TAU
                val life = (t * .22f + World.hash(i, n, 99)) % 1f
                val q = l.r * .96f * reach(a, .25f)
                val x = l.x + cos(a) * q; val y = l.y + sin(a) * q
                if (dry(x, y)) continue
                val swell = sin(life * 3.14f)
                val s = curls.get("curl${i % 3}", -32f, -18f, 26f, 14f, stained = false) { curl(i % 3) }
                c.save(); c.translate(x, y * Scene.TILT)
                c.rotate(Math.toDegrees(kotlin.math.atan2(cos(a) * Scene.TILT, -sin(a)).toDouble()).toFloat() + (life - .5f) * 24)
                val z = .5f + .55f * swell; c.scale(z, -z)
                spray.alpha = (tide * swell * 245).toInt()
                c.drawBitmap(s.bmp, null, android.graphics.RectF(s.left, s.top, s.left + s.bmp.width / s.res, s.top + s.bmp.height / s.res), spray)
                c.restore()
            }
        }
    }
    private val spray = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** Crooked cells whose walls are the bright lines. It tiles. */
    private fun web(): Bitmap {
        val n = 256; val g = 6
        val px = IntArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            val u = x * g / n.toFloat() + (sin(y * World.TAU / n * 2) + sin(y * World.TAU / n * 5)) * .1f; val v = y * g / n.toFloat() + (sin(x * World.TAU / n * 3) + sin(x * World.TAU / n * 5)) * .1f
            val cx = kotlin.math.floor(u).toInt(); val cy = kotlin.math.floor(v).toInt()
            var a = 9f; var b = 9f
            for (j in -1..1) for (i in -1..1) {
                val qx = Math.floorMod(cx + i, g); val qy = Math.floorMod(cy + j, g)
                val dx = cx + i + World.hash(qx, qy, 71) - u; val dy = cy + j + World.hash(qx, qy, 72) - v
                val d = sqrt(dx * dx + dy * dy)
                if (d < a) { b = a; a = d } else if (d < b) b = d
            }
            val wall = .035f + .055f * World.hash(x / 9, y / 9, 73)
            val k = ((wall - abs(b - a)) / wall).coerceIn(0f, 1f)
            px[y * n + x] = Color.argb((k * 235).toInt(), 178, 193, 174)
        }
        return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }
}
