package com.headliners.ui

import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import com.headliners.game.Fight
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** [gloss]: how much the floor mirrors. */
enum class Place(val title: String, val gloss: Float) { MAIN("Main Stage", .2f), SUNSET("Sunset Field", 0f), LATE("After Hours", .26f) }

/** What stands behind the fighters. The scenery and crowds are painted ahead of time by tools/stages.py; light, haze and people move. */
class Arena(val place: Place, private val pen: Pen, private val glow: Glow, private val art: Art) {
    private val n = place.name.lowercase()
    private val back = art["stages/$n"]
    private val rows = List(3) { art["stages/${n}_crowd$it"] }
    private val soft = Paint(Paint.FILTER_BITMAP_FLAG)
    private val tile = art["stages/${n}_floor"].also { it.setHasMipMap(true) }
    private val shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    private val ground = Paint(Paint.FILTER_BITMAP_FLAG).apply { this.shader = this@Arena.shader }
    private val dusk = Paint().apply { this.shader = LinearGradient(0f, EDGE, 0f, HIGH + 60, intArrayOf(fade(DEEP, .8f), fade(DEEP, .12f), fade(DEEP, 0f), fade(DEEP, .62f)), floatArrayOf(0f, .12f, .4f, 1f), Shader.TileMode.CLAMP) }
    private val lip = Paint().apply { this.shader = LinearGradient(0f, EDGE - 54, 0f, EDGE + 1, fade(DEEP, 0f), fade(DEEP, .62f), Shader.TileMode.CLAMP) }
    private val lights = when (place) { Place.MAIN -> intArrayOf(0xFFDCE8FF.toInt(), 0xFF8FB2FF.toInt()); Place.SUNSET -> intArrayOf(0xFFFFC46E.toInt(), 0xFFFF8A5E.toInt()); Place.LATE -> intArrayOf(0xFF46D8D0.toInt(), 0xFFFF4F92.toInt()) }
    private val mist = when (place) { Place.MAIN -> 0xFF9FB6E6.toInt(); Place.SUNSET -> 0xFFFFA566.toInt(); Place.LATE -> 0xFF8A62D8.toInt() }
    private val from = FloatArray(8)
    private val to = FloatArray(8)
    private val lens = Matrix()
    private val at = RectF()

    /** @param cam where the camera is looking, in fight units. @param near how large a fight unit is where the fighters stand. @param hype 0 to 1: how loud the crowd is. */
    fun draw(c: Canvas, cam: Float, view: Float, clock: Float, hype: Float, near: Float = 1f) {
        val off = cam - Fight.WIDE / 2; val beat = clock * 2.1f; val l = -view / 2 - 24; val r = view / 2 + 24; val wide = back.width
        c.save(); c.translate(-wide / 2f - off * .32f, 0f); at.set(0f, -24f, wide.toFloat(), back.height.toFloat()); c.drawBitmap(back, null, at, soft)
        if (place == Place.SUNSET) { c.save(); c.rotate(clock * 5f, 1830f, 330f); at.set(1640f, 140f, 2020f, 520f); c.drawBitmap(art["stages/wheel"], null, at, soft); c.restore() }
        if (place == Place.LATE) bulbs(c, clock)
        c.restore()
        fog(c, l, r, 300f, 330f, clock * 13f + off * .4f, .2f)
        for (i in 0..5) { // Slow sweeps rather than strobes.
            val x = (i - 2.5f) * 330f - off * .4f; val turn = sin(clock * .55f + i * 1.9f) * 26f + (i - 2.5f) * -5f; val a = (.3f + .22f * sin(clock * 1.3f + i * 2.2f)) * (if (place == Place.SUNSET) .5f else .7f) * (.7f + hype * .5f)
            c.save(); c.translate(x, -30f); c.rotate(turn); glow.pic(c, "beam", 0f, 350f, 215f, 350f, lights[i % 2], a); c.restore()
        }
        for (i in 0..2) { val hop = abs(sin((beat + i * .33f) * PI.toFloat())) * (3f + hype * 12f); val y = FLOOR - 194f + i * 15 - hop + 8; val w = 1400f; var x = -off * (.5f + i * .1f) - 2100f
            while (x > l - w) x -= w; while (x < r) { if (x > l - w) c.drawBitmap(rows[i], x, y, soft); x += w }
            if (i < 2) fog(c, l, r, 430f + i * 30, 150f, clock * (18f + i * 9) - off * .5f + i * 400, .16f) }
        c.drawRect(l, EDGE - 54, r, EDGE + 1, lip)
        floor(c, cam, near, l, r)
        c.drawRect(l, EDGE, r, HIGH + 80, dusk)
        glow.bar(c, l, EDGE - 5, r, EDGE + 7, mist, .34f)
        for (i in 0..3) { val x = (i - 1.5f) * 430 - off * .9f % 430; glow.draw(c, x, FLOOR + 34, 330f, 62f, lights[i % 2], .24f + .1f * sin(clock * 1.3f + i)) }
        fog(c, l, r, 512f, 120f, clock * 26f - off * .85f, .2f)
    }

    private fun fog(c: Canvas, l: Float, r: Float, t: Float, h: Float, shift: Float, a: Float) { val w = h * 4.4f; var x = l - w / 2 - ((shift % w) + w) % w; while (x < r) { glow.pic(c, "haze", x + w / 2, t + h / 2, w / 2, h / 2, mist, a); x += w / 2 } }

    /** The ground, in the same perspective whatever the camera does: at the fighters' feet it moves exactly as they do. */
    private fun floor(c: Canvas, cam: Float, near: Float, l: Float, r: Float) {
        val feet = FLOOR + 34 * near; val sky = 455f; val high = (feet - sky) / near; val k = tile.width / 560f; val a = 1200f; var n = 0; val shift = cam % 560f
        for (y in floatArrayOf(EDGE, HIGH + 80)) { val s = (y - sky) / (feet - sky) * near; val z = 820f * high / (y - sky)
            for (e in (if (n == 0) floatArrayOf(-a, a) else floatArrayOf(a, -a))) { from[n] = (e + shift) * k; from[n + 1] = -z * k; to[n] = e * s; to[n + 1] = y; n += 2 } }
        lens.setPolyToPoly(from, 0, to, 0, 4); shader.setLocalMatrix(lens); ground.shader = shader; c.drawRect(l, EDGE, r, HIGH + 80, ground)
    }

    private fun bulbs(c: Canvas, clock: Float) {
        for (s in 0..5) { val x0 = s * 400f - 50; var px = x0; var py = 292f
            for (i in 0..14) { val t = i / 14f; val x = x0 + t * 400; val y = 292 + sin(t * PI.toFloat()) * 60; pen.stroke(c, px, py, x, y, 0xFF07070F.toInt(), 1.6f); px = x; py = y
                if (i in 1..13) { val a = .62f + .2f * sin(clock * 2 + i + s * 2f); glow.draw(c, x, y + 8, 34f, 34f, 0xFFFFB04A.toInt(), a); glow.draw(c, x, y + 7, 8f, 8f, 0xFFFFF2D0.toInt(), 1f) } } }
    }

    companion object { const val FLOOR = 604f; const val HIGH = 720f; private const val EDGE = FLOOR - 36; private const val DEEP = 0xFF05060C.toInt() }
}
