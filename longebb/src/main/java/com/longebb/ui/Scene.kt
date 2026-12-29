package com.longebb.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.longebb.game.*
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/** Draws the seabed, everything on it, and the ghost tide over the top. */
class Scene(private val scale: Float) {
    val blocks = Blocks(scale)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(Color.BLACK, Color.BLACK, 0), floatArrayOf(0f, .62f, 1f), Shader.TileMode.CLAMP)
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(0x70C9853A, 0x30A5642C, 0), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
    }
    private val box = RectF()

    private class Item3(val y: Float, val draw: (Canvas) -> Unit)
    private val queue = ArrayList<Item3>()

    /** [vw] by [vh] is the visible area in world units on screen; [t] is a free-running clock. */
    fun draw(c: Canvas, s: Sim, vw: Float, vh: Float, t: Float) {
        val left = s.x - vw / 2
        // Look up when standing by the Dead Lamp, so its top is in view.
        val byLamp = (1.6f - hypot(s.x - World.MID, s.y - World.MID + 90) / 320f).coerceIn(0f, 1f)
        val top = s.y * TILT - vh * (0.56f + 0.2f * byLamp * byLamp * (3 - 2 * byLamp))
        c.save()
        c.translate(-left, -top)
        ground(c, s.world, left, top, vw, vh)
        val tide = s.tide
        queue.clear()
        s.world.within(left - 120, top / TILT - 40, left + vw + 120, (top + vh) / TILT + 420) { queueThing(it, s, t) }
        for (m in s.world.mobs) if (abs(m.x - s.x) < vw && abs(m.y - s.y) < vh * 1.4f) queue += Item3(m.y) { beast(it, m, t) }
        queue += Item3(s.y) { lamplighter(it, s, t) }
        queue.sortBy { it.y }
        for (q in queue) q.draw(c)
        if (tide > 0.01f) ghostTide(c, s, left, top, vw, vh, tide, t)
        c.restore()
        page(c, vw, vh)
        if (s.hurtFlash > 0) c.drawColor(Color.argb((s.hurtFlash * 100).toInt(), 96, 24, 16))
    }

    // ---- ground ----

    /** Damp, uneven colour laid over all the ground so no patch of it is flat. */
    private val damp = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        shader = BitmapShader(tile(256) { x, y ->
            val n = wrapped(x / 32f, y / 32f, 8, 3) * .55f + wrapped(x / 10.667f, y / 10.667f, 24, 4) * .3f + World.hash(x, y, 5) * .15f
            if (n > .5f) Color.argb(((n - .5f) * 300).toInt().coerceIn(0, 120), 20, 13, 8) else Color.argb(((.5f - n) * 120).toInt(), 226, 206, 160)
        }, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply { setLocalMatrix(Matrix().apply { setScale(2.6f, 1.9f) }) }
    }
    /** Paper grain, fixed to the page rather than the world. */
    private val grain = Paint().apply {
        shader = BitmapShader(tile(128) { x, y -> val h = World.hash(x, y, 31); if (h > .5f) Color.argb(((h - .5f) * 52).toInt(), 0, 0, 0) else Color.argb(((.5f - h) * 30).toInt(), 255, 236, 190) },
            Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }
    private val corners = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(0, 0, 0x66100B07, 0xE60C0805.toInt()), floatArrayOf(0f, .5f, .78f, 1.08f / 1.1f), Shader.TileMode.CLAMP)
    }

    private inline fun tile(n: Int, at: (Int, Int) -> Int): Bitmap =
        Bitmap.createBitmap(IntArray(n * n) { at(it % n, it / n) }, n, n, Bitmap.Config.ARGB_8888)

    private fun wrapped(x: Float, y: Float, n: Int, s: Int): Float {
        val xi = floor(x).toInt(); val yi = floor(y).toInt()
        fun ease(t: Float) = t * t * (3 - 2 * t)
        val u = ease(x - xi); val v = ease(y - yi)
        fun h(a: Int, b: Int) = World.hash(a % n, b % n, s)
        return (h(xi, yi) * (1 - u) + h(xi + 1, yi) * u) * (1 - v) + (h(xi, yi + 1) * (1 - u) + h(xi + 1, yi + 1) * u) * v
    }

    /** The page itself: grain over everything, and the dark leaning in from the edges. */
    private fun page(c: Canvas, vw: Float, vh: Float) {
        c.drawRect(0f, 0f, vw, vh, grain)
        c.save(); c.translate(vw / 2, vh / 2); c.scale(vw * .66f, vh * .84f)
        c.drawRect(-1f, -1f, 1f, 1f, corners); c.restore()
    }

    private fun ground(c: Canvas, w: World, left: Float, top: Float, vw: Float, vh: Float) {
        c.drawColor(GROUND[0])
        val x0 = World.cell(left) - 1; val x1 = World.cell(left + vw) + 1
        val y0 = World.cell(top / TILT) - 1; val y1 = World.cell((top + vh) / TILT) + 1
        // The cut edge of the seabed, dropping away into nothing.
        for (cy in y0..y1) for (cx in x0..x1) if (w.biomeAt(cx, cy) != Biome.TRENCH && !inner(w, cx, cy)) {
            stamp(c, cx, cy, true, 0xFF4A3D2E.toInt(), 20f); stamp(c, cx, cy, false, 0xFF30271D.toInt(), 17f)
        }
        // Each kind of ground is a heap of torn clumps with scratchy rims.
        for (b in 1 until World.BIOMES.size) {
            for (cy in y0..y1) for (cx in x0..x1) if (w.biomeAt(cx, cy).ordinal == b && !inner(w, cx, cy)) stamp(c, cx, cy, true, 0xB81D1510.toInt(), 0f)
            for (cy in y0..y1) for (cx in x0..x1) if (w.biomeAt(cx, cy).ordinal == b) {
                if (inner(w, cx, cy)) { p.color = GROUND[b]; c.drawRect(cx * 100f, cy * 100f * TILT, cx * 100f + 101, (cy + 1) * 100f * TILT + 1, p) }
                else stamp(c, cx, cy, false, GROUND[b], 0f)
            }
        }
        c.drawRect(left, top, left + vw, top + vh, damp)
        for (cy in y0..y1) for (cx in x0..x1) {
            c.save(); c.translate(cx * 100f + 50 + (World.hash(cx, cy, 11) - .5f) * 50, (cy * 100f + 50 + (World.hash(cx, cy, 12) - .5f) * 40) * TILT)
            if (World.hash(cx, cy, 13) > .5f) c.scale(-1f, 1f)
            put(c, blocks.litter(w.biomeAt(cx, cy), (World.hash(cx, cy, 14) * 4).toInt()), 0f, 0f); c.restore()
        }
    }

    /** True when all eight neighbours match, so the cell can be a plain square. */
    private fun inner(w: World, cx: Int, cy: Int): Boolean {
        val b = w.biomeAt(cx, cy)
        for (dy in -1..1) for (dx in -1..1) if (w.biomeAt(cx + dx, cy + dy) != b) return false
        return true
    }

    private fun stamp(c: Canvas, cx: Int, cy: Int, fringe: Boolean, color: Int, drop: Float) {
        p.color = color
        val x = cx * 100f + 50 + (World.hash(cx, cy, 7) - .5f) * 12
        val y = (cy * 100f + 50 + (World.hash(cx, cy, 8) - .5f) * 12) * TILT + drop
        box.set(x - Blocks.CLUMP_W, y - Blocks.CLUMP_H, x + Blocks.CLUMP_W, y + Blocks.CLUMP_H)
        c.drawBitmap(blocks.clump((World.hash(cx, cy, 9) * 5).toInt(), fringe), null, box, p)
        p.alpha = 255
    }

    // ---- standing things ----

    private fun shadow(c: Canvas, x: Float, y: Float, r: Float) {
        c.save(); c.translate(x + r * .15f, y * TILT); c.scale(r / 44, r / 44); put(c, blocks.scribble, 0f, 0f); c.restore()
    }

    fun put(c: Canvas, s: Sprite, x: Float, y: Float, alpha: Int = 255) {
        p.alpha = alpha
        box.set(x + s.left, y + s.top, x + s.left + s.bmp.width / scale, y + s.top + s.bmp.height / scale)
        c.drawBitmap(s.bmp, null, box, p); p.alpha = 255
    }

    private fun queueThing(t: Thing, s: Sim, clock: Float) {
        queue += Item3(t.y) { c ->
            val y = t.y * TILT
            when (t.kind) {
                Kind.DROP -> { shadow(c, t.x, t.y, 15f); put(c, blocks.item(t.item!!), t.x, y - 20 + sin(clock * 3 + t.x) * 3) }
                Kind.LIGHTHOUSE -> { shadow(c, t.x, t.y + 14, 122f); put(c, blocks.lighthouse(s.stage), t.x, y) }
                else -> {
                    if (t.kind.radius > 0) shadow(c, t.x, t.y, t.kind.radius * 1.35f)
                    c.save(); c.translate(t.x, y)
                    // Kelp still sways, though there has been no current for years.
                    val sway = if (t.kind == Kind.MAST_KELP || t.kind == Kind.EELGRASS) sin(clock * 1.1f + t.x * .02f) * 1.8f else 0f
                    c.rotate(sway + if (t.shake > 0) sin(t.shake * 22) * t.shake * 5 else 0f)
                    // Fade tall kelp when it would hide the player.
                    val hides = t.kind == Kind.MAST_KELP && t.regrow <= 0 && t.y > s.y && t.y - s.y < 280 && abs(t.x - s.x) < 62
                    put(c, blocks.thing(t)!!, 0f, 0f, if (hides) 110 else 255)
                    if (t.kind == Kind.FIRE && t.fuel > 0) {
                        val k = .65f + .5f * minOf(1f, t.fuel / 90)
                        c.scale(k, k); put(c, blocks.flame((clock * 9).toInt() % 3), 0f, -4f / k)
                    }
                    c.restore()
                }
            }
        }
    }

    private fun beast(c: Canvas, m: Mob, t: Float) {
        val spr = when (m.beast) {
            Beast.SKITTER -> blocks.skitter; Beast.PINCHER -> blocks.pincher; Beast.BOATBACK -> blocks.boatback
            Beast.JELLY -> blocks.moonJelly; Beast.ANGLER -> blocks.angler
        }
        val swims = m.beast == Beast.JELLY || m.beast == Beast.ANGLER
        shadow(c, m.x, m.y, m.beast.radius * 1.2f)
        c.save(); c.translate(m.x, m.y * TILT)
        if (swims) c.translate(0f, -14 + sin(t * 2.2f + m.homeX) * 7) else c.translate(0f, -abs(sin(m.walk * .09f)) * 5)
        if (m.windup > 0) c.translate((if (m.faceLeft) 1 else -1) * (.45f - m.windup) * 34, 0f) // leans back before it bites
        c.scale(if (m.faceLeft) -1f else 1f, if (m.windup > 0) 1.12f else 1f)
        if (!swims) c.rotate(sin(m.walk * .09f) * 3)
        if (m.hurt > 0) c.rotate(m.hurt * 9)
        put(c, spr, 0f, 0f, if (m.hurt > 0) 170 else 255)
        c.restore()
        if (m.hp < m.beast.hp) {
            val y = m.y * TILT + 14; val w = 26f
            line.strokeWidth = 5f; line.color = Ink.LINE; c.drawLine(m.x - w, y, m.x + w, y, line)
            line.strokeWidth = 2.4f; line.color = Ink.EMBER; c.drawLine(m.x - w, y, m.x - w + 2 * w * (m.hp / m.beast.hp).coerceIn(0f, 1f), y, line)
        }
    }

    fun lamplighter(c: Canvas, s: Sim, t: Float) {
        shadow(c, s.x, s.y, 24f)
        c.save(); c.translate(s.x, s.y * TILT); c.scale(if (s.faceLeft) -.9f else .9f, .9f)
        val step = if (s.walking) sin(s.stride * .075f) else 0f
        val bob = if (s.walking) abs(step) * 4 else sin(t * 2) * 1.2f
        for (side in intArrayOf(-1, 1)) { c.save(); c.translate(side * 6f, -34f); c.rotate(step * side * 26); put(c, blocks.leg, 0f, 0f); c.restore() }
        c.translate(0f, -bob)
        c.save(); c.translate(-11f, -65f); c.rotate(16 + step * 26); put(c, blocks.arm, 0f, 0f); c.restore()
        put(c, blocks.coat, 0f, -32f)
        if (s.wearing) put(c, blocks.oilskin, 0f, -32f)
        c.save(); c.translate(0f, -66f); c.rotate(-3 + step * 4); put(c, blocks.helmet, 0f, 0f)
        // Two mismatched eyes in the porthole. They blink.
        if (t % 3.7f > .13f) {
            p.color = Ink.BONE; c.drawCircle(1.5f, -29f, 4.2f, p); c.drawCircle(13f, -28.4f, 3.5f, p)
            p.color = Ink.LINE; c.drawCircle(2.6f, -28.6f, 1.3f, p); c.drawCircle(13.8f, -28f, 1.2f, p)
        }
        c.restore()
        val sw = s.swing
        c.translate(11f, -65f); c.rotate(-14 - step * 26 - sin(sw * 3.14f) * 105)
        put(c, blocks.arm, 0f, 0f)
        val held = if (sw > 0 && s.swingItem != null) s.swingItem else if (s.lanternLit) Item.LANTERN else null
        held?.let { c.translate(1f, 27f); c.rotate(if (it == Item.LANTERN) 12 + step * 20 else 42f); put(c, blocks.item(it), if (it == Item.LANTERN) 0f else 9f, if (it == Item.LANTERN) 20f else -12f) }
        c.restore()
    }

    // ---- the tide ----

    private fun ghostTide(c: Canvas, s: Sim, left: Float, top: Float, vw: Float, vh: Float, tide: Float, t: Float) {
        for (l in s.lights) round(c, l, glow, 1f, tide)
        c.saveLayer(left, top, left + vw, top + vh, null)
        c.drawColor(if (s.won) Color.argb((tide * 95).toInt(), 34, 52, 48) else if (s.kingTide) Color.argb((tide * 247).toInt(), 22, 9, 10) else Color.argb((tide * 240).toInt(), 9, 14, 14))
        // Rows of scratched waves, sliding against each other.
        line.strokeWidth = 1.5f
        var row = floor(top / 46).toInt()
        while (row * 46 < top + vh + 20) {
            val drift = t * (if (row % 2 == 0) 14 else -10) + row * 37
            line.color = Color.argb((tide * 62).toInt(), 163, 178, 162)
            var i = floor((left - drift) / 118).toInt()
            while (i * 118 + drift < left + vw + 60) {
                val x = i * 118 + drift; val y = row * 46 + sin(t + x * .02f) * 5
                if (World.hash(i, row, 3) > .35f) {
                    box.set(x, y - 7, x + 32, y + 7); c.drawArc(box, 190f, 150f, false, line)
                    box.offset(29f, 0f); c.drawArc(box, 190f, 150f, false, line)
                }
                i++
            }
            row++
        }
        shoal(c, left, top, vw, vh, tide, t)
        for (l in s.lights) round(c, l, hole, 1f, 1f)
        if (s.lanternLit) { // the lantern lights whoever holds it, not just the ground
            c.save(); c.translate(s.x, s.y * TILT - 58); c.scale(105f, 105f); hole.alpha = 255; c.drawCircle(0f, 0f, 1f, hole); c.restore()
        }
        c.restore()
        // Foam where the water meets the light.
        for (l in s.lights) for (k in 0 until 54) {
            val a = k * World.TAU / 54
            val r = l.r * (.93f + (k % 3) * .022f + .012f * sin(t * 2.4f + k * 1.9f))
            line.strokeWidth = 1f + (k * 7 % 5) * .32f
            box.set(l.x - r, (l.y - r) * TILT, l.x + r, (l.y + r) * TILT)
            line.color = Color.argb((tide * (60 + k * 5 % 4 * 32)).toInt(), 176, 190, 172)
            c.drawArc(box, Math.toDegrees(a.toDouble()).toFloat(), 8f + 4f * sin(t * 1.7f + k), false, line)
        }
        // Out in the dark you only ever see the lure.
        for (m in s.world.mobs) if (m.beast == Beast.ANGLER) lure(c, m, t, tide)
    }

    private fun round(c: Canvas, l: Light, paint: Paint, k: Float, alpha: Float) {
        c.save(); c.translate(l.x, l.y * TILT); c.scale(l.r * k, l.r * k * TILT)
        paint.alpha = (alpha * 255).toInt(); c.drawCircle(0f, 0f, 1f, paint); c.restore()
    }

    private fun lure(c: Canvas, m: Mob, t: Float, tide: Float) {
        val d = if (m.faceLeft) -1 else 1
        val y = m.y * TILT - 14 + sin(t * 2.2f + m.homeX) * 7
        val lx = m.x + d * 62; val ly = y - 88 + sin(t * 3) * 4
        val a = (tide * 255).toInt()
        line.color = Color.argb(a * 3 / 4, 150, 160, 140); line.strokeWidth = 1.7f
        c.drawLine(m.x + d * 16, y - 94, m.x + d * 30, y - 122, line); c.drawLine(m.x + d * 30, y - 122, m.x + d * 52, y - 118, line); c.drawLine(m.x + d * 52, y - 118, lx, ly, line)
        c.save(); c.translate(lx, ly); c.scale(46f, 46f); glow.alpha = a; c.drawCircle(0f, 0f, 1f, glow); c.restore()
        p.color = Color.argb(a, 201, 140, 62); c.drawCircle(lx, ly, 7f, p)
        p.color = Color.argb(a, 236, 216, 164); c.drawCircle(lx, ly, 3.4f, p)
        p.color = Color.argb(a, 214, 203, 174); c.drawCircle(m.x + d * 22, y - 66, 7f, p)
        p.color = Color.argb(a, 23, 18, 15); c.drawCircle(m.x + d * 24, y - 65, 1.8f, p)
    }

    /** Ghosts of the fish that used to live here. */
    private fun shoal(c: Canvas, left: Float, top: Float, vw: Float, vh: Float, tide: Float, t: Float) {
        for (i in 0 until 14) {
            val span = vw + 300; val dir = if (i % 2 == 0) 1 else -1
            val world = World.hash(i, 0, 21) * span + t * dir * (22 + i * 2)
            val x = left - 150 + (((world - left) % span) + span) % span
            val base = World.hash(i, 1, 21) * vh
            val y = top + (((base - top) % vh) + vh) % vh + sin(t + i) * 10
            val k = .5f + i % 4 * .22f
            c.save(); c.translate(x, y); c.rotate(sin(t * 1.3f + i) * 5); c.scale(dir * k, k)
            put(c, blocks.bones, 0f, 0f, (tide * 120).toInt()); c.restore()
        }
    }

    companion object {
        /** How far the ground leans away from the viewer. */
        const val TILT = 0.74f
        private val GROUND = intArrayOf(0xFF14100D.toInt(), 0xFF928364.toInt(), 0xFF65644F.toInt(), 0xFF7E6B5D.toInt(), 0xFF6C5E4C.toInt(), 0xFF979282.toInt())
    }
}
