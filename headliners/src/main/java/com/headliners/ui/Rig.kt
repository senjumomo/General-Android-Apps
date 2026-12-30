package com.headliners.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.util.LruCache
import com.headliners.game.Who
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** Part of a rendered picture, still packed, and where it goes: feet at 0,0, forward is right. */
class Layer(val raw: ByteArray, val from: Int, val size: Int, val box: RectF)
/** One rendered moment of a fighter. [front] is what passes in front of the face: a raised arm, a glove on a bucket handle. */
class Frame(val v: FloatArray, val body: Layer?, val front: Layer?)
class Reel(val frames: List<Frame>) {
    /** The frame that looks most like [v]. The one on screen keeps its place unless another is clearly better, so nothing flickers. */
    fun pick(v: FloatArray, was: Frame?): Frame {
        var best = frames[0]; var least = Float.MAX_VALUE; for (i in frames.indices) { val d = Pose.gap(frames[i].v, v); if (d < least) { least = d; best = frames[i] } }
        return if (was != null && was !== best && Pose.gap(was.v, v) < least * 1.12f + .4f) was else best
    }
}

/** Puts the three fighters on screen: bodies rendered ahead of time by tools/render.cpp, and their own heads from the photograph on top, untouched. */
class Rig(private val art: Art, private val glow: Glow, photographs: Boolean) {
    private val smooth = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val at = RectF()
    private val reels = ConcurrentHashMap<String, Reel>()
    private val work by lazy { Executors.newFixedThreadPool(2) { Thread(it, "reels").apply { isDaemon = true } } }
    private val heads = Who.entries.associateWith { w -> val n = w.name.lowercase(); (if (photographs) art.maybe("heads/$n") else null) ?: art["props/head_$n"] }
    private val real = photographs

    // ---- frames ----

    private fun name(w: Who, dress: Int) = "${w.name.lowercase()}$dress"
    private fun read(file: String): Reel {
        val b = ByteBuffer.wrap(art.bytes("fighters/$file.pak")); val n = b.int; val s = b.float; val raw = b.array()
fun layer(): Layer? { val l = b.float; val t = b.float; val size = b.int; if (size == 0) return null; val at = b.position(); b.position(at + size)
            // Width and height as WebP writes them at the start of a picture with transparency.
            fun side(i: Int) = 1 + (raw[at + i].toInt() and 255) + ((raw[at + i + 1].toInt() and 255) shl 8)
            return Layer(raw, at, size, RectF(l, -t, l + side(24) / s, -t + side(27) / s)) }
        return Reel(List(n) { val v = FloatArray(Pose.SIZE) { b.float }; Frame(v, layer(), layer()) })
    }

    /** Hundreds of frames would fill a phone's memory if they all lay open, so only those used lately do. */
    private val open = object : LruCache<Layer, Bitmap>(72 * 1024) { override fun sizeOf(key: Layer, value: Bitmap) = value.byteCount / 1024 }
    private val coming: MutableSet<Layer> = ConcurrentHashMap.newKeySet()
    private fun pic(l: Layer): Bitmap = open[l] ?: BitmapFactory.decodeByteArray(l.raw, l.from, l.size).also { open.put(l, it) }
    /** Opens a frame that is about to be wanted, away from the screen's own thread. */
    fun soon(f: Frame) { for (l in arrayOf(f.body, f.front)) if (l != null && open[l] == null && coming.add(l)) work.execute { try { pic(l) } finally { coming.remove(l) } } }
    fun ready(w: Who, dress: Int) = reels.containsKey(name(w, dress))
    /** Opens what a fight needs away from the screen's own thread, and lets go of the rest. */
    fun fetch(want: List<Pair<Who, Int>>) { val names = want.map { name(it.first, it.second) }; reels.keys.filter { !it.startsWith("still") && it !in names }.forEach { reels.remove(it) }; for (n in names) if (!reels.containsKey(n)) work.execute { reels.computeIfAbsent(n) { read(it) } } }
    fun reel(w: Who, dress: Int): Reel = reels.computeIfAbsent(name(w, dress)) { read(it) }
    /** The guard pose, large, for menus. */
    fun still(w: Who, dress: Int): Frame = reels.computeIfAbsent("still_" + name(w, dress)) { read(it) }.frames[0]

    // ---- drawing ----

    private fun lay(c: Canvas, l: Layer?, a: Int) { if (l != null) { smooth.alpha = a; c.drawBitmap(pic(l), null, l.box, smooth) } }

    private val sway = Matrix()
    private val nine = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

    /** @param pose where the body ought to be this instant. The nearest frame leans and rises the last little way there, feet staying put, which makes one frame flow into the next.
     *  The head only ever moves and tilts. @param drift how fast the body is moving, for cloth. @param prop whether the bucket and flag are in hand. */
    fun draw(c: Canvas, who: Who, f: Frame, dress: Int, clock: Float = 0f, drift: Float = 0f, alpha: Float = 1f, prop: Boolean = true, pose: FloatArray? = null) {
        val v = f.v; val a = (alpha * 255).toInt(); val lean = v[2] * PI.toFloat() / 180; val hx = v[0]; val hy = -v[1]
        fun tx(x: Float, up: Float) = hx + x * cos(lean) + up * sin(lean)
        fun ty(x: Float, up: Float) = hy + x * sin(lean) - up * cos(lean)
        val ease = pose != null && v[1] > 60f && abs(v[14]) < 6f && abs(pose[14]) < 6f; var over = 0f; var up = 1f; var headLean = v[2] * .45f + v[3] * .8f
        if (ease) { val top = v[1] + 100f; over = (((pose!![0] - v[0]) + (pose[2] - v[2]) * 1.75f) / top).coerceIn(-.09f, .09f); up = 1 + ((pose[1] - v[1]) / v[1]).coerceIn(-.07f, .07f); headLean = pose[2] * .45f + pose[3] * .8f }
        c.save(); if (ease) { nine[1] = -over; nine[4] = up; sway.setValues(nine); c.concat(sway) }
        c.save(); c.rotate(v[14], hx, hy)
        if (who == Who.FLAG && prop) { val x = tx(-13f, 90f); val y = ty(-13f, 90f); ribbon(c, x, y, x - 50 - abs(drift) * 5f, y + 46 - abs(drift) * 5f + sin(clock * 3.4f) * 5, 25f, clock, .8f, alpha) }
        c.restore()
        lay(c, f.body, a); c.restore()
        c.save(); c.rotate(v[14], hx, hy)
        val nx = tx(6f, 102f); val ny = ty(6f, 102f); c.translate(nx - over * ny, ny * up); c.rotate(headLean); c.translate(3f, -31f); head(c, who, a)
        c.restore()
        if (who == Who.RED && prop && abs(v[14]) < 30f) { // He lets go of it on the way down.
            c.save(); val h = grip(f); c.translate(h[0] - over * h[1], h[1] * up); bucket(c, 0f, -4f, 1f, dress, (-drift * 2.4f + sin(clock * 3.1f) * 2.4f).coerceIn(-70f, 70f), a); c.restore() }
        c.save(); if (ease) c.concat(sway); lay(c, f.front, a); c.restore()
    }

    /** Where the near hand really is: arms are only so long. */
    fun grip(f: Frame): FloatArray {
        val v = f.v; val s = -35f * cos(v[Pose.TURN] * PI.toFloat() / 180); val a = v[2] * PI.toFloat() / 180; val q = v[14] * PI.toFloat() / 180
        val sx = s * cos(a) + 76 * sin(a); val sy = s * sin(a) - 76 * cos(a); val x = 80 * sin(a) + v[4]; val y = -80 * cos(a) - v[5]
        val l = hypot(x - sx, y - sy); val k = if (l > 103f) 103f / l else 1f; val hx = sx + (x - sx) * k; val hy = sy + (y - sy) * k
        val dx = hx - sx; val dy = hy - sy; val d = maxOf(1f, hypot(dx, dy)); val out = sqrt(maxOf(0f, 52f * 52f - d * d / 4)); val ex = sx + dx / 2 - dy / d * out; val ey = sy + dy / 2 + dx / d * out
        val gx = hx + (hx - ex) / 52f * 8f; val gy = hy + (hy - ey) / 52f * 8f
        return floatArrayOf(v[0] + gx * cos(q) - gy * sin(q), -v[1] + gx * sin(q) + gy * cos(q))
    }

    private val tall = mapOf(Who.FLAG to 71f, Who.BASS to 73f, Who.RED to 69f)
    /** A head, middle at 0,0. */
    fun head(c: Canvas, who: Who, a: Int = 255) { val p = heads.getValue(who); val h = tall.getValue(who) * if (real) 1f else 1.04f; val w = h * p.width / p.height; at.set(-w / 2, -h / 2, w / 2, h / 2); smooth.alpha = a; c.drawBitmap(p, null, at, smooth) }

    /** Hangs from x,y. */
    fun bucket(c: Canvas, x: Float, y: Float, z: Float, dress: Int, swing: Float, a: Int = 255) { val p = art["props/bucket$dress"]; c.save(); c.translate(x, y); c.rotate(swing); at.set(-p.width / 12f * z, 0f, p.width / 12f * z, p.height / 6f * z); smooth.alpha = a; c.drawBitmap(p, null, at, smooth); c.restore() }

    /** One of the rendered props, [w] units wide, middle at x,y. */
    fun prop(c: Canvas, name: String, x: Float, y: Float, w: Float, turn: Float = 0f, flip: Boolean = false) { val p = art["props/$name"]; val h = w * p.height / p.width; c.save(); c.translate(x, y); if (turn != 0f) c.rotate(turn); if (flip) c.scale(-1f, 1f); at.set(-w / 2, -h / 2, w / 2, h / 2); smooth.alpha = 255; c.drawBitmap(p, null, at, smooth); c.restore() }

    private val long = 16
    private val verts = FloatArray((long + 1) * 3 * 2)
    private val lights = IntArray((long + 1) * 3)
    /** The flag as cloth, from the end that is held to the end that flies. */
    fun ribbon(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, wide: Float, clock: Float, wild: Float = 1f, alpha: Float = 1f) {
        val d = maxOf(1f, hypot(x1 - x0, y1 - y0)); val nx = -(y1 - y0) / d; val ny = (x1 - x0) / d; val side = if (ny >= 0) 1f else -1f; val pic = art["fx/cloth"]
        for (r in 0..2) for (i in 0..long) { val t = i / long.toFloat(); val wave = t * 8.5f - clock * 8f + r * .55f; val o = (r - 1) * side * wide * (.14f + .42f * (1 - (1 - minOf(1f, t * 2.6f)).let { q -> q * q })) * (1 - .12f * (1 + sin(wave * .7f + 1)) * t)
            val push = sin(wave) * d * .062f * minOf(1f, t * 1.6f) * wild + o; val n = r * (long + 1) + i
            verts[n * 2] = x0 + (x1 - x0) * t + nx * push + cos(wave) * 2f * t; verts[n * 2 + 1] = y0 + (y1 - y0) * t + ny * push
            val l = (.68f + .32f * cos(wave + .5f) - (if (i == 0) .3f else 0f)).coerceIn(.2f, 1f); val g = (l * 255).toInt(); lights[n] = (0xFF shl 24) or (g shl 16) or (g shl 8) or g }
        smooth.alpha = (alpha * 255).toInt(); c.drawBitmapMesh(pic, long, 2, verts, 0, lights, 0, smooth); smooth.alpha = 255
    }
}
