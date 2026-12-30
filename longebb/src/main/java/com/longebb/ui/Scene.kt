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
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/** Draws the seabed, everything on it, and the ghost tide over the top. */
class Scene(private val scale: Float, face: android.graphics.Typeface, res: android.content.res.Resources) {
    val blocks = Blocks(scale, res)
    /** Fire that lights and throws shadows, limbs, water, bleeding ink. Off gives the plain picture, for phones that struggle. */
    var living = true
    private val shadows = Shadows()
    private val lamp = Lamp()
    private val bend = Bend()
    private val ripples = Ripples(bend)
    internal val near = Near(scale)
    /** The ones that take a moment to make. */
    private class Brushes(scale: Float) { val hatching = Hatching(scale); val water = Water(scale); val bleed = Bleed() }
    private val brushes = lazy { Brushes(scale) }
    private val ready get() = living && (brushes.isInitialized() || !sketching)
    /** The lights as drawn, which is not quite where they are while the page bends. */
    private var lights: List<Light> = emptyList()
    /** True while another thread is drawing ahead. The night is plain until its strokes are ready, so nothing has to wait. */
    @Volatile private var sketching = false
    private val casters = ArrayList<Caster>()
    private var beat = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(Color.BLACK, Color.BLACK, 0), floatArrayOf(0f, .62f, 1f), Shader.TileMode.CLAMP)
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(0x70C9853A, 0x30A5642C, 0), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
    }
    private val pall = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(0x70A79FB0, 0x38877F92, 0), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
    }
    private val box = RectF()

    private class Item3(val x: Float, val y: Float, val draw: (Canvas) -> Unit)
    private val queue = ArrayList<Item3>()
    /** Something about to be set down, shown where it would land. */
    var placing: Kind? = null
    /** False on the title screen so gameplay target brackets do not clutter the art. */
    var showMarks = true
    private val popTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = face }

    /** Draws everything ahead of time on a thread of its own. */
    fun warm() {
        sketching = true
        thread(name = "sketching", priority = Thread.MIN_PRIORITY) { brushes.value; sketching = false; near.warm(); blocks.warm() }
    }

    /** [vw] by [vh] is the visible area in world units on screen; [t] is a free-running clock. */
    fun draw(c: Canvas, s: Sim, vw: Float, vh: Float, t: Float) {
        val left = s.x - vw / 2
        // Look up when standing by the Dead Lamp, so its top is in view.
        val top = s.y * TILT - vh * feet(s, vw, vh)
        val sx = if (s.shake > .1f) sin(t * 73f) * s.shake else 0f
        val sy = if (s.shake > .1f) sin(t * 97f + 1.3f) * s.shake * .7f else 0f
        val tide = s.tide
        bend.set(if (living && showMarks) s.dread else 0f, s.x, s.y * TILT, t)
        lights = if (!bend.on) s.lights else s.lights.map { bend.at(it.x, it.y * TILT); Light(it.x + bend.ox, it.y + bend.oy / TILT, it.r, it.warm, it.flame) }
        // The caves never quite fill, so the water in them only stirs.
        ripples.set(if (!living) 0f else if (s.world.cave) .3f else tide, lights, t)
        c.save()
        c.translate(-left + sx, -top + sy)
        ground(c, s.world, left, top, vw, vh)
        queue.clear(); casters.clear(); beat = t * Shiver.PACE
        s.world.within(left - 120, top / TILT - 40, left + vw + 120, (top + vh) / TILT + 420) { queueThing(it, s, t) }
        for (m in s.world.mobs) if (abs(m.x - s.x) < vw && abs(m.y - s.y) < vh * 1.4f) {
            queue += Item3(m.x, m.y) { beast(it, m, t) }
            if (living) cast(m.x, m.y, if (m.beast == Beast.MIMIC && !m.awake) blocks.thing(CLAM)!! else blocks.beast(m.beast, m.awake))
        }
        if (living) cast(s.x, s.y, blocks.figure(s.hero))
        queue += Item3(s.x, s.y) { lamplighter(it, s, t) }
        for (w in s.wraiths) queue += Item3(w.x, w.y) { drawWraith(it, w, t) }
        placing?.let { k -> val (px, py, ok) = s.spot(k); queue += Item3(px, py) { preview(it, k, px, py, ok, t) } }
        queue.sortBy { it.y }
        if (living) shadows.draw(c, lights, casters, tide, t)
        if (showMarks) groundRings(c, s)
        for (m in s.world.mobs) if (m.windup > 0 || m.ring > 0) held(c, m.x, m.y) { omen(c, m) }
        for (w in s.wraiths) if (w.windup > 0f) held(c, w.x, w.y) {
            val k = (1f - w.windup / .55f).coerceIn(0f, 1f)
            box.set(w.x - 56f, (w.y - 56f) * TILT, w.x + 56f, (w.y + 56f) * TILT)
            p.color = Color.argb((32 + k * 60).toInt(), 74, 48, 92); c.drawOval(box, p)
            line.color = Color.argb((130 + k * 110).toInt(), 184, 162, 212); line.strokeWidth = 2.2f
            c.drawArc(box, -90f, 360f * k, false, line)
        }
        for (q in queue) {
            if (living) lamp.aim(s.lights, q.x, q.y, tide, t) else lamp.off()
            held(c, q.x, q.y) { q.draw(c) }
        }
        lamp.off()
        particles(c, s)
        if (!s.world.cave) weather(c, s, left, top, vw, vh, t)
        if (tide > 0.01f) ghostTide(c, s, left, top, vw, vh, tide, t)
        if (showMarks && s.nerve < 40f) shadowEyes(c, s, t)
        if (living && placing == null) { c.save(); c.translate(left, top); near.draw(c, s.world, s.x, s.y, vw, vh, t); c.restore() }
        if (showMarks) marks(c, s, t)
        popups(c, s)
        c.restore()
        page(c, vw, vh)
        val soaked = s.dread > 0f && showMarks && ready
        if (soaked) brushes.value.bleed.draw(c, vw, vh, s.dread, t)
        if (s.dread > 0f && showMarks) {
            c.save(); c.translate(vw / 2, vh / 2); c.scale(vw * .66f, vh * .84f)
            dreadRim.alpha = (s.dread * if (soaked) 90 else 175).toInt()
            c.drawRect(-1f, -1f, 1f, 1f, dreadRim); c.restore()
        }
        if (s.chilled && showMarks) {
            c.save(); c.translate(vw / 2, vh / 2); c.scale(vw * .66f, vh * .84f)
            c.drawRect(-1f, -1f, 1f, 1f, frost); c.restore()
        }
        val lowHp = (1f - s.health / (s.hero.maxHealth * .32f)).coerceIn(0f, 1f)
        val danger = maxOf(lowHp, if (s.drowning) .55f else 0f)
        if (danger > 0f && showMarks) {
            val pulse = (.65f + .35f * sin(t * 5.2f)).toFloat()
            c.save(); c.translate(vw / 2, vh / 2); c.scale(vw * .66f, vh * .84f)
            dangerRim.alpha = (danger * pulse * 175).toInt()
            c.drawRect(-1f, -1f, 1f, 1f, dangerRim); c.restore()
        }
        if (s.flash > 0) c.drawColor(Color.argb((s.flash.coerceAtMost(1f) * 150).toInt(), 226, 212, 170))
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
    private val frost = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(0, 0, 0x4898AEBA, 0xAA5A7482.toInt()), floatArrayOf(0f, .55f, .82f, 1f), Shader.TileMode.CLAMP)
    }
    private val dreadRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(0, 0, 0x55392847, 0xD01C1226.toInt()), floatArrayOf(0f, .5f, .82f, 1f), Shader.TileMode.CLAMP)
    }
    private val dangerRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(0, 0, 0x557A2014, 0xCC58120B.toInt()), floatArrayOf(0f, .52f, .82f, 1f), Shader.TileMode.CLAMP)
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

    /** Draws something standing at (x, y) wherever the bending page has carried it. */
    private inline fun held(c: Canvas, x: Float, y: Float, draw: () -> Unit) {
        if (!bend.on) { draw(); return }
        bend.at(x, y * TILT)
        c.save(); c.translate(bend.ox, bend.oy); c.rotate(bend.lean, x, y * TILT); draw(); c.restore()
    }

    private fun cast(x: Float, y: Float, s: Sprite) { bend.at(x, y * TILT); casters += Caster(x + bend.ox, y + bend.oy / TILT, s) }

    /** The page itself: grain over everything, and the dark leaning in from the edges. */
    private fun page(c: Canvas, vw: Float, vh: Float) {
        c.drawRect(0f, 0f, vw, vh, grain)
        c.save(); c.translate(vw / 2, vh / 2); c.scale(vw * .66f, vh * .84f)
        c.drawRect(-1f, -1f, 1f, 1f, corners); c.restore()
    }

    private fun ground(c: Canvas, w: World, left: Float, top: Float, vw: Float, vh: Float) {
        c.drawColor(if (w.cave) 0xFF0B0908.toInt() else GROUND[0])
        val x0 = World.cell(left) - 1; val x1 = World.cell(left + vw) + 1
        val y0 = World.cell(top / TILT) - 1; val y1 = World.cell((top + vh) / TILT) + 1
        // The cut edge of the seabed, dropping away into nothing.
        for (cy in y0..y1) for (cx in x0..x1) if (w.biomeAt(cx, cy) != Biome.TRENCH && !inner(w, cx, cy)) {
            stamp(c, cx, cy, true, 0xFF4A3D2E.toInt(), 20f); stamp(c, cx, cy, false, 0xFF30271D.toInt(), 17f)
        }
        // Each kind of ground is a heap of torn clumps with scratchy rims.
        for (b in 1 until World.BIOMES.size) {
            for (cy in y0..y1) for (cx in x0..x1) if (w.biomeAt(cx, cy).ordinal == b && !inner(w, cx, cy)) stamp(c, cx, cy, true, 0xFF1D1510.toInt(), 0f, true)
            for (cy in y0..y1) for (cx in x0..x1) if (w.biomeAt(cx, cy).ordinal == b) {
                if (inner(w, cx, cy)) {
                    p.color = GROUND[b]; bend.at(cx * 100f + 50, (cy * 100f + 50) * TILT); val lap = if (bend.on) 16f else 0f
                    c.drawRect(cx * 100f + bend.ox - lap, cy * 100f * TILT + bend.oy - lap, cx * 100f + 101 + bend.ox + lap, (cy + 1) * 100f * TILT + 1 + bend.oy + lap, p)
                }
                else stamp(c, cx, cy, false, GROUND[b], 0f)
            }
        }
        c.drawRect(left, top, left + vw, top + vh, damp)
        for (cy in y0..y1) for (cx in x0..x1) {
            val x = cx * 100f + 50 + (World.hash(cx, cy, 11) - .5f) * 50; val y = (cy * 100f + 50 + (World.hash(cx, cy, 12) - .5f) * 40) * TILT
            val q = blocks.litter(w.biomeAt(cx, cy), (World.hash(cx, cy, 14) * 4).toInt()); val d = if (World.hash(cx, cy, 13) > .5f) -1f else 1f
            p.alpha = 255
            if (!ripples.lay(c, q.bmp, x + q.left * d, y + q.top, x + (q.left + q.bmp.width / q.res) * d, y + q.top + q.bmp.height / q.res, p)) { c.save(); c.translate(x, y); c.scale(d, 1f); put(c, q, 0f, 0f); c.restore() }
        }
    }

    /** True when all eight neighbours match, so the cell can be a plain square. */
    private fun inner(w: World, cx: Int, cy: Int): Boolean {
        val b = w.biomeAt(cx, cy)
        for (dy in -1..1) for (dx in -1..1) if (w.biomeAt(cx + dx, cy + dy) != b) return false
        return true
    }

    private fun stamp(c: Canvas, cx: Int, cy: Int, fringe: Boolean, color: Int, drop: Float, thin: Boolean = false) {
        p.color = color
        val x = cx * 100f + 50 + (World.hash(cx, cy, 7) - .5f) * 12
        val y = (cy * 100f + 50 + (World.hash(cx, cy, 8) - .5f) * 12) * TILT + drop
        box.set(x - Blocks.CLUMP_W, y - Blocks.CLUMP_H, x + Blocks.CLUMP_W, y + Blocks.CLUMP_H)
        val b = blocks.clump((World.hash(cx, cy, 9) * 5).toInt(), fringe, thin)
        if (!ripples.lay(c, b, box.left, box.top, box.right, box.bottom, p)) c.drawBitmap(b, null, box, p)
        p.alpha = 255
    }

    // ---- standing things ----

    private fun shadow(c: Canvas, x: Float, y: Float, r: Float) {
        c.save(); c.translate(x + r * .15f, y * TILT); c.scale(r / 44, r / 44); put(c, blocks.scribble, 0f, 0f); c.restore()
    }

    /** Which inking of itself something shows just now. [who] keeps neighbours from all changing together. */
    private fun take(who: Float) = if (living) (beat + abs(who) * .173f).toInt() % Shiver.TAKES else -1

    fun put(c: Canvas, s: Sprite, x: Float, y: Float, alpha: Int = 255, take: Int = -1) {
        p.alpha = alpha
        // A mesh would ignore the alpha, so anything part faded holds still instead.
        if (take >= 0 && alpha == 255) {
            val q = s.shiver
            c.save(); c.translate(x, y); c.drawBitmapMesh(s.bmp, q.cols, q.rows, q.takes[take], 0, null, 0, p); c.restore()
            if (lamp.on) lamp.touch(c, s, x, y, alpha)
            return
        }
        box.set(x + s.left, y + s.top, x + s.left + s.bmp.width / s.res, y + s.top + s.bmp.height / s.res)
        c.drawBitmap(s.bmp, null, box, p); p.alpha = 255
        if (take >= 0 && lamp.on) lamp.touch(c, s, x, y, alpha)
    }

    private fun queueThing(t: Thing, s: Sim, clock: Float) {
        if (living && t.kind !in FLAT) (if (t.kind == Kind.LIGHTHOUSE) blocks.lighthouse(s.stage) else blocks.thing(t))?.let { if (it.top < -30f) cast(t.x, t.y, it) }
        queue += Item3(t.x, t.y) { c ->
            val y = t.y * TILT
            when (t.kind) {
                Kind.DROP -> { shadow(c, t.x, t.y, 15f); put(c, blocks.item(t.item!!), t.x, y - 20 + sin(clock * 3 + t.x) * 3, take = take(t.x)) }
                Kind.LIGHTHOUSE -> { shadow(c, t.x, t.y + 14, 122f); put(c, blocks.lighthouse(s.stage), t.x, y, take = take(t.x)) }
                else -> {
                    if (t.kind.radius > 0) shadow(c, t.x, t.y, t.kind.radius * 1.35f)
                    c.save(); c.translate(t.x, y)
                    // Kelp still sways, though there has been no current for years.
                    val sway = if (t.kind == Kind.MAST_KELP || t.kind == Kind.EELGRASS) sin(clock * 1.1f + t.x * .02f) * 1.8f else 0f
                    c.rotate(sway + if (t.shake > 0) sin(t.shake * 22) * t.shake * 5 else 0f)
                    // Fade tall kelp when it would hide the player.
                    val hides = t.kind == Kind.MAST_KELP && t.regrow <= 0 && t.y > s.y && t.y - s.y < 280 && abs(t.x - s.x) < 62
                    put(c, blocks.thing(t)!!, 0f, 0f, if (hides) 110 else 255, take(t.x))
                    val lit = when (t.kind) {
                        Kind.FIRE, Kind.HEARTH -> if (t.fuel > 0) .65f + .5f * minOf(1f, t.fuel / 90) else 0f
                        Kind.FLARE -> 1.1f * minOf(1f, t.fuel)
                        Kind.LAMP_POST -> if (t.fuel > 0 && s.tide > .05f) .22f else 0f
                        else -> 0f
                    }
                    if (lit > 0) {
                        if (t.kind == Kind.LAMP_POST) c.translate(22f, -97f) else if (t.kind == Kind.FLARE) c.translate(0f, -16f)
                        c.scale(lit, lit); put(c, blocks.flame((clock * 9 + t.x).toInt() % 3), 0f, -4f)
                        if (t.kind != Kind.LAMP_POST) for (e in 0..3) {
                            val life = ((clock * .85f + e * .27f + t.x * .01f) % 1f)
                            val ex = sin(clock * 3.1f + e * 2.1f + t.x) * (6f + life * 12f)
                            val ey = -18f - life * 54f
                            p.color = Color.argb(((1f - life) * 210).toInt(), 217, if (e % 2 == 0) 164 else 112, 68)
                            c.drawCircle(ex, ey, (1f - life * .5f) * 2.4f, p)
                        }
                    }
                    c.restore()
                }
            }
        }
    }

    internal fun beast(c: Canvas, m: Mob, t: Float) {
        // A snapjaw is just a clam until it isn't.
        if (m.beast == Beast.MIMIC && !m.awake) { shadow(c, m.x, m.y, 38f); put(c, blocks.thing(CLAM)!!, m.x, m.y * TILT, take = take(m.homeX)); return }
        val swims = m.beast == Beast.JELLY || m.beast == Beast.ANGLER || m.beast == Beast.WIDOW
        shadow(c, m.x, m.y, m.beast.radius * 1.2f)
        c.save(); c.translate(m.x, m.y * TILT)
        if (swims) c.translate(0f, -14 + sin(t * 2.2f + m.homeX) * 7) else c.translate(0f, -abs(sin(m.walk * .09f)) * 5)
        if (m.beast == Beast.TOLLER) { if (m.windup > 0) c.rotate((if (m.faceLeft) 1 else -1) * (.95f - m.windup) * 11f) } // rears up before it slams
        else if (m.windup > 0) c.translate((if (m.faceLeft) 1 else -1) * (.45f - m.windup) * 34, 0f) // leans back before it bites
        if (m.beast == Beast.URCHIN && m.awake) { c.translate(0f, -28f); c.rotate((if (m.faceLeft) -1 else 1) * m.walk * 1.7f % 360); c.translate(0f, 28f) }
        c.scale(if (m.faceLeft) -1f else 1f, if (m.windup > 0) 1.12f else 1f); if (m.faceLeft) lamp.mirror()
        if (!swims) c.rotate(sin(m.walk * .09f) * 3)
        if (m.hurt > 0) c.rotate(m.hurt * 9)
        val alpha = if (m.hurt > 0) 170 else 255
        if (living) inPieces(c, blocks.rig(m.beast, m.awake), m, t, alpha) else put(c, blocks.beast(m.beast, m.awake), 0f, 0f, alpha)
        c.restore()
        if (m.pinned > 0) { // a net over its head
            line.color = 0xC0C6B892.toInt(); line.strokeWidth = 1.6f; val q = m.beast.radius * 1.3f; val y = m.y * TILT
            for (k in -3..3) { c.drawLine(m.x, y - q * 2.4f, m.x + k * q / 3, y + 6, line); c.drawLine(m.x - q * (3 - k) / 6, y - q * (k + 3) / 3f, m.x + q * (3 - k) / 6, y - q * (k + 3) / 3f, line) }
        }
        if (m.scared > 0) { p.color = Ink.BONE; for (k in -1..1) c.drawCircle(m.x + k * 9, m.y * TILT - m.beast.radius * 3 - abs(k) * -4, 2.4f, p) }
        if (m.hp < m.beast.hp && !m.beast.boss) {
            val y = m.y * TILT + 14; val w = 26f
            line.strokeWidth = 5f; line.color = Ink.LINE; c.drawLine(m.x - w, y, m.x + w, y, line)
            line.strokeWidth = 2.4f; line.color = Ink.EMBER; c.drawLine(m.x - w, y, m.x - w + 2 * w * (m.hp / m.beast.hp).coerceIn(0f, 1f), y, line)
        }
    }

    /** Far legs and tails, then the body, then claws and jaws. */
    private fun inPieces(c: Canvas, g: Rig, m: Mob, t: Float, alpha: Int) {
        val take = take(m.homeX)
        val most = when (m.beast) { Beast.TOLLER -> .95f; Beast.HOLLOW -> .7f; Beast.MITE -> .25f; else -> .45f }
        // Opens over the first half of the wind-up, holds, and snaps shut as the bite lands.
        val gape = if (m.windup > 0) ((most - m.windup) / most * 2.2f).coerceIn(.15f, 1f) else 0f
        fun limbs(front: Boolean) {
            for ((i, j) in g.joints.withIndex()) if (j.front == front) {
                val a = when (j.move) {
                    Move.STEP -> sin(m.walk * .09f + j.phase) * m.gait
                    Move.TRAIL -> sin(t * 1.9f + j.phase + m.homeX) * .75f + sin(t * 3.1f + j.phase * 2) * .25f
                    Move.BITE -> gape + (1 - gape) * (.1f + .12f * sin(t * 1.6f + j.phase + m.homeX)) + m.gait * .12f * sin(m.walk * .09f)
                }
                c.save(); c.rotate(a * j.swing, j.x, j.y); put(c, g.parts[i], 0f, 0f, alpha, take); c.restore()
            }
        }
        limbs(false); put(c, g.body, 0f, 0f, alpha, take); limbs(true)
    }

    fun lamplighter(c: Canvas, s: Sim, t: Float) {
        shadow(c, s.x, s.y, 24f)
        val k = take(0f)
        c.save(); c.translate(s.x, s.y * TILT); c.scale(if (s.faceLeft) -.9f else .9f, .9f); lamp.soften(); if (s.faceLeft) lamp.mirror()
        val step = if (s.walking) sin(s.stride * .075f) else 0f
        val bob = if (s.walking) abs(step) * 4 else sin(t * 2) * 1.2f
        for (side in intArrayOf(-1, 1)) { c.save(); c.translate(side * 6f, -34f); c.rotate(step * side * 26); put(c, blocks.leg, 0f, 0f, take = k); c.restore() }
        c.translate(0f, -bob)
        c.save(); c.translate(-11f, -65f); c.rotate(16 + step * 26); put(c, blocks.arm, 0f, 0f, take = k); c.restore()
        put(c, blocks.coat(s.hero), 0f, -32f, take = k)
        if (s.using(Item.BOOTS)) put(c, blocks.worn(Item.BOOTS)!!, 0f, -19f, take = k)
        s.body?.let { b -> blocks.worn(b)?.let { put(c, it, 0f, -32f, take = k) } }
        c.save(); c.translate(0f, -66f); c.rotate(-3 + step * 4); put(c, blocks.helmet(s.hero), 0f, 0f, take = k)
        // Two mismatched eyes in the porthole. They blink.
        if (!s.hero.bare && t % 3.7f > .13f) {
            p.color = Ink.BONE; c.drawCircle(1.5f, -29f, 4.2f, p); c.drawCircle(13f, -28.4f, 3.5f, p)
            p.color = Ink.LINE; c.drawCircle(2.6f, -28.6f, 1.3f, p); c.drawCircle(13.8f, -28f, 1.2f, p)
        }
        c.restore()
        val sw = s.swing
        c.translate(11f, -65f); c.rotate(-14 - step * 26 - sin(sw * 3.14f) * 105)
        put(c, blocks.arm, 0f, 0f, take = k)
        val held = if (sw > 0 && s.swingItem != null) s.swingItem else s.lightSlot?.item
        held?.let { val hangs = it == Item.LANTERN || it == Item.BRASS_LANTERN; c.translate(1f, 27f); c.rotate(if (hangs) 12 + step * 20 else 42f); put(c, blocks.item(it), if (hangs) 0f else 9f, if (hangs) 20f else -12f) }
        if (s.using(Item.SHIELD) && sw <= 0) { c.rotate(20f); put(c, blocks.worn(Item.SHIELD)!!, -14f, if (held == null) 12f else -8f) }
        c.restore()
        if (Boon.GLOW in s.boons) { c.save(); c.translate(s.x, s.y * TILT - 45); c.scale(70f, 70f); glow.alpha = 170; c.drawCircle(0f, 0f, 1f, glow); c.restore() }
    }

    // ---- the tide ----

    private fun ghostTide(c: Canvas, s: Sim, left: Float, top: Float, vw: Float, vh: Float, tide: Float, t: Float) {
        for (l in lights) round(c, l, glow, 1f, tide)
        val night = if (s.world.cave) Color.rgb(7, 7, 9) else if (s.won) Color.rgb(34, 52, 48) else if (s.kingTide) Color.rgb(22, 9, 10) else Color.rgb(9, 14, 14)
        val deep = if (s.world.cave) (tide * 262).toInt().coerceAtMost(248) else (tide * if (s.won) 95 else if (s.kingTide) 247 else 240).toInt()
        // With living ink the strokes carry most of the dark, and only a thin wash goes over them.
        val drawn = ready
        if (drawn) brushes.value.hatching.draw(c, left, top, vw, vh, deep / 255f, night, lights, s.x, s.y, s.lightSlot != null && s.snuffed <= 0, t)
        c.saveLayer(left, top, left + vw, top + vh, null)
        c.drawColor(Color.argb(if (drawn) (deep * WASH).toInt() else deep, Color.red(night), Color.green(night), Color.blue(night)))
        if (drawn && !s.world.cave) brushes.value.water.shimmer(c, left, top, vw, vh, tide, s.won, t)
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
        for (l in lights) round(c, l, hole, 1f, 1f)
        if (s.lightSlot != null && s.snuffed <= 0) { // the lantern lights whoever holds it, not just the ground
            c.save(); c.translate(s.x, s.y * TILT - 58); c.scale(105f, 105f); hole.alpha = 255; c.drawCircle(0f, 0f, 1f, hole); c.restore()
        }
        c.restore()
        // Foam where the water meets the light.
        if (drawn) brushes.value.water.foam(c, lights, tide, t) else for (l in lights) for (k in 0 until 54) {
            val a = k * World.TAU / 54
            val r = l.r * (.93f + (k % 3) * .022f + .012f * sin(t * 2.4f + k * 1.9f))
            line.strokeWidth = 1f + (k * 7 % 5) * .32f
            box.set(l.x - r, (l.y - r) * TILT, l.x + r, (l.y + r) * TILT)
            line.color = Color.argb((tide * (60 + k * 5 % 4 * 32)).toInt(), 176, 190, 172)
            c.drawArc(box, Math.toDegrees(a.toDouble()).toFloat(), 8f + 4f * sin(t * 1.7f + k), false, line)
        }
        // Out in the dark you only ever see the lure.
        for (m in s.world.mobs) if (abs(m.x - s.x) < vw && abs(m.y - s.y) < vh * 1.4f) held(c, m.x, m.y) { when (m.beast) {
            Beast.ANGLER -> lure(c, m, t, tide)
            Beast.WIDOW -> widowLights(c, m, t, tide)
            Beast.HOLLOW -> { p.color = Color.argb((tide * 200).toInt(), 164, 173, 160); c.drawCircle(m.x + (if (m.faceLeft) -5 else 5), m.y * TILT - 110, 2.6f, p) }
            else -> Unit
        } }
        for (w in s.wraiths) if (!s.litAt(w.x, w.y, -30f)) held(c, w.x, w.y) { wraithInTheDark(c, w, t, tide) }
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

    /** She wears four small lights, and carries none of them. */
    private fun widowLights(c: Canvas, m: Mob, t: Float, tide: Float) {
        val d = if (m.faceLeft) -1 else 1
        for (i in 0..3) {
            val x = m.x + d * (-2f + i * 24); val y = m.y * TILT - 182 + i * 7 + sin(t * 2.2f + m.homeX) * 7 + sin(t * 3 + i) * 2
            c.save(); c.translate(x, y); c.scale(30f, 30f); glow.alpha = (tide * 255).toInt(); c.drawCircle(0f, 0f, 1f, glow); c.restore()
            p.color = Color.argb((tide * 255).toInt(), 217, 164, 78); c.drawCircle(x, y, 4.5f, p)
        }
    }

    // ---- weather ----

    /** Each season lies over the seabed like a wash: thin, and never quite still. */
    private fun weather(c: Canvas, s: Sim, left: Float, top: Float, vw: Float, vh: Float, t: Float) {
        when (s.season) {
            Season.CALM -> Unit
            Season.FOG -> {
                c.save(); c.translate(s.x, s.y * TILT - 30); c.scale(maxOf(vw, vh) * .62f, maxOf(vw, vh) * .62f)
                c.drawRect(-2f, -2f, 2f, 2f, fog); c.restore()
                for (i in 0 until 9) {
                    val span = vw + 700; val x = left - 350 + (((World.hash(i, 1, 41) * span + t * (7 + i) - left) % span) + span) % span
                    val y = top + (((World.hash(i, 2, 41) * vh - top) % vh) + vh) % vh
                    c.save(); c.translate(x, y); c.scale(300f, 74f); mist.alpha = 120; c.drawCircle(0f, 0f, 1f, mist); c.restore()
                }
            }
            Season.WINDS -> {
                val g = .18f + s.gust * .82f
                c.drawColor(Color.argb((g * 46).toInt(), 190, 178, 146))
                for (i in 0 until (20 + 60 * s.gust).toInt()) {
                    val span = vw + 260; val speed = 300 + 420 * World.hash(i, 5, 42)
                    val x = left - 130 + (((World.hash(i, 1, 42) * span + t * speed - left) % span) + span) % span
                    val y = top + (((World.hash(i, 2, 42) * vh + t * 26 - top) % vh) + vh) % vh
                    line.strokeWidth = .8f + World.hash(i, 3, 42) * 1.3f; line.color = Color.argb((g * 165).toInt(), 214, 203, 174)
                    c.drawLine(x, y, x + 34 + 60 * World.hash(i, 4, 42), y + 5, line)
                }
            }
            Season.BLOOM -> {
                c.drawColor(0x2E5A1E16)
                for (i in 0 until 46) {
                    val x = left + (((World.hash(i, 1, 43) * vw * 1.3f + sin(t * .5f + i) * 22 - left) % vw) + vw) % vw
                    val y = top + (((World.hash(i, 2, 43) * vh * 1.3f - t * (5 + i % 7) - top) % vh) + vh) % vh
                    p.color = Color.argb(150, 118, 48, 36); c.drawCircle(x, y, 1.3f + i % 4 * .8f, p)
                }
            }
            Season.COLD -> {
                c.drawColor(0x363F4A50)
                for (i in 0 until 60) {
                    val x = left + (((World.hash(i, 1, 44) * vw * 1.3f + sin(t * .7f + i) * 14 - left) % vw) + vw) % vw
                    val y = top + (((World.hash(i, 2, 44) * vh * 1.3f + t * (14 + i % 9 * 3) - top) % vh) + vh) % vh
                    p.color = Color.argb(150, 206, 208, 196); c.drawCircle(x, y, .9f + i % 3 * .7f, p)
                }
            }
        }
    }
    private val fog = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(0f, 0f, 1f, intArrayOf(0x14B4AE9A, 0x5AB4AE9A, 0xE4A19B88.toInt(), 0xF49A9482.toInt()), floatArrayOf(0f, .34f, .82f, 1f), Shader.TileMode.CLAMP) }
    private val mist = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(0f, 0f, 1f, intArrayOf(0x88C2BCA6.toInt(), 0x50C2BCA6, 0), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP) }

    // ---- things drawn to help, rather than to be there ----

    private fun preview(c: Canvas, k: Kind, x: Float, y: Float, ok: Boolean, t: Float) {
        val a = 150 + (sin(t * 5) * 30).toInt()
        blocks.thing(Thing(k, x, y).also { it.count = 1 })?.let { put(c, it, x, y * TILT, a) }
        val r = maxOf(20f, k.radius + 6)
        box.set(x - r, (y - r) * TILT, x + r, (y + r) * TILT)
        line.strokeWidth = 2.4f; line.color = if (ok) Ink.BONE else Ink.EMBER
        for (i in 0 until 12) c.drawArc(box, i * 30f + t * 12, 17f, false, line)
        if (!ok) { c.drawLine(x - 9, y * TILT - 9, x + 9, y * TILT + 9, line); c.drawLine(x + 9, y * TILT - 9, x - 9, y * TILT + 9, line) }
    }

    /** Where a boss or hostile beast is about to land, and how far a boss trick has spread. */
    private fun omen(c: Canvas, m: Mob) {
        if (m.beast == Beast.TOLLER && m.windup > 0) {
            val k = 1 - m.windup / .95f
            box.set(m.x - 160, (m.y - 160) * TILT, m.x + 160, (m.y + 160) * TILT)
            p.color = Color.argb((40 + k * 70).toInt(), 90, 26, 16); c.drawOval(box, p)
            line.color = Ink.EMBER; line.strokeWidth = 2.5f; for (i in 0 until 16) c.drawArc(box, i * 22.5f, 13f, false, line)
        } else if (m.windup > 0 && !m.beast.boss) {
            val maxW = when (m.beast) { Beast.HOLLOW -> .7f; Beast.MITE -> .25f; else -> .45f }
            val k = (1f - m.windup / maxW).coerceIn(0f, 1f)
            val r = m.beast.radius + 32f
            box.set(m.x - r, (m.y - r) * TILT, m.x + r, (m.y + r) * TILT)
            p.color = Color.argb((28 + k * 56).toInt(), 140, 36, 20); c.drawOval(box, p)
            line.color = Color.argb((120 + k * 120).toInt(), 200, 96, 56); line.strokeWidth = 2.2f
            c.drawArc(box, -90f, 360f * k, false, line)
        }
        if (m.ring > 0) {
            val r = m.ring * 480
            line.color = Color.argb(((1 - m.ring) * 220).toInt(), 214, 203, 174)
            for (q in 0..2) { val z = r - q * 26; if (z > 0) { box.set(m.x - z, (m.y - z) * TILT, m.x + z, (m.y + z) * TILT); line.strokeWidth = 3f - q; c.drawOval(box, line) } }
        }
    }

    private fun particles(c: Canvas, s: Sim) {
        for (f in s.fx) {
            val a = (255f * (f.life / f.maxLife)).toInt().coerceIn(0, 255)
            p.color = when (f.kind) {
                FxKind.CHIP -> Color.argb(a, 134, 102, 68)
                FxKind.SPARK -> Color.argb(a, 224, 186, 112)
                FxKind.INK -> Color.argb(a, 34, 26, 22)
                FxKind.BLOOD -> Color.argb(a, 152, 54, 42)
                FxKind.LEAF -> Color.argb(a, 113, 112, 86)
                FxKind.SPLASH -> Color.argb(a, 170, 186, 172)
                FxKind.DUST -> Color.argb((a * .5f).toInt(), 194, 180, 146)
            }
            c.drawCircle(f.x, f.y * TILT - f.z, f.size * (0.45f + 0.55f * f.life / f.maxLife), p)
        }
    }

    private fun popups(c: Canvas, s: Sim) {
        for (q in s.pops) {
            val a = (255f * (1f - q.age / q.maxAge)).toInt().coerceIn(0, 255)
            val y = q.y * TILT - 68f
            popTxt.textSize = 23f
            popTxt.style = Paint.Style.STROKE; popTxt.strokeWidth = 4.5f; popTxt.color = (a shl 24) or 0x17120F
            c.drawText(q.text, q.x, y, popTxt)
            popTxt.style = Paint.Style.FILL; popTxt.color = (a shl 24) or (q.color and 0xFFFFFF)
            c.drawText(q.text, q.x, y, popTxt)
        }
    }

    /** A torn shroud, dark in the middle and pale at the hem, so it reads against both sand and water. */
    private val shroud = android.graphics.Path().apply {
        moveTo(-24f, 24f)
        cubicTo(-31f, -14f, -21f, -46f, 1f, -52f)
        cubicTo(22f, -46f, 30f, -12f, 25f, 22f)
        lineTo(15f, 9f); lineTo(9f, 33f); lineTo(1f, 13f); lineTo(-7f, 30f); lineTo(-14f, 10f); close()
    }

    private fun drawWraith(c: Canvas, w: Wraith, t: Float) {
        val solid = if (w.hurt > 0f) .65f else 1f
        c.save(); c.translate(w.x, w.y * TILT - 34f + sin(t * 3.8f + w.x * .03f) * 8f)
        pall.alpha = (solid * 255).toInt()
        c.save(); c.translate(0f, -10f); c.scale(74f, 80f); c.drawCircle(0f, 0f, 1f, pall); c.restore()
        p.color = Color.argb((solid * 240).toInt(), 18, 13, 23); c.drawPath(shroud, p)
        rim(c, w, t, solid)
        c.restore()
        if (w.hp < 36f) {
            val by = w.y * TILT + 14f
            line.strokeWidth = 4.5f; line.color = Ink.LINE; c.drawLine(w.x - 22f, by, w.x + 22f, by, line)
            line.strokeWidth = 2.2f; line.color = 0xFFB8A2D4.toInt(); c.drawLine(w.x - 22f, by, w.x - 22f + 44f * (w.hp / 36f).coerceIn(0f, 1f), by, line)
        }
    }

    /** The part of a wraith you can still make out under the tide: its scratched edge and its eyes. */
    private fun wraithInTheDark(c: Canvas, w: Wraith, t: Float, tide: Float) {
        c.save(); c.translate(w.x, w.y * TILT - 34f + sin(t * 3.8f + w.x * .03f) * 8f)
        pall.alpha = (tide * 150).toInt()
        c.save(); c.translate(0f, -10f); c.scale(74f, 80f); c.drawCircle(0f, 0f, 1f, pall); c.restore()
        rim(c, w, t, tide * if (w.hurt > 0f) .6f else .9f)
        c.restore()
    }

    private fun rim(c: Canvas, w: Wraith, t: Float, k: Float) {
        // Two passes that never quite agree, like the rest of the ink.
        line.strokeWidth = 2.4f; line.color = Color.argb((k * 235).toInt(), 189, 180, 196); c.drawPath(shroud, line)
        c.save(); c.scale(1.07f, 1.05f); c.rotate(sin(floor(t * 7) + w.x) * 2.5f)
        line.strokeWidth = 1.1f; line.color = Color.argb((k * 130).toInt(), 189, 180, 196); c.drawPath(shroud, line); c.restore()
        line.strokeWidth = 1.2f; line.color = Color.argb((k * 110).toInt(), 150, 138, 160)
        for (i in 0..3) c.drawLine(-15f + i * 8f, -4f + i % 2 * 5f, -11f + i * 8f, 9f + i % 2 * 4f, line)
        val d = if (w.faceLeft) -3f else 3f
        p.color = Color.argb((k * 255).toInt(), 236, 230, 216)
        c.drawCircle(d - 7f, -25f, 5.4f, p); c.drawCircle(d + 8f, -24f, 4.6f, p)
        p.color = Color.argb((k * 255).toInt(), 20, 14, 24)
        c.drawCircle(d * 1.5f - 7f, -25f, 1.7f, p); c.drawCircle(d * 1.5f + 8f, -24f, 1.5f, p)
    }

    /** Watching eyes at the edge of perception when Nerve drops low. */
    private fun shadowEyes(c: Canvas, s: Sim, t: Float) {
        val k = ((40f - s.nerve) / 40f).coerceIn(0f, 1f)
        val count = (2 + (k * 3).toInt()).coerceAtMost(5)
        for (i in 0 until count) {
            val blink = ((t + i * 1.7f) % 4.3f)
            if (blink < .22f) continue
            val a = i * World.TAU / count + sin(t * .18f + i) * .35f
            val dist = 250f + (i % 2) * 55f
            val ex = s.x + kotlin.math.cos(a).toFloat() * dist
            val ey = (s.y + sin(a) * dist) * TILT - 30f
            p.color = Color.argb((k * 185).toInt(), 218, 206, 236)
            c.drawCircle(ex - 5f, ey, 2.3f, p); c.drawCircle(ex + 5f, ey, 2.3f, p)
        }
    }

    /** Subtle progress and fuel rings drawn flat on the seabed underneath stations. */
    private fun groundRings(c: Canvas, s: Sim) {
        for (b in s.world.built) if (abs(b.x - s.x) < 760 && abs(b.y - s.y) < 1100) held(c, b.x, b.y) {
            val prog = when (b.kind) {
                Kind.RACK -> if (b.count > 0 && b.regrow > 0) (1f - b.regrow / 100f).coerceIn(0f, 1f) else -1f
                Kind.BARREL -> if (b.count > 0 && b.regrow > 0) (1f - b.regrow / 150f).coerceIn(0f, 1f) else -1f
                Kind.KELP_BED -> if (b.count > 0 && b.regrow > 0) (1f - b.regrow / (Sim.DAY * .9f)).coerceIn(0f, 1f) else -1f
                else -> -1f
            }
            if (prog >= 0f) {
                val r = b.kind.radius + 9f
                box.set(b.x - r, (b.y - r) * TILT, b.x + r, (b.y + r) * TILT)
                line.strokeWidth = 3f; line.color = 0x8017120F.toInt(); c.drawArc(box, 0f, 360f, false, line)
                line.color = Ink.FLAME; c.drawArc(box, -90f, 360f * prog, false, line)
            }
            if ((b.kind == Kind.FIRE || b.kind == Kind.HEARTH) && b.fuel > 0f && (b.fuel < 50f || hypot(b.x - s.x, b.y - s.y) < 200f)) {
                val maxF = if (b.kind == Kind.HEARTH) 480f else 150f
                val frac = (b.fuel / maxF).coerceIn(0f, 1f)
                val r = b.kind.radius + 12f
                box.set(b.x - r, (b.y - r) * TILT, b.x + r, (b.y + r) * TILT)
                line.strokeWidth = 3.2f; line.color = 0x7017120F.toInt(); c.drawArc(box, 0f, 360f, false, line)
                line.color = if (b.fuel < 28f) Ink.EMBER else Ink.FLAME; c.drawArc(box, -90f, 360f * frac, false, line)
            }
        }
    }

    /** Corner brackets on whatever the button will act on, dots on what is ready, a cross where you tapped. */
    private fun marks(c: Canvas, s: Sim, t: Float) {
        s.target?.let { g -> held(c, g.x, g.y) {
            val r = (g.thing?.kind?.radius ?: g.mob?.beast?.radius ?: 20f).coerceIn(20f, 70f) + 7 + sin(t * 4) * 2
            line.color = if (g.ready) 0xD8D6CBAE.toInt() else 0x80A08A70.toInt(); line.strokeWidth = 2.2f
            val y = g.y * TILT
            for (a in floatArrayOf(20f, 110f, 200f, 290f)) { box.set(g.x - r, y - r * TILT, g.x + r, y + r * TILT); c.drawArc(box, a, 50f, false, line) }
        } }
        for (b in s.world.built) if (abs(b.x - s.x) < 760 && abs(b.y - s.y) < 1100) held(c, b.x, b.y) {
            val done = when (b.kind) { Kind.RACK, Kind.BARREL, Kind.KELP_BED -> b.count > 0 && b.regrow <= 0; Kind.TRAP -> b.regrow <= 0; else -> false }
            val high = when (b.kind) { Kind.RACK -> 104f; Kind.BARREL -> 84f; Kind.TRAP -> 60f; else -> 74f }
            if (done) { val y = b.y * TILT - high + sin(t * 3 + b.x) * 3; p.color = Ink.LINE; c.drawCircle(b.x, y, 8f, p); p.color = Ink.FLAME; c.drawCircle(b.x, y, 5.6f, p) }
            // A dying fire asks for wood.
            if ((b.kind == Kind.FIRE || b.kind == Kind.HEARTH) && b.fuel > 0 && b.fuel < 26f && sin(t * 6) > 0) { val y = b.y * TILT - 74; p.color = Ink.LINE; c.drawCircle(b.x, y, 9f, p); p.color = Ink.EMBER; c.drawCircle(b.x, y, 6.4f, p) }
        }
        if (s.errandActive) { val (ex, ey) = s.errandSpot; held(c, ex, ey) { val y = ey * TILT; line.color = 0xC0D6CBAE.toInt(); line.strokeWidth = 2.4f; c.drawLine(ex - 7, y - 5, ex + 7, y + 5, line); c.drawLine(ex + 7, y - 5, ex - 7, y + 5, line) } }
    }

    /** Turns a point on the screen, in world units from its corner, into a spot on the seabed. */
    fun spotAt(s: Sim, vx: Float, vy: Float, vw: Float, vh: Float): Pair<Float, Float> {
        val (x, y) = bend.undo(vx + s.x - vw / 2, vy + s.y * TILT - vh * feet(s, vw, vh))
        return x to y / TILT
    }

    /** How far down the screen the player stands. An upright screen has room for the whole lamp already. */
    private fun feet(s: Sim, vw: Float, vh: Float) = if (vh > vw) .5f else .56f + .2f * lookUp(s)

    private fun lookUp(s: Sim): Float {
        if (s.world.cave) return 0f
        val k = (1.6f - hypot(s.x - World.MID, s.y - World.MID + 90) / 320f).coerceIn(0f, 1f)
        return k * k * (3 - 2 * k)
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
        private val CLAM = Thing(Kind.CLAM, 0f, 0f, 1)
        /** How much of the night is wash when the rest of it is strokes. */
        private const val WASH = .5f
        /** Things that are holes, or lie flat, or are themselves the light. */
        private val FLAT = setOf(Kind.DROP, Kind.FIRE, Kind.HEARTH, Kind.FLARE, Kind.GLOW, Kind.CAVE_MOUTH, Kind.CAVE_ROPE, Kind.BEDROLL, Kind.CLAY_BED, Kind.SALT_CRUST, Kind.OIL_SEEP, Kind.DRIFTWOOD, Kind.SHELLS)
        val GROUND = intArrayOf(0xFF14100D.toInt(), 0xFF928364.toInt(), 0xFF65644F.toInt(), 0xFF7E6B5D.toInt(), 0xFF6C5E4C.toInt(), 0xFF979282.toInt(), 0xFF5B5148.toInt(), 0xFF555B4C.toInt())
    }
}
