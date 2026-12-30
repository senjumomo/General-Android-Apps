package com.headliners.ui

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.abs

/** Pictures out of the app's assets, each opened once. */
class Art(private val assets: AssetManager) {
    private val made = HashMap<String, Bitmap>()
    operator fun get(name: String): Bitmap = made.getOrPut(name) { assets.open("$name.webp").use { BitmapFactory.decodeStream(it) } }
    fun maybe(name: String): Bitmap? = try { get(name) } catch (_: java.io.IOException) { null }
    /** Forgets everything under [folder]. */
    fun drop(folder: String) { made.keys.removeAll { it.startsWith(folder) } }
    fun bytes(name: String): ByteArray = assets.open(name).use { it.readBytes() }
}

/** Light, smoke and shade: white pictures tinted and laid over the scene, added to it when they are light. */
class Glow(private val art: Art) {
    private val light = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val plain = Paint(Paint.FILTER_BITMAP_FLAG)
    private val tints = HashMap<Int, PorterDuffColorFilter>()
    private val at = RectF()
    private val soft = round(floatArrayOf(0f, .16f, .34f, .6f, 1f), floatArrayOf(1f, .72f, .36f, .1f, 0f))
    private val full by lazy { round(floatArrayOf(0f, .78f, .9f, 1f), floatArrayOf(1f, .96f, .5f, 0f)) }
    private val band = Bitmap.createBitmap(4, 64, Bitmap.Config.ARGB_8888).also { for (y in 0 until 64) { val d = (y - 31.5f) / 31.5f; val a = (1 - d * d).let { k -> k * k }; for (x in 0 until 4) it.setPixel(x, y, fade(-1, a)) } }

    private val jet = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).also { for (y in 0 until 64) { val d = (y - 31.5f) / 31.5f; val a = (1 - d * d).let { k -> k * k }; for (x in 0 until 64) { val e = minOf(1f, x / 7f); it.setPixel(x, y, fade(-1, a * e * e * (3 - 2 * e))) } } }

    private fun round(stops: FloatArray, alphas: FloatArray) = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).also { val p = Paint(Paint.DITHER_FLAG); p.shader = RadialGradient(96f, 96f, 96f, IntArray(stops.size) { i -> fade(-1, alphas[i]) }, stops, Shader.TileMode.CLAMP); Canvas(it).drawRect(0f, 0f, 192f, 192f, p) }
    private fun paint(col: Int, a: Float, add: Boolean) = (if (add) light else plain).also { it.colorFilter = tints.getOrPut(col) { if (tints.size > 60) tints.clear(); PorterDuffColorFilter(col or (0xFF shl 24), PorterDuff.Mode.SRC_IN) }; it.alpha = (a.coerceIn(0f, 1f) * 255).toInt() }

    /** A soft round light. */
    fun draw(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, col: Int, a: Float) { if (a <= .01f) return; at.set(x - rx, y - ry, x + rx, y + ry); c.drawBitmap(soft, null, at, paint(col, a, true)) }
    /** A round light with a nearly hard edge. */
    fun disc(c: Canvas, x: Float, y: Float, r: Float, col: Int, a: Float, add: Boolean = false) { if (a <= .01f) return; at.set(x - r, y - r, x + r, y + r); c.drawBitmap(full, null, at, paint(col, a, add)) }
    /** A soft round shadow. */
    fun dark(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, a: Float) { if (a <= .01f) return; at.set(x - rx, y - ry, x + rx, y + ry); c.drawBitmap(soft, null, at, paint(0xFF05060B.toInt(), a, false)) }
    /** A soft-edged stripe of light lying flat. */
    fun bar(c: Canvas, l: Float, t: Float, r: Float, b: Float, col: Int, a: Float, add: Boolean = true) { if (a <= .01f || r <= l) return; at.set(l, t, r, b); c.drawBitmap(band, null, at, paint(col, a, add)) }

    /** The same, pouring out of x towards [far], with no hard edge where it starts. */
    fun pour(c: Canvas, x: Float, far: Float, y: Float, h: Float, col: Int, a: Float) { val d = abs(far - x); c.save(); c.translate(x, y); if (far < x) c.scale(-1f, 1f); at.set(0f, -h, d, h); c.drawBitmap(jet, null, at, paint(col, a, true)); c.restore() }

    /** One of the pictures in assets/fx. */
    fun pic(c: Canvas, name: String, x: Float, y: Float, rx: Float, ry: Float, col: Int, a: Float, turn: Float = 0f, add: Boolean = true) {
        if (a <= .01f) return
        at.set(-rx, -ry, rx, ry); c.save(); c.translate(x, y); if (turn != 0f) c.rotate(turn); c.drawBitmap(art["fx/$name"], null, at, paint(col, a, add)); c.restore()
    }
    /** A streak of light from its hot end at x,y back along dx,dy. */
    fun streak(c: Canvas, x: Float, y: Float, dx: Float, dy: Float, wide: Float, col: Int, a: Float) {
        val d = kotlin.math.hypot(dx, dy); if (a <= .01f || d < 1f) return
        c.save(); c.translate(x, y); c.rotate((kotlin.math.atan2(-dy, -dx) * 180 / Math.PI).toFloat()); at.set(-d, -wide, 0f, wide); c.drawBitmap(art["fx/streak"], null, at, paint(col, a, true)); c.restore()
    }
}
