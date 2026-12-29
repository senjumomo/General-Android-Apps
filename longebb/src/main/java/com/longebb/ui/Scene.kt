package com.longebb.ui

import android.graphics.Canvas
import android.graphics.Color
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

/** Prints the seabed, everything on it, and the ghost tide over the top. */
class Scene(private val scale: Float) {
    val blocks = Blocks(scale)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(Color.BLACK, Color.BLACK, 0), floatArrayOf(0f, .86f, 1f), Shader.TileMode.CLAMP)
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(0x66F0B83A, 0x22F0B83A, 0), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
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
        if (s.hurtFlash > 0) c.drawColor(Color.argb((s.hurtFlash * 90).toInt(), 228, 96, 63))
    }

    // ---- ground ----

    private fun ground(c: Canvas, w: World, left: Float, top: Float, vw: Float, vh: Float) {
        c.drawColor(TRENCH)
        val x0 = World.cell(left) - 1; val x1 = World.cell(left + vw) + 1
        val y0 = World.cell(top / TILT) - 1; val y1 = World.cell((top + vh) / TILT) + 1
        // Contour marks sinking into the dark.
        line.color = 0xFF2F4568.toInt(); line.strokeWidth = 3f
        for (cy in y0..y1) for (cx in x0..x1) if (w.biomeAt(cx, cy) == Biome.TRENCH) {
            val x = cx * 100f + World.hash(cx, cy, 1) * 50; val y = (cy * 100f + 50) * TILT
            c.drawLine(x, y, x + 44, y + 3, line); c.drawLine(x + 24, y + 26, x + 56, y + 28, line)
        }
        // Each biome is a heap of overlapping rounds, cut once in ink and once in colour,
        // so the borders come out scalloped like a hand-cut block.
        patch(c, w, x0, y0, x1, y1, 0, 22f, Ink.LINE)
        for (b in 1 until World.BIOMES.size) {
            if (b > 1) patch(c, w, x0, y0, x1, y1, b, 5f, Ink.LINE)
            patch(c, w, x0, y0, x1, y1, b, 0f, GROUND[b])
        }
        for (cy in y0..y1) for (cx in x0..x1) cuts(c, w.biomeAt(cx, cy), cx, cy)
    }

    private fun patch(c: Canvas, w: World, x0: Int, y0: Int, x1: Int, y1: Int, b: Int, grow: Float, color: Int) {
        p.color = color
        for (cy in y0..y1) for (cx in x0..x1) {
            val here = w.biomeAt(cx, cy).ordinal
            if (if (b == 0) here == 0 else here != b) continue
            val rx = 72f + World.hash(cx, cy, 5) * 16 + grow; val ry = 72f + World.hash(cx, cy, 6) * 14 + grow
            val x = cx * 100f + 50 + (World.hash(cx, cy, 7) - .5f) * 22
            val y = (cy * 100f + 50 + (World.hash(cx, cy, 8) - .5f) * 22) * TILT
            box.set(x - rx, y - ry * TILT, x + rx, y + ry * TILT + if (b == 0) 14f else 0f)
            c.drawOval(box, p)
        }
    }

    /** Gouge marks that give each kind of ground its grain. */
    private fun cuts(c: Canvas, b: Biome, cx: Int, cy: Int) {
        if (b == Biome.TRENCH) return
        val h = World.hash(cx, cy, 11); val k = World.hash(cx, cy, 12)
        val x = cx * 100f + h * 55; val y = (cy * 100f + 12 + k * 60) * TILT
        line.color = CUT[b.ordinal]; line.strokeWidth = 2.6f
        when (b) {
            Biome.SAND -> for (i in 0..2) {
                val yy = y + i * 9; box.set(x + i * 7, yy - 5, x + 34 + i * 7, yy + 5)
                c.drawArc(box, 200f, 140f, false, line); box.offset(30f, 0f); c.drawArc(box, 200f, 120f, false, line)
            }
            Biome.KELP -> for (i in 0..3) c.drawLine(x + i * 15, y + (i % 2) * 9, x + i * 15 + 5, y - 10 + (i % 2) * 9, line)
            Biome.CORAL -> for (i in 0..2) { p.color = CUT[b.ordinal]; c.drawCircle(x + i * 21, y + (i * 17) % 22, 3f + i * 1.6f, p) }
            Biome.WRECKS -> { c.drawLine(x, y, x + 46, y - 9, line); c.drawLine(x + 8, y + 9, x + 40, y + 3, line) }
            Biome.SALT -> { c.drawLine(x, y, x + 24, y + 11, line); c.drawLine(x + 24, y + 11, x + 50, y + 2, line); c.drawLine(x + 24, y + 11, x + 20, y + 27, line) }
            Biome.TRENCH -> Unit
        }
    }

    // ---- standing things ----

    private fun shadow(c: Canvas, x: Float, y: Float, r: Float) {
        p.color = 0x4D1B2440
        box.set(x - r, y * TILT - r * .3f, x + r * 1.25f, y * TILT + r * .34f); c.drawOval(box, p)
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
                Kind.LIGHTHOUSE -> { shadow(c, t.x, t.y, 116f); put(c, blocks.lighthouse(s.stage), t.x, y) }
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
            line.strokeWidth = 8f; line.color = Ink.LINE; c.drawLine(m.x - w, y, m.x + w, y, line)
            line.strokeWidth = 4f; line.color = Ink.CORAL; c.drawLine(m.x - w, y, m.x - w + 2 * w * (m.hp / m.beast.hp).coerceIn(0f, 1f), y, line)
        }
    }

    fun lamplighter(c: Canvas, s: Sim, t: Float) {
        shadow(c, s.x, s.y, 24f)
        c.save(); c.translate(s.x, s.y * TILT); c.scale(if (s.faceLeft) -1f else 1f, 1f)
        val step = if (s.walking) sin(s.stride * .075f) else 0f
        val bob = if (s.walking) abs(step) * 4 else sin(t * 2) * 1.2f
        for (side in intArrayOf(-1, 1)) { c.save(); c.translate(side * 8f, -23f); c.rotate(step * side * 28); put(c, blocks.leg, 0f, 0f); c.restore() }
        c.translate(0f, -bob)
        c.save(); c.translate(-15f, -53f); c.rotate(14 + step * 26); put(c, blocks.arm, 0f, 0f); c.restore()
        put(c, blocks.coat, 0f, -21f)
        if (s.wearing) put(c, blocks.oilskin, 0f, -21f)
        c.save(); c.translate(0f, -56f); c.rotate(step * 3); put(c, blocks.helmet, 0f, 0f)
        // Two eyes in the porthole. They blink.
        if (t % 3.7f > .13f) {
            p.color = Ink.PAPER
            for (ex in floatArrayOf(3f, 13f)) { box.set(ex - 2.6f, -30f, ex + 2.6f, -21f); c.drawOval(box, p) }
        }
        c.restore()
        val sw = s.swing
        c.translate(16f, -52f); c.rotate(-12 - step * 26 - sin(sw * 3.14f) * 105)
        put(c, blocks.arm, 0f, 0f)
        val held = if (sw > 0 && s.swingItem != null) s.swingItem else if (s.lanternLit) Item.LANTERN else null
        held?.let { c.translate(1f, 20f); c.rotate(if (it == Item.LANTERN) 12 + step * 20 else 42f); put(c, blocks.item(it), if (it == Item.LANTERN) 0f else 9f, if (it == Item.LANTERN) 20f else -12f) }
        c.restore()
    }

    // ---- the tide ----

    private fun ghostTide(c: Canvas, s: Sim, left: Float, top: Float, vw: Float, vh: Float, tide: Float, t: Float) {
        for (l in s.lights) round(c, l, glow, 1f, tide)
        c.saveLayer(left, top, left + vw, top + vh, null)
        c.drawColor(if (s.won) Color.argb((tide * 95).toInt(), 31, 122, 122) else if (s.kingTide) Color.argb((tide * 240).toInt(), 44, 26, 62) else Color.argb((tide * 232).toInt(), 12, 40, 62))
        // Rows of printed waves, sliding against each other.
        line.strokeWidth = 3f
        var row = floor(top / 46).toInt()
        while (row * 46 < top + vh + 20) {
            val drift = t * (if (row % 2 == 0) 14 else -10) + row * 37
            line.color = Color.argb((tide * 95).toInt(), 124, 192, 174)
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
        c.restore()
        // Foam where the water meets the light.
        line.strokeWidth = 4f
        for (l in s.lights) for (k in 0 until 36) {
            val a = k * World.TAU / 36
            val r = l.r * (.95f + .018f * sin(t * 2.4f + k * 1.9f))
            box.set(l.x - r, (l.y - r) * TILT, l.x + r, (l.y + r) * TILT)
            line.color = Color.argb((tide * (if (k % 3 == 0) 110 else 225)).toInt(), 191, 243, 228)
            c.drawArc(box, Math.toDegrees(a.toDouble()).toFloat(), 5.5f + 2.5f * sin(t * 1.7f + k), false, line)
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
        line.color = Color.argb(a, 124, 192, 174); line.strokeWidth = 3f
        c.drawLine(m.x + d * 14, y - 82, m.x + d * 34, y - 108, line); c.drawLine(m.x + d * 34, y - 108, lx, ly, line)
        c.save(); c.translate(lx, ly); c.scale(46f, 46f); glow.alpha = a; c.drawCircle(0f, 0f, 1f, glow); c.restore()
        p.color = Color.argb(a, 240, 184, 58); c.drawCircle(lx, ly, 9f, p)
        p.color = Color.argb(a, 244, 234, 210); c.drawCircle(lx, ly, 4f, p)
        c.drawCircle(m.x + d * 26, y - 56, 6.5f, p)
        p.color = Color.argb(a, 27, 36, 64); c.drawCircle(m.x + d * 28, y - 56, 2.6f, p)
    }

    /** Ghosts of the fish that used to live here. */
    private fun shoal(c: Canvas, left: Float, top: Float, vw: Float, vh: Float, tide: Float, t: Float) {
        p.color = Color.argb((tide * 80).toInt(), 191, 243, 228)
        for (i in 0 until 14) {
            val span = vw + 300; val dir = if (i % 2 == 0) 1 else -1
            val world = World.hash(i, 0, 21) * span + t * dir * (22 + i * 2)
            val x = left - 150 + (((world - left) % span) + span) % span
            val base = World.hash(i, 1, 21) * vh
            val y = top + (((base - top) % vh) + vh) % vh + sin(t + i) * 10
            val r = 9f + i % 4 * 5
            box.set(x - r * 1.7f, y - r * .6f, x + r * 1.7f, y + r * .6f); c.drawOval(box, p)
            box.set(x - dir * r * 2.1f - r * .6f, y - r * .7f, x - dir * r * 2.1f + r * .6f, y + r * .7f); c.drawOval(box, p)
        }
    }

    companion object {
        /** How far the ground leans away from the viewer. */
        const val TILT = 0.74f
        private val TRENCH = 0xFF14203A.toInt()
        private val GROUND = intArrayOf(TRENCH, 0xFFECD6A6.toInt(), 0xFF9CC3A4.toInt(), 0xFFF0AE93.toInt(), 0xFFCDB48F.toInt(), 0xFFE3E8E0.toInt())
        private val CUT = intArrayOf(0, 0xFFD0AF74.toInt(), 0xFF6FA085.toInt(), 0xFFDC8468.toInt(), 0xFFA98A62.toInt(), 0xFFB3C1BE.toInt())
    }
}
