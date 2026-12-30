package com.headliners.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.LruCache
import com.headliners.game.Who
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Part of a rendered picture, still packed, and where it goes: feet at 0,0, forward is right. */
class Layer(val raw: ByteArray, val from: Int, val size: Int, val box: RectF)
/** One rendered moment of a fighter. [v]: where his head is, forward and up, and how far it leans; then the near hand and the far one.
 *  [front] is what passes in front of the face: a raised arm, a shoulder, a shin. */
class Frame(val v: FloatArray, val body: Layer?, val front: Layer?)

/** How large a head is on its own body, next to [Rig.head]. */
private const val LIFE = .755f

/** Puts the three fighters on screen: bodies filmed ahead of time by tools/film, and their own heads from the photograph on top, untouched. */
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
        val b = ByteBuffer.wrap(art.bytes("fighters/$file.pak")); val s = b.float; val raw = b.array()
        fun layer(): Layer? { val l = b.float; val t = b.float; val size = b.int; if (size == 0) return null; val at = b.position(); b.position(at + size)
            // Width and height as WebP writes them at the start of a picture with transparency.
            fun side(i: Int) = 1 + (raw[at + i].toInt() and 255) + ((raw[at + i + 1].toInt() and 255) shl 8)
            return Layer(raw, at, size, RectF(l, -t, l + side(24) / s, -t + side(27) / s)) }
        return Reel(List(b.int) { val name = String(ByteArray(b.get().toInt()) { b.get() }); val cycle = b.float; val at = ShortArray(b.short.toInt()) { b.short }
            Clip(name, at, cycle, List(b.short.toInt()) { Frame(FloatArray(7) { b.float }, layer(), layer()) }) }.associateBy { it.name })
    }

    /** A thousand frames would fill a phone's memory if they all lay open, so only those used lately do. */
    private val open = object : LruCache<Layer, Bitmap>(150 * 1024) { override fun sizeOf(key: Layer, value: Bitmap) = value.byteCount / 1024 }
    private val coming: MutableSet<Layer> = ConcurrentHashMap.newKeySet()
    private fun pic(l: Layer): Bitmap = open[l] ?: BitmapFactory.decodeByteArray(l.raw, l.from, l.size).also { open.put(l, it) }
    /** Opens a frame that is about to be wanted, away from the screen's own thread. */
    fun soon(f: Frame) { for (l in arrayOf(f.body, f.front)) if (l != null && open[l] == null && coming.add(l)) work.execute { try { pic(l) } finally { coming.remove(l) } } }
    fun ready(w: Who, dress: Int) = reels.containsKey(name(w, dress))
    /** Opens what a fight needs away from the screen's own thread, and lets go of the rest. */
    fun fetch(want: List<Pair<Who, Int>>) { val names = want.map { name(it.first, it.second) }; reels.keys.filter { !it.startsWith("still") && it !in names }.forEach { reels.remove(it) }; for (n in names) if (!reels.containsKey(n)) work.execute { reels.computeIfAbsent(n) { read(it) } } }
    fun reel(w: Who, dress: Int): Reel = reels.computeIfAbsent(name(w, dress)) { read(it) }
    /** His stance, large, for menus. */
    fun still(w: Who, dress: Int): Frame = reels.computeIfAbsent("still_" + name(w, dress)) { read(it) }["idle"].frame(0)

    // ---- drawing ----

    private fun lay(c: Canvas, l: Layer?, a: Int) { if (l != null) { smooth.alpha = a; c.drawBitmap(pic(l), null, l.box, smooth) } }

    /** The head only ever moves and tilts. @param drift how fast the body is moving, for the bucket. @param prop whether the bucket is in hand. */
    fun draw(c: Canvas, who: Who, f: Frame, dress: Int, clock: Float = 0f, drift: Float = 0f, alpha: Float = 1f, prop: Boolean = true, face: Boolean = true, gold: Boolean = false) {
        val v = f.v; val a = (alpha * 255).toInt(); lay(c, f.body, a)
        if (face) {
            c.save(); c.translate(v[0], -v[1]); c.rotate(v[2]); c.scale(LIFE, LIFE); head(c, who, a, gold); c.restore()
        }
        // He lets go of the bucket on the way down.
        if (who == Who.RED && prop && abs(v[2]) < 48f) bucket(c, v[3], 5f - v[4], .92f, dress, (-drift * 2.4f + sin(clock * 3.1f) * 2.4f).coerceIn(-70f, 70f), a)
        lay(c, f.front, a)
    }

    private val tall = mapOf(Who.FLAG to 71f, Who.BASS to 73f, Who.RED to 69f)
    /** A head, middle at 0,0, as large as menus want it. */
    fun head(c: Canvas, who: Who, a: Int = 255, gold: Boolean = false) { val p = heads.getValue(who); val h = tall.getValue(who) * if (real) 1f else 1.04f; val w = h * p.width / p.height; at.set(-w / 2, -h / 2, w / 2, h / 2); smooth.alpha = a; c.drawBitmap(p, null, at, smooth)
        if (gold) { val k = h / 600; val l = -w / 2 + (crown.getValue(who) - 450 + 176) * k; val t = -h / 2 + (96 - 375) * k; at.set(l, t, l + 620 * k, t + 544 * k); c.drawBitmap(art["props/gold_${who.name.lowercase()}"], null, at, smooth) } }
    /** Where the middle of the hair is on each head, of 600 parts of its height. Golden hair is laid over his own; the face below it stays as it is. */
    private val crown = mapOf(Who.FLAG to 215f, Who.BASS to 258f, Who.RED to 232f)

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
