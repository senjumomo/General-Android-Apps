package com.headliners.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import com.headliners.R
import com.headliners.audio.Sound
import com.headliners.game.*
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

enum class Mode { TITLE, SELECT, FIGHT, PAUSE, OVER, MOVES, SETTINGS }
enum class Play(val title: String) { ARCADE("Arcade"), VERSUS("Versus CPU"), DUO("Two Players"), TRAINING("Training") }

/** Everything on screen. Drawn in units where the screen is 720 tall, and as wide as it happens to be. */
class GameView(ctx: Context, private val sound: Sound?, photographs: Boolean = true) : View(ctx) {
    class Hit(val id: String, val box: RectF)
    private class Ghost(val frame: Frame, val x: Float, val y: Float, val face: Int)
    private class Hands(val who: Int) { var stick = -1; var bx = 0f; var by = 0f; var kx = 0f; var ky = 0f; val down = HashMap<Int, Button>() }

    private val prefs = ctx.getSharedPreferences("headliners", 0)
    private val pen = Pen()
    private val art = Art(ctx.assets)
    private val glow = Glow(art)
    private val rig = Rig(art, glow, photographs)
    val magic = Magic(pen, glow)
    private var arena: Arena? = null
    private val poster = resources.getFont(R.font.anton)
    private val plain = resources.getFont(R.font.barlow)
    private val type = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)

    var mode = Mode.TITLE
    var play = Play.ARCADE
    var fight: Fight? = null
    var picks = arrayOf(Who.FLAG, Who.BASS)
    var picking = 0
    var place = Place.MAIN
    /** How far up the arcade bill the player is. */
    var bout = 0
    var cutout = 0f
    var onRename: ((Who) -> Unit)? = null
    var clock = 0f
    private var from = Mode.TITLE
    private var page = Who.FLAG
    private var brain: Brain? = null
    /** Plays the first side as well, so a match can be watched. */
    internal var demo: Brain? = null
    private val actors = List(2) { i -> Actor { rig.reel(picks[i], dress(i)) } }
    private val ghosts = List(2) { ArrayList<Ghost>() }
    private val frames = arrayOfNulls<Frame>(2)
    /** Seconds the two names stay up before a match, while their frames are being opened. */
    var billing = 0f
    private val shown = FloatArray(2) { 1f }
    private val hits = ArrayList<Hit>()
    private val hands = listOf(Hands(0), Hands(1))
    private var pressed: String? = null
    private var cam = Fight.WIDE / 2
    private var zoom = 1.1f
    private var hype = 0f
    private var last = 0L
    private var spare = 0f
    private var comboShown = IntArray(2)
    private var comboAge = FloatArray(2) { 9f }

    private var level get() = prefs.getInt("level", 1); set(v) = prefs.edit().putInt("level", v).apply()
    private fun on(k: String) = prefs.getBoolean(k, k != "zed")
    /** Energy blasts, beams and golden hair: only for those who switch it on. */
    private val zed get() = on("zed")
    private var zpage = false
    fun nameOf(w: Who) = prefs.getString("name_$w", null) ?: w.title
    fun setName(w: Who, n: String) { prefs.edit().putString("name_$w", n.trim().ifEmpty { w.title }).apply(); invalidate() }

    init { isFocusable = true; isFocusableInTouchMode = true; settle() }

    private fun settle() { sound?.let { it.effects = on("sound"); it.music = on("music"); it.hush = mode != Mode.FIGHT; it.tune = if (mode == Mode.TITLE || mode == Mode.SELECT) 0 else place.ordinal } }

    private val u get() = height / 720f
    private val wide get() = width / u
    private val edge get() = 34f + cutout / u

    // ---- time ----

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime(); val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.1f); last = now
        advance(dt); render(c)
        postInvalidateOnAnimation()
    }

    fun advance(dt: Float) {
        clock += dt
        if (mode != Mode.FIGHT) { spare = 0f; return }
        val g = fight ?: return
        if (billing > 0f || !loaded) { billing -= dt; spare = 0f; return }
        val slow = if (g.stage == Stage.KO && g.clock < 45 && g.winner >= 0) .4f else 1f
        spare += dt * slow * 60
        while (spare >= 1f) { spare -= 1f; tick(g); if (mode != Mode.FIGHT) return }
    }

    /** Both sides may pick the same person, so the second one changes clothes. */
    private fun dress(i: Int) = if (i == 1 && picks[0] == picks[1]) 1 else 0
    private val loaded get() = (0..1).all { rig.ready(picks[it], dress(it)) }

    fun tick(g: Fight) {
        feed(g); brain?.step(g); demo?.step(g)
        g.step()
        for (e in g.events) { magic.on(e); sound?.play(e); buzz(e) }
        g.events.clear()
        if (g.showT == 0) for (p in g.f) {
            val i = p.index
            if (g.freeze == 0) { actors[i].follow(p); magic.trail(p); if (sound != null) for (n in 1..7) rig.soon(actors[i].next(n)) } else actors[i].settle()
            val hp = p.hp.toFloat() / p.who.hp; if (p.act !in Fight.STUNNED || hp > shown[i]) shown[i] += (hp - shown[i]) * .09f
            val trail = p.act == Act.DASH || (p.move?.let { it.rank == 1 && it.shot == null && it.dmg > 0 && p.phase == 1 } == true)
            frames[i] = actors[i].frame()
            if (trail && g.ticks % 3 == 0) ghosts[i] += Ghost(frames[i]!!, p.x, p.y, p.face)
            if (ghosts[i].size > 3 || (!trail && g.ticks % 3 == 0 && ghosts[i].isNotEmpty())) ghosts[i].removeAt(0)
            if (p.combo > 1) { comboShown[i] = p.combo; comboAge[i] = 0f } else comboAge[i] += 1 / 60f
        }
        magic.step()
        hype += ((if (g.stage == Stage.KO || g.f.any { it.act in Fight.STUNNED }) 1f else .25f) - hype) * .04f
        if (g.stage == Stage.KO && g.clock > 95 || g.stage == Stage.OVER) if (g.ticks % 3 == 0) magic.paper(cam + (Math.random().toFloat() - .5f) * wide, 640f)
        val (a, b) = g.f; val want = if (g.showing >= 0) g.f[g.showing].x else (a.x + b.x) / 2; val z = if (g.showing >= 0) 1.5f else (wide / (abs(a.x - b.x) + 560f)).coerceIn(.55f, if (g.shots.any { it.kind == ShotKind.BOMB } || g.f.any { it.move?.id == "bomb" }) .78f else 1.24f)
        zoom += (z - zoom) * .09f; cam += (want - cam) * .14f
        val half = wide / 2 / zoom; cam = if (half * 2 >= Fight.WIDE) Fight.WIDE / 2 else cam.coerceIn(half, Fight.WIDE - half)
        sound?.hot = g.f.any { it.hp < it.who.hp * .3f }
        if (g.stage == Stage.OVER && g.clock > 60) { go(Mode.OVER) }
    }

    private fun buzz(e: Event) {
        val ms = when (e.sfx) { Sfx.HEAVY, Sfx.COUNTER, Sfx.CLASH -> 24L; Sfx.RAY, Sfx.GOLDEN -> 60L; Sfx.JAB -> 9L; Sfx.KO -> 90L; Sfx.SUPER -> 45L; else -> return }
        if (!on("buzz") || sound == null) return
        val v = context.getSystemService(Vibrator::class.java) ?: return
        if (v.hasVibrator()) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    // ---- getting about ----

    private fun go(m: Mode) { mode = m; hits.clear(); hands.forEach { it.stick = -1; it.down.clear() }; kiKey = false; fight?.f?.forEach { it.pad.clear() }; settle() }

    fun start() {
        if (play == Play.ARCADE) { val rest = Who.entries.filter { it != picks[0] }; picks[1] = if (bout < 2) rest[bout] else picks[0]; place = Place.entries[bout % 3] }
        val g = Fight(picks[0], picks[1], (System.nanoTime() and 0xFFFF).toInt(), play == Play.TRAINING, zed)
        fight = g; magic.cast(picks[0], picks[1])
        brain = when (play) { Play.ARCADE -> Brain(1, minOf(5, level + bout), g.seed); Play.VERSUS -> Brain(1, level * 2, g.seed); else -> null }
        for (i in 0..1) { actors[i].reset(); ghosts[i].clear(); shown[i] = 1f; comboAge[i] = 9f; frames[i] = null }
        if (sound != null) { rig.fetch((0..1).map { picks[it] to dress(it) }); billing = 1.6f }
        magic.clear(); cam = Fight.WIDE / 2; zoom = 1.24f; go(Mode.FIGHT)
    }

    /** False when there is nowhere further back to go. */
    fun back(): Boolean {
        when (mode) {
            Mode.TITLE -> return false
            Mode.SELECT -> if (picking == 1) picking = 0 else go(Mode.TITLE)
            Mode.FIGHT -> go(Mode.PAUSE)
            Mode.PAUSE -> go(Mode.FIGHT)
            Mode.OVER -> go(Mode.TITLE)
            Mode.MOVES, Mode.SETTINGS -> go(from)
        }
        return true
    }

    fun suspendGame() { if (mode == Mode.FIGHT) go(Mode.PAUSE); last = 0L }

    fun press(id: String) {
        val (k, v) = (id + ":").split(":")
        sound?.play(Event(Sfx.BLOCK, 0f, 0f))
        when (k) {
            "play" -> { play = Play.valueOf(v); picking = 0; bout = 0; go(Mode.SELECT) }
            "pick" -> { picks[picking] = Who.valueOf(v); if (sound != null && picking == 0) rig.fetch(listOf(picks[0] to 0)); if (picking == 1 || play == Play.ARCADE) start() else picking = 1 }
            "place" -> place = Place.valueOf(v)
            "rename" -> onRename?.invoke(Who.valueOf(v))
            "moves" -> { from = mode; page = fight?.takeIf { mode == Mode.PAUSE }?.f?.get(0)?.who ?: page; go(Mode.MOVES) }
            "page" -> page = Who.valueOf(v)
            "settings" -> { from = mode; go(Mode.SETTINGS) }
            "back" -> back()
            "pause" -> go(Mode.PAUSE)
            "resume" -> go(Mode.FIGHT)
            "again" -> start()
            "next" -> { bout++; start() }
            "title" -> { fight = null; go(Mode.TITLE) }
            "select" -> { fight = null; picking = 0; bout = 0; go(Mode.SELECT) }
            "level" -> level = v.toInt()
            "sound", "music", "buzz", "zed" -> { prefs.edit().putBoolean(k, !on(k)).apply(); settle(); if (k == "zed") fight?.let { g -> g.zed = zed; if (!zed) g.f.forEach { it.golden = 0 } } }
            "zpage" -> zpage = !zpage
        }
    }

    // ---- hands ----

    private val duo get() = play == Play.DUO
    private fun spots(i: Int): List<Pair<Button, FloatArray>> {
        val right = if (duo && i == 0) wide / 2 - 30 else wide - edge
        val z = if (duo) .8f else 1f
        return listOf(Button.PUNCH to floatArrayOf(right - 212 * z, 520f, 62 * z), Button.KICK to floatArrayOf(right - 76 * z, 462f, 62 * z), Button.SPECIAL to floatArrayOf(right - 66 * z, 616f, 66 * z), Button.GRAB to floatArrayOf(right - 196 * z, 652f, 50 * z), Button.SUPER to floatArrayOf(right - 82 * z, 316f, 66 * z)) + if (zed) listOf(Button.KI to floatArrayOf(right - 222 * z, 378f, 56 * z)) else emptyList()
    }
    private fun home(i: Int) = if (i == 0) edge + 130 else wide / 2 + 150
    private fun side(x: Float) = if (duo && x > wide / 2) 1 else 0

    private fun feed(g: Fight) {
        for (h in hands) { if (h.who == 1 && !duo) continue
            val p = g.f[h.who].pad; p.charging = Button.KI in h.down.values || (h.who == 0 && kiKey)
            if (h.stick >= 0) { val dx = h.kx - h.bx; val dy = h.by - h.ky; val d = hypot(dx, dy); if (d < 20) { p.x = 0f; p.y = 0f } else { p.x = dx / d; p.y = dy / d; if (abs(p.x) < .36f) p.x = 0f; if (abs(p.y) < .5f) p.y = 0f } }
            else if (h.who == 0 && keys.isNotEmpty()) { p.x = (if (1 in keys) 1f else 0f) - (if (-1 in keys) 1f else 0f); p.y = (if (2 in keys) 1f else 0f) - (if (-2 in keys) 1f else 0f) }
            else { p.x = 0f; p.y = 0f } }
    }

    private val keys = HashSet<Int>()
    private var kiKey = false
    private fun isKi(code: Int) = code == KeyEvent.KEYCODE_BUTTON_L1 || code == KeyEvent.KEYCODE_U
    private fun key(code: Int) = when (code) { KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> -1; KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> 1; KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> 2; KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> -2; else -> 0 }

    /** A controller or keyboard works too, during a fight. */
    override fun onKeyDown(code: Int, e: KeyEvent): Boolean {
        val g = fight; if (mode != Mode.FIGHT || g == null) return super.onKeyDown(code, e)
        val d = key(code); if (d != 0) { keys += d; return true }
        val b = when (code) { KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_J -> Button.PUNCH; KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_K -> Button.KICK; KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_L -> Button.SPECIAL; KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_I -> Button.GRAB; KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_O -> Button.SUPER; KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_U -> Button.KI; KeyEvent.KEYCODE_BUTTON_START -> { press("pause"); return true }; else -> return super.onKeyDown(code, e) }
        if (b == Button.KI) { if (!zed) return true; kiKey = true }
        if (e.repeatCount == 0) g.f[0].pad.press(b); return true
    }
    override fun onKeyUp(code: Int, e: KeyEvent): Boolean { if (isKi(code)) kiKey = false; val d = key(code); if (d != 0 && keys.remove(d)) return true; return super.onKeyUp(code, e) }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex; val id = e.getPointerId(i); val x = e.getX(i) / u; val y = e.getY(i) / u
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (billed) { billing = 0f; return true }
                pressed = hits.lastOrNull { it.box.contains(x, y) }?.id
                if (pressed == null && mode == Mode.FIGHT) touch(id, x, y)
            }
            MotionEvent.ACTION_MOVE -> for (h in hands) if (h.stick >= 0) { val k = e.findPointerIndex(h.stick); if (k >= 0) { h.kx = e.getX(k) / u; h.ky = e.getY(k) / u
                val d = hypot(h.kx - h.bx, h.ky - h.by); if (d > 92) { h.bx = h.kx - (h.kx - h.bx) / d * 92; h.by = h.ky - (h.ky - h.by) / d * 92 } } }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> { lift(id); val p = pressed; pressed = null; if (p != null && hits.lastOrNull { it.box.contains(x, y) }?.id == p) { press(p); invalidate() } }
            MotionEvent.ACTION_CANCEL -> { pressed = null; hands.forEach { it.stick = -1; it.down.clear() } }
        }
        return true
    }

    private fun lift(id: Int) { for (h in hands) { if (h.stick == id) h.stick = -1; h.down.remove(id) } }

    private fun touch(id: Int, x: Float, y: Float) {
        val g = fight ?: return; val s = side(x); val h = hands[s]
        val near = spots(s).filter { it.first != Button.SUPER || g.f[s].meter >= 100f }.minByOrNull { hypot(it.second[0] - x, it.second[1] - y) / it.second[2] }!!
        if (hypot(near.second[0] - x, near.second[1] - y) < near.second[2] * 1.35f) { h.down[id] = near.first; g.f[s].pad.press(near.first); return }
        val from = if (s == 0) 0f else wide / 2; val span = if (duo) wide * .27f else wide * .45f
        if (x < from + span && y > 200 && h.stick < 0) { h.stick = id; h.bx = x; h.by = y; h.kx = x; h.ky = y }
    }

    fun buttons(): List<Hit> = hits
    private val billed get() = mode == Mode.FIGHT && (billing > 0f || (sound != null && !loaded))

    // ---- drawing ----

    fun render(c: Canvas) {
        hits.clear()
        c.save(); c.scale(u, u)
        when (mode) {
            Mode.TITLE -> title(c)
            Mode.SELECT -> select(c)
            Mode.FIGHT -> if (billed) bill(c) else { scene(c); hud(c); pads(c); words(c) }
            Mode.PAUSE -> { scene(c); hud(c); veil(c, .72f); pause(c) }
            Mode.OVER -> { backdrop(c); over(c) }
            Mode.MOVES -> moves(c)
            Mode.SETTINGS -> settings(c)
        }
        c.restore()
    }

    private fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, col: Int, align: Paint.Align = Paint.Align.LEFT, big: Boolean = false, max: Float = 0f): Float {
        type.typeface = if (big) poster else plain; type.textSize = size; type.textAlign = align; type.color = col; type.textSkewX = if (big) -.14f else 0f; type.style = Paint.Style.FILL
        val w = type.measureText(s); if (max > 0 && w > max) type.textSize = size * max / w
        c.drawText(s, x, y, type); return minOf(w, if (max > 0) max else w)
    }

    /** Big lettering, lit from above, with a soft shadow. */
    private fun shout(c: Canvas, s: String, x: Float, y: Float, size: Float, col: Int, align: Paint.Align = Paint.Align.CENTER, max: Float = 0f) {
        type.typeface = poster; type.textSize = size; type.textAlign = align; type.textSkewX = -.14f; type.style = Paint.Style.FILL
        val w = type.measureText(s); if (max > 0 && w > max) type.textSize = size * max / w
        val h = type.textSize; type.color = 0xFF05060C.toInt(); type.setShadowLayer(h * .14f, 0f, h * .05f, 0xE005060C.toInt()); c.drawText(s, x, y, type); type.clearShadowLayer()
        type.color = -1; type.shader = LinearGradient(0f, y - h * .84f, 0f, y + h * .02f, intArrayOf(mix(col, -1, .55f), col, mix(col, INK, .34f)), floatArrayOf(0f, .52f, 1f), Shader.TileMode.CLAMP); c.drawText(s, x, y, type); type.shader = null
    }

    private val slab = android.graphics.Path()
    private fun slant(l: Float, t: Float, r: Float, b: Float, k: Float = .14f) = slab.apply { rewind(); val d = (b - t) * k; moveTo(l + d, t); lineTo(r + d, t); lineTo(r, b); lineTo(l, b); close() }
    private val shades = HashMap<Triple<Int, Int, Int>, LinearGradient>()
    /** Fills the last slab from [top] to [low]. */
    private fun sheen(c: Canvas, t: Float, b: Float, top: Int, low: Int) { pen.fill.color = -1; pen.fill.shader = shades.getOrPut(Triple(top, low, (t * 8192 + b).toInt())) { LinearGradient(0f, t, 0f, b, top, low, Shader.TileMode.CLAMP) }; c.drawPath(slab, pen.fill); pen.fill.shader = null }

    private fun button(c: Canvas, id: String, s: String, l: Float, t: Float, w: Float, h: Float = 78f, main: Boolean = false, chosen: Boolean = false, size: Float = 36f) {
        hits += Hit(id, RectF(l, t, l + w, t + h)); val hot = pressed == id; val lit = main || chosen || hot
        slant(l, t, l + w - h * .14f, t + h)
        if (lit) sheen(c, t, t + h, if (hot) -1 else 0xFFFFE2A0.toInt(), if (hot) SUN else 0xFFE79A2A.toInt()) else { sheen(c, t, t + h, 0xD0262C40.toInt(), 0xD00B0D16.toInt()); pen.line(c, slab, fade(PAPER, .2f), 1.4f) }
        text(c, s, l + w / 2, t + h / 2 + size * .37f, size, if (lit) INK else PAPER, Paint.Align.CENTER, big = true, max = w - 40)
    }

    private fun veil(c: Canvas, a: Float) = pen.rect(c, 0f, 0f, wide, 720f, fade(INK, a))
    private fun stage(): Arena = arena?.takeIf { it.place == place } ?: run { arena = null; art.drop("stages/"); Arena(place, pen, glow, art) }.also { arena = it }

    private fun wash(c: Canvas, l: Float, t: Float, r: Float, b: Float, x0: Float, y0: Float, x1: Float, y1: Float, a: Int, z: Int) { pen.fill.color = -1; pen.fill.shader = LinearGradient(x0, y0, x1, y1, a, z, Shader.TileMode.CLAMP); c.drawRect(l, t, r, b, pen.fill); pen.fill.shader = null }

    /** A fighter waiting in a menu, breathing. */
    private fun body(c: Canvas, w: Who, x: Float, y: Float, size: Float, face: Int, alt: Boolean = false, i: Int = w.ordinal, gold: Boolean = false) {
        val z = size * .93f; glow.dark(c, x - 4 * z * face, y - 2 * z, 112f * z, 15f * z, .95f); val b = sin(clock * 2.5f + i * 1.7f) * .0045f
        c.save(); c.translate(x, y); c.scale(z * face * (1 - b * .5f), z * (1 + b)); val d = if (alt) 1 else 0; rig.draw(c, w, rig.still(w, d), d, clock + i, gold = gold); c.restore()
    }
    private fun face(c: Canvas, w: Who, x: Float, y: Float, z: Float, dir: Int, gold: Boolean = false) { c.save(); c.translate(x, y); c.scale(z * dir, z); rig.head(c, w, gold = gold); c.restore() }
    /** Dark corners, as a lens would have them. */
    private fun lens(c: Canvas) { pen.fill.color = -1; pen.fill.shader = corners ?: RadialGradient(wide / 2, 330f, wide * .62f, intArrayOf(fade(INK, 0f), fade(0xFF05060C.toInt(), .1f), fade(0xFF05060C.toInt(), .66f)), floatArrayOf(.45f, .66f, 1f), Shader.TileMode.CLAMP).also { corners = it }; c.drawRect(0f, 0f, wide, 720f, pen.fill); pen.fill.shader = null }
    private var corners: RadialGradient? = null
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { corners = null }

    private fun title(c: Canvas) {
        if (place != Place.MAIN) place = Place.MAIN
        c.save(); c.translate(wide / 2, 0f); stage().draw(c, Fight.WIDE / 2 + sin(clock * .2f) * 60, wide, clock, .5f); c.restore()
        wash(c, 0f, 0f, wide * .66f, 720f, 0f, 0f, wide * .66f, 0f, fade(0xFF05060C.toInt(), .92f), fade(0xFF05060C.toInt(), 0f))
        val gap = minOf(250f, (wide - 640) / 2.3f); val z = minOf(2.02f, gap / 100f); val right = wide - edge - 96 * z
        glow.draw(c, right - gap, 380f, gap * 1.9f, 420f, 0xFF9DBBFF.toInt(), .34f)
        body(c, Who.FLAG, right - gap * 2, 684f, z, 1); body(c, Who.RED, right, 684f, z, -1); body(c, Who.BASS, right - gap, 698f, z * 1.03f, 1)
        lens(c)
        val l = edge + 14
        shout(c, "HEADLINERS", l, 150f, 138f, PAPER, Paint.Align.LEFT, max = wide * .46f)
        val row = 86f; Play.entries.forEachIndexed { i, p -> button(c, "play:$p", p.title.uppercase(), l, 208f + i * (row + 12), 380f, row, main = i == 0, size = 42f) }
        button(c, "moves", "MOVES", l, 612f, 184f, 74f, size = 30f); button(c, "settings", "SETTINGS", l + 196, 612f, 184f, 74f, size = 30f)
    }

    private fun backdrop(c: Canvas) { c.save(); c.translate(wide / 2, 0f); stage().draw(c, Fight.WIDE / 2, wide, clock, .2f); c.restore(); veil(c, .74f) }

    private fun select(c: Canvas) {
        backdrop(c)
        val l = edge; val arcade = play == Play.ARCADE
        button(c, "back", "BACK", l, 22f, 130f, 72f, size = 28f)
        val who = if (picking == 0) (if (duo) "PLAYER 1, " else "") else if (duo) "PLAYER 2, " else ""
        text(c, if (picking == 1 && !duo) "PICK YOUR OPPONENT" else "${who}PICK YOUR FIGHTER", wide / 2 + 40, 78f, 52f, PAPER, Paint.Align.CENTER, big = true, max = wide - 2 * l - 330)
        val top = 118f; val bottom = if (arcade) 694f else 600f; val w = (wide - 2 * l - 48) / 3
        for ((i, f) in Who.entries.withIndex()) {
            val x = l + i * (w + 24); val slim = w < 380; val hot = pressed == "pick:$f"; val taken = picking == 1 && picks[0] == f
            hits += Hit("pick:$f", RectF(x, top, x + w, bottom))
            c.save(); slant(x + 8, top, x + w - 24, bottom, .05f); sheen(c, top, bottom, 0xF0161A28.toInt(), 0xF0070810.toInt()); c.clipPath(slab)
            glow.draw(c, x + w * .5f, top + 170, w * .78f, 330f, mix(TINT[i], -1, .2f), if (hot) .95f else .62f); glow.pic(c, "beam", x + w * .5f, top + 210, w * .62f, 300f, -1, .3f); glow.draw(c, x + w * .48f, bottom - 40, w * .62f, 60f, TINT[i], .5f)
            body(c, f, x + w * .46f, bottom + (if (slim) 30 else 74), (if (hot) 2.02f else 1.94f) * (bottom - top) / 520f * (if (slim) .82f else 1f), if (i == 2) -1 else 1, alt = taken)
            wash(c, x, bottom - 210, x + w + 40, bottom, 0f, bottom - 210, 0f, bottom - 40, fade(0xFF05060C.toInt(), 0f), fade(0xFF05060C.toInt(), .94f))
            c.restore()
            slant(x + 8, top, x + w - 24, bottom, .05f); pen.line(c, slab, if (hot) SUN else fade(PAPER, .3f), if (hot) 4f else 1.6f)
            shout(c, nameOf(f).uppercase(), x + 34, bottom - 54, 54f, PAPER, Paint.Align.LEFT, max = w - if (slim) 74 else 190)
            text(c, f.style, x + 34, bottom - 20, 26f, 0xFFD9C7A0.toInt())
            button(c, "rename:$f", "RENAME", x + w - 142, if (slim) top + 12 else bottom - 78, 112f, 64f, size = 22f)
            if (taken) text(c, if (duo) "P1" else "YOU", x + 40, top + 48, 34f, PAPER, big = true)
        }
        if (!arcade) { val pw = (wide - 2 * l - 48) / 3; Place.entries.forEachIndexed { i, p -> button(c, "place:$p", p.title.uppercase(), l + i * (pw + 24), 622f, pw - 14, 74f, chosen = place == p, size = 32f) } }
    }

    private fun scene(c: Canvas) {
        val g = fight ?: return
        val sx = sin(clock * 91f) * magic.shake; val sy = sin(clock * 77f + 1) * magic.shake * .7f
        c.save(); c.translate(wide / 2 + sx, Arena.FLOOR + sy); val bz = maxOf(1f, zoom)
        c.save(); c.scale(bz, bz); c.translate(0f, -Arena.FLOOR); stage().draw(c, cam, wide / bz, clock, hype, zoom / bz); c.restore()
        if (g.showing >= 0) { pen.rect(c, -wide, -1200f, wide, 400f, fade(0xFF05060C.toInt(), .66f)) }
        c.scale(zoom, zoom); c.translate(-cam, 34f)
        val now = Array(2) { i -> frames[i] ?: actors[i].frame() }
        if (place.gloss > 0) for (p in g.f) if (!p.gone) { c.save(); c.translate(p.x, p.y + 3); c.scale(p.face.toFloat(), -1f); rig.draw(c, p.who, now[p.index], dress(p.index), clock, p.vx * p.face, place.gloss * (1 - p.y / 500).coerceIn(.2f, 1f), prop = false, gold = p.golden > 0); c.restore() }
        for (p in g.f) if (!p.gone) { val k = (1 - p.y / 900).coerceIn(.2f, 1f); val x = p.x + now[p.index].v[0] * p.face * .4f; glow.dark(c, x, 1f, 128f * k, 19f * k, .85f); glow.dark(c, x, 1f, 70f * k, 9f * k, .7f) }
        val order = if (g.f[0].act == Act.ATTACK || g.f[1].act in Fight.STUNNED) intArrayOf(1, 0) else intArrayOf(0, 1)
        for (s in g.shots) if (s.kind == ShotKind.BUCKET) magic.shot(c, s, rig, dress(s.owner), clock)
        for (p in g.f) magic.aura(c, p, clock)
        for (i in order) { val p = g.f[i]; val d = dress(i); if (p.gone) continue; val gold = p.golden > 0
            if (p.meter >= 100f && g.stage == Stage.FIGHT) glow.draw(c, p.x, -p.y - 140, 190f, 260f, 0xFFFF9A2E.toInt(), .3f + .1f * sin(clock * 8))
            ghosts[i].forEachIndexed { n, q -> c.save(); c.translate(q.x, -q.y); c.scale(q.face.toFloat(), 1f); rig.draw(c, p.who, q.frame, d, clock, 0f, .12f + n * .08f, false, gold = gold); c.restore() }
            val jolt = if (g.freeze > 0 && p.act in Fight.STUNNED) sin(clock * 160f) * 5f else 0f
            c.save(); c.translate(p.x + jolt, -p.y); c.scale(p.face.toFloat(), 1f)
            actors[i].before?.let { rig.draw(c, p.who, it, d, clock, 0f, actors[i].fading * .2f, prop = false, face = false) }
            rig.draw(c, p.who, now[i], d, clock, p.vx * p.face, if (p.invulnerable > 0 && p.act == Act.RISE && g.ticks % 6 < 3) .5f else 1f, prop = !(p.move?.id == "toss" && p.phase == 1) && p.move?.id !in EMPTY, gold = gold)
            if (p.move?.id == "whip" && p.phase >= 1 && p.t < 30) { val k = minOf(1f, (p.t - 12) / 2f) * (if (p.phase == 2) maxOf(0f, 1 - (p.t - 19) / 11f) else 1f); val h = now[i].v; rig.ribbon(c, h[3], -h[4], maxOf(h[3], 122f) + 205f * k, -178f + 14 * sin(clock * 20), 74f, clock * 2, 1.1f) }
            c.restore()
        }
        fun palms(p: Fighter): Pair<Float, Float> { val v = now[p.index].v; val one = p.move?.id == "cannon"; return p.x + p.face * (if (one) v[3] else (v[3] + v[5]) / 2) to -p.y - (if (one) v[4] else (v[4] + v[6]) / 2) }
        for (p in g.f) if (p.act == Act.ATTACK && !p.gone) { val v = now[p.index].v
            // Final Flash starts as a light in either hand, and the two become one as they come together.
            if (p.move?.id == "flash" && abs(v[3] - v[5]) > 60f) { for (h in intArrayOf(3, 5)) magic.gather(c, p, p.x + p.face * v[h], -p.y - v[h + 1] - 14, clock, .62f) } else { val (x, y) = palms(p); magic.gather(c, p, x, y, clock) } }
        for (s in g.shots) if (s.kind == ShotKind.RAY && g.f[s.owner].move === s.by) { val (x, y) = palms(g.f[s.owner]); magic.ray(c, s, x + s.dir * 26, y, g.clash?.x, clock) }
        g.clash?.let { magic.meeting(c, it.x, -(it.a.y + it.b.y) / 2, clock) }
        for (s in g.shots) if (s.kind != ShotKind.BUCKET) magic.shot(c, s, rig, 0, clock)
        magic.draw(c, clock)
        c.restore(); lens(c)
        if (magic.flash > .02f) pen.rect(c, 0f, 0f, wide, 720f, fade(-1, magic.flash))
    }

    private val shadeTop = android.graphics.LinearGradient(0f, 0f, 0f, 190f, fade(INK, .82f), fade(INK, 0f), android.graphics.Shader.TileMode.CLAMP)
    private fun hud(c: Canvas) {
        pen.fill.shader = shadeTop; c.drawRect(0f, 0f, wide, 190f, pen.fill); pen.fill.shader = null
        val g = fight ?: return; val mid = wide / 2
        for (p in g.f) { val s = if (p.index == 0) -1 else 1; val out = if (p.index == 0) edge + 96 else wide - edge - 96; val inner = mid + s * 62
            fun bar(k: Float, t: Float, b: Float, top: Int, low: Int, x: Float = out) { val e = inner + (x - inner) * k.coerceIn(0f, 1f); if (abs(e - inner) > 1) { slant(minOf(e, inner), t, maxOf(e, inner), b, .3f * -s); sheen(c, t, b, top, low) } }
            slant(minOf(out, inner) - 3, 25f, maxOf(out, inner) + 3, 57f, .3f * -s); sheen(c, 25f, 57f, 0xE005060C.toInt(), 0xE0161A28.toInt()); pen.line(c, slab, fade(PAPER, .42f), 1.4f)
            val k = p.hp.toFloat() / p.who.hp; bar(shown[p.index], 29f, 53f, 0xFFFFFFFF.toInt(), 0xFFC9CCD8.toInt()); if (k < .3f) bar(k, 29f, 53f, 0xFFFF8A70.toInt(), 0xFFB81E1E.toInt()) else bar(k, 29f, 53f, 0xFFFFE7A6.toInt(), 0xFFDE8A1E.toInt())
            val far = inner + (out - inner) * .62f; val full = p.meter >= 100f
            slant(minOf(far, inner) - 2, 65f, maxOf(far, inner) + 2, 78f, .3f * -s); pen.fill(c, slab, 0xD005060C.toInt()); pen.line(c, slab, fade(PAPER, .28f), 1.1f)
            if (p.meter > 1) { if (full) glow.bar(c, minOf(far, inner), 58f, maxOf(far, inner), 85f, ICY, .5f + .3f * sin(clock * 10)); bar(p.meter / 100f, 67f, 76f, if (full) -1 else 0xFFA8DCFF.toInt(), if (full) 0xFF9ADCFF.toInt() else 0xFF2E7FD0.toInt(), far) }
            text(c, nameOf(p.who), out, 88f, 27f, PAPER, if (s < 0) Paint.Align.LEFT else Paint.Align.RIGHT, max = abs(out - far) - 14)
            for (n in 0..1) { val x = inner + s * (12 + n * 26); val on = p.rounds > n; if (on) glow.draw(c, x, 100f, 22f, 22f, SUN, .8f); pen.dot(c, x, 100f, 6.5f, if (on) 0xFFFFE2A0.toInt() else 0xC005060C.toInt()); pen.line.color = fade(PAPER, .5f); pen.line.strokeWidth = 1.3f; c.drawCircle(x, 100f, 7f, pen.line) }
            val hx = if (s < 0) edge + 42 else wide - edge - 42; pen.dot(c, hx, 60f, 47f, 0xFF0A0C15.toInt()); glow.draw(c, hx, 50f, 47f, 47f, TINT[p.who.ordinal], .8f)
            c.save(); slab.rewind(); slab.addCircle(hx, 60f, 46f, android.graphics.Path.Direction.CW); c.clipPath(slab); face(c, p.who, hx, 66f, 1.06f, -s, p.golden > 0); c.restore(); pen.line.color = if (k < .3f) 0xFFFF6A5A.toInt() else fade(PAPER, .75f); pen.line.strokeWidth = 2f; c.drawCircle(hx, 60f, 47f, pen.line)
            val o = g.other(p); val i = o.index
            if (comboAge[i] < .9f) { val x = if (s < 0) edge + 20 else wide - edge - 20; val al = if (s < 0) Paint.Align.LEFT else Paint.Align.RIGHT; shout(c, "${comboShown[i]} HITS", x, 206f, 64f, SUN, al) }
        }
        if (g.training) text(c, "TRAINING", mid, 58f, 26f, PAPER, Paint.Align.CENTER, big = true) else shout(c, "${(g.time + 59) / 60}", mid, 66f, 56f, if (g.time < 600) 0xFFFF6A5A.toInt() else PAPER)
        if (mode == Mode.FIGHT) { hits += Hit("pause", RectF(mid - 44, 84f, mid + 44, 164f)); pen.dot(c, mid, 122f, 26f, fade(INK, .5f)); pen.line.color = fade(PAPER, .3f); pen.line.strokeWidth = 1.3f; c.drawCircle(mid, 122f, 26f, pen.line); for (k in intArrayOf(-1, 1)) pen.rect(c, mid + k * 7 - 3.5f, 111f, mid + k * 7 + 3.5f, 133f, PAPER) }
    }

    private fun pads(c: Canvas) {
        val g = fight ?: return
        for (i in 0..(if (duo) 1 else 0)) { val h = hands[i]; val held = h.stick >= 0
            val x = if (held) h.bx else home(i); val y = if (held) h.by else 574f
            pen.dot(c, x, y, 96f, fade(INK, .26f)); pen.line.color = fade(PAPER, if (held) .6f else .3f); pen.line.strokeWidth = 1.8f; c.drawCircle(x, y, 96f, pen.line)
            val d = maxOf(1f, hypot(h.kx - h.bx, h.ky - h.by)); val r = minOf(62f, d); val kx = if (held) x + (h.kx - h.bx) / d * r else x; val ky = if (held) y + (h.ky - h.by) / d * r else y
            pen.dot(c, kx, ky, 42f, fade(0xFF8E97B4.toInt(), if (held) .7f else .36f)); glow.draw(c, kx, ky - 14, 40f, 30f, -1, if (held) .4f else .2f); pen.line.color = fade(PAPER, .5f); c.drawCircle(kx, ky, 42f, pen.line)
            for ((b, q) in spots(i)) { val on = b in h.down.values
                if (b == Button.SUPER) { if (g.f[i].meter < 100f) continue; glow.draw(c, q[0], q[1], q[2] * 1.9f, q[2] * 1.9f, SUN, .6f + .3f * sin(clock * 8)) }
                val col = when (b) { Button.PUNCH -> 0xFFE8483C.toInt(); Button.KICK -> 0xFF2C7BE0.toInt(); Button.SPECIAL -> 0xFF1E9E5E.toInt(); Button.GRAB -> 0xFF5B6078.toInt(); Button.SUPER -> SUN; Button.KI -> 0xFF21C4F0.toInt() }
                pen.dot(c, q[0], q[1], q[2], fade(mix(col, INK, .62f), .72f)); glow.draw(c, q[0], q[1] + q[2] * .35f, q[2] * .98f, q[2] * .75f, col, if (on) 1f else .62f); if (on) glow.draw(c, q[0], q[1], q[2] * 1.5f, q[2] * 1.5f, col, .8f); pen.line.color = fade(mix(col, -1, .55f), if (on) 1f else .7f); pen.line.strokeWidth = if (on) 3f else 1.8f; c.drawCircle(q[0], q[1], q[2], pen.line)
                text(c, b.name, q[0], q[1] + 10, 28f * q[2] / 62f, -1, Paint.Align.CENTER, big = true, max = q[2] * 1.5f) }
        }
        if (duo) pen.stroke(c, wide / 2, 440f, wide / 2, 710f, fade(PAPER, .25f), 3f)
    }

    private fun words(c: Canvas) {
        val g = fight ?: return; val mid = wide / 2
        if (g.showing >= 0) { // The cut-in: a slab, a face and the name of what is coming.
            val p = g.f[g.showing]; val t = 48 - g.showT; val k = 1 - (1 - minOf(1f, t / 9f)).let { it * it }; val s = if (p.index == 0) 1 else -1
            val out = if (g.showT < 7) (7 - g.showT) / 7f else 0f; val off = -s * (1 - k) * wide + s * out * wide
            val tint = TINT[p.who.ordinal]
            c.save(); c.translate(off, 0f); c.save(); slab.rewind(); slab.moveTo(-200f, 262f); slab.lineTo(wide + 200, 206f); slab.lineTo(wide + 200, 506f); slab.lineTo(-200f, 562f); slab.close(); sheen(c, 210f, 560f, mix(tint, INK, .42f), 0xFF06070E.toInt()); c.clipPath(slab)
            val fx = if (s > 0) wide * .24f else wide * .76f; glow.draw(c, fx, 390f, wide * .42f, 300f, mix(tint, -1, .25f), .95f)
            for (i in 0..19) { val x = ((i * 173f + clock * (1500 + i % 5 * 260) * s) % (wide + 700) + wide + 700) % (wide + 700) - 350; val y = 226f + i * 17; glow.streak(c, x, y, -s * (260f + i % 4 * 90), s * 10f, 2f + i % 3 * 2, mix(tint, -1, .7f), .55f) }
            body(c, p.who, fx - s * 30, 1096f, 2.95f, s, dress(p.index) == 1, gold = p.golden > 0); c.restore()
            for (y in intArrayOf(0, 1)) { val t0 = if (y == 0) 234f else 534f; c.save(); c.rotate(-1.9f, wide / 2, t0); glow.bar(c, -200f, t0 - 7, wide + 200, t0 + 7, mix(tint, -1, .6f), 1f); c.restore() }
            shout(c, (p.move?.takeIf { it.rank == 2 } ?: Moves.specials(p.who)[3]).name.uppercase(), if (s > 0) wide * .39f else wide * .61f, 428f, 118f, PAPER, if (s > 0) Paint.Align.LEFT else Paint.Align.RIGHT, max = wide * .52f)
            c.restore(); return
        }
        g.clash?.let { k -> // Whose beam is winning, and what to do about it.
            val w = wide * .2f; val at = mid + w * k.push.coerceIn(-1f, 1f); slant(mid - w, 232f, mid + w, 256f); pen.fill(c, slab, 0xD005060C.toInt()); slant(mid - w, 232f, at, 256f); sheen(c, 232f, 256f, -1, 0xFF3FA8FF.toInt()); slant(at, 232f, mid + w, 256f); sheen(c, 232f, 256f, 0xFFFFE2A0.toInt(), 0xFFE8483C.toInt())
            val z = 1 + .06f * sin(clock * 30); c.save(); c.translate(mid, 216f); c.scale(z, z); shout(c, "TAP ANYTHING!", 0f, 0f, 74f, SUN); c.restore() }
        glow.pic(c, "flare", mid, 340f, wide * .5f, 120f, 0xFFFFC98A.toInt(), if (g.stage == Stage.KO && g.clock < 30) 1 - g.clock / 30f else 0f)
        fun pop(t: Int): Float = 1f + maxOf(0f, 1 - t / 7f) * 1.3f
        fun big(s: String, t: Int, col: Int = PAPER, size: Float = 170f) { c.save(); val z = pop(t); c.translate(mid, 340f); c.scale(z, z); shout(c, s, 0f, 60f, size, col, max = wide * .8f); c.restore() }
        when (g.stage) {
            Stage.INTRO -> if (g.clock < 62) big(if (g.f[0].rounds == 1 && g.f[1].rounds == 1) "FINAL ROUND" else if (g.training) "TRAINING" else "ROUND ${g.round}", g.clock) else if (g.clock > 68) big("FIGHT!", g.clock - 68, SUN, 220f)
            Stage.KO -> if (g.clock < 95) big(if (g.time <= 0) "TIME!" else "K.O.!", g.clock, if (g.time <= 0) PAPER else 0xFFFF4A3A.toInt(), 240f) else big(if (g.winner < 0) "DRAW" else if (g.perfect) "PERFECT!" else "${nameOf(g.f[g.winner].who).uppercase()} TAKES IT", g.clock - 95, SUN, 130f)
            else -> {}
        }
    }

    /** Who is about to fight whom. */
    private fun bill(c: Canvas) {
        c.save(); c.translate(wide / 2, 0f); stage().draw(c, Fight.WIDE / 2 + clock * 12 % 60, wide, clock, .8f); c.restore(); veil(c, .5f)
        val k = (1.6f - billing).coerceIn(0f, .35f) / .35f; val off = (1 - k) * (1 - k) * wide * .5f; val m = wide / 2; val z = minOf(2.5f, wide / 560f)
        for (i in 0..1) { val s = if (i == 0) -1 else 1; val w = picks[i]; val x = m + s * wide * .27f + s * off
            glow.draw(c, x, 330f, wide * .3f, 420f, TINT[w.ordinal], .75f); body(c, w, x, 120f + 272 * z, z, -s, dress(i) == 1) }
        wash(c, 0f, 420f, wide, 720f, 0f, 420f, 0f, 700f, fade(0xFF05060C.toInt(), 0f), fade(0xFF05060C.toInt(), .96f)); lens(c)
        for (i in 0..1) { val s = if (i == 0) -1 else 1; shout(c, nameOf(picks[i]).uppercase(), m + s * wide * .27f + s * off, 640f, 92f, PAPER, max = wide * .4f) }
        glow.pic(c, "flare", m, 350f, 380f, 150f, 0xFFFFB45A.toInt(), k); shout(c, "VS", m, 402f, 150f, SUN); text(c, place.title, m, 694f, 28f, 0xFFD9C7A0.toInt(), Paint.Align.CENTER)
    }

    private fun pause(c: Canvas) {
        val m = wide / 2; shout(c, "PAUSED", m, 226f, 110f, PAPER)
        button(c, "resume", "RESUME", m - 190, 270f, 380f, 84f, main = true); button(c, "moves", "MOVES", m - 190, 366f, 380f, 84f); button(c, "settings", "SETTINGS", m - 190, 462f, 380f, 84f); button(c, "title", "QUIT", m - 190, 558f, 380f, 84f)
    }

    private fun over(c: Canvas) {
        val g = fight ?: return; val m = wide / 2; val won = g.winner == 0; val arcade = play == Play.ARCADE; val champ = arcade && won && bout >= BILL - 1
        val w = if (g.winner >= 0) g.f[g.winner].who else g.f[0].who
        glow.draw(c, wide * .23f, 380f, wide * .3f, 460f, TINT[w.ordinal], .8f); glow.pic(c, "beam", wide * .23f, 300f, 300f, 420f, -1, .3f); body(c, w, wide * .22f, 712f, 2.3f, 1, g.winner == 1 && g.f[0].who == g.f[1].who)
        val x = wide * .44f; val room = wide - x - edge
        shout(c, if (g.winner < 0) "DRAW" else if (champ) "TOP OF THE BILL" else if (arcade && !won) "${nameOf(w).uppercase()} WINS" else "${nameOf(w).uppercase()} WINS", x, 226f, 112f, if (champ) SUN else PAPER, Paint.Align.LEFT, max = room)
        text(c, if (champ) "Four fights, one headliner." else if (g.winner < 0) "Nobody goes home happy." else "“${w.line}”", x, 284f, 36f, PAPER, max = room)
        if (arcade) text(c, "Fight ${bout + 1} of $BILL", x, 330f, 28f, SUN)
        val y = 372f
        if (arcade && won && !champ) button(c, "next", "NEXT FIGHT", x, y, 400f, 88f, main = true) else button(c, "again", if (arcade && !won) "TRY AGAIN" else "REMATCH", x, y, 400f, 88f, main = true)
        button(c, "select", "CHANGE FIGHTER", x, y + 100, 400f, 88f); button(c, "title", "MAIN MENU", x, y + 200, 400f, 88f)
    }

    private fun moves(c: Canvas) {
        backdrop(c); val l = edge
        button(c, "back", "BACK", l, 22f, 130f, 72f, size = 28f)
        val pw = (wide - 2 * l - 190) / 3; Who.entries.forEachIndexed { i, w -> button(c, "page:$w", nameOf(w).uppercase(), l + 176 + i * (pw + 10), 22f, pw - 12, 72f, chosen = page == w, size = 32f) }
        glow.draw(c, l + wide * .13f, 420f, wide * .2f, 340f, TINT[page.ordinal], .6f); body(c, page, l + wide * .13f, 694f, 1.9f, 1)
        val x = wide * .33f; val room = wide - x - l; val s = Moves.specials(page)
        val about = mapOf("whip" to "Long reach. Keeps people away.", "surf" to "A flying dive. Knocks them flat.", "pyro" to "Rising flame. Beats jump-ins.", "finale" to "Seven rockets on their head.",
            "drop" to "Shockwave along the floor. Jump it or block low.", "charge" to "Shrugs off one hit on the way in.", "hug" to "Up close only. Cannot be blocked.", "wall" to "A stack of speakers, straight ahead.",
            "toss" to "A thrown splash. Your ranged poke.", "swing" to "Three hits, moving forward.", "puff" to "Wait for their hit, then bounce them away.", "ice" to "A giant bucket falls where they stand.")
        listOf("SPECIAL", "FORWARD + SPECIAL", "DOWN + SPECIAL", "SUPER, WHEN THE METER IS FULL").forEachIndexed { i, key -> val y = 156f + i * 68
            slant(x, y - 34, x + room, y + 26); if (i == 3) sheen(c, y - 34, y + 26, 0xD86A4A18.toInt(), 0xD8241806.toInt()) else sheen(c, y - 34, y + 26, 0xD0262C40.toInt(), 0xD00B0D16.toInt()); pen.line(c, slab, fade(PAPER, .16f), 1.2f)
            text(c, s[i].name.uppercase(), x + 24, y + 9, 33f, SUN, big = true, max = room * .3f); text(c, key, x + room * .35f, y - 7, 23f, PAPER, max = room * .6f); text(c, about.getValue(s[i].id), x + room * .35f, y + 18, 23f, 0xFFB9C2DC.toInt(), max = room * .62f) }
        val tips = listOf("Block" to "Hold away from them. Hold down too for sweeps and shockwaves.", "Combo" to "Tap PUNCH three times. If it lands, go straight into SPECIAL, then SUPER.", "Launch" to "Down + PUNCH throws them up. Down + KICK sweeps the legs.",
            "Overhead" to "Forward + KICK, or any jump attack, beats a crouching block.", "Grab" to "Beats blocking. Jump to escape it.", "Dash" to "Tap left or right twice.")
        if (zed) button(c, "zpage", if (zpage) "BASICS" else "Z MOVES", l, 106f, 190f, 64f, main = !zpage, size = 28f)
        if (zed && zpage) { val z = Moves.zed(page)
            listOf("KI" to "${z[0].name}. Three quick shots.", "Forward + KI" to "${z[1].name}. Leaves you open if it misses.", "Back + KI" to "${z[2].name}. Come out behind them.", "Down + KI" to "Hold to fill the meter. When it is full you go Super Saiyan.", "Down + SUPER" to "${z[4].name}. " + when (z[4].id) { "bomb" -> "Slow, huge, and lands on their head."; "flash" -> "The biggest beam there is."; else -> "Goes straight through a block." }, "Beam meets beam" to "Tap any button as fast as you can to push theirs back.")
                .forEachIndexed { i, (a, b) -> val y = 446f + i * 45; text(c, a, x + 14, y, 28f, 0xFF5CD8FF.toInt()); text(c, b, x + 214, y, 27f, PAPER, max = room - 220) } }
        else tips.forEachIndexed { i, (a, b) -> val y = 446f + i * 45; text(c, a, x + 14, y, 28f, SUN); text(c, b, x + 134, y, 27f, PAPER, max = room - 140) }
    }

    private fun settings(c: Canvas) {
        backdrop(c); val l = edge; button(c, "back", "BACK", l, 22f, 130f, 72f, size = 28f)
        text(c, "SETTINGS", wide / 2, 78f, 52f, PAPER, Paint.Align.CENTER, big = true)
        val w = minOf(900f, wide - 2 * l); val x = (wide - w) / 2
        text(c, "Computer opponents", x, 146f, 32f, PAPER); listOf("EASY", "NORMAL", "HARD").forEachIndexed { i, s -> button(c, "level:$i", s, x + i * (w / 3), 162f, w / 3 - 14, 74f, chosen = level == i, size = 32f) }
        listOf("zed" to "Z Mode", "sound" to "Sound effects", "music" to "Music", "buzz" to "Vibration").forEachIndexed { i, (k, s) -> val y = 262f + i * 84; text(c, s, x, y + 47, 32f, if (k == "zed") SUN else PAPER)
            if (k == "zed") text(c, "Adds a KI button: Kamehameha, teleport, Super Saiyan.", x + 130, y + 46, 25f, 0xFFB9C2DC.toInt(), max = w - 350); button(c, k, if (on(k)) "ON" else "OFF", x + w - 200, y, 186f, 72f, chosen = on(k), size = 32f) }
        text(c, "Rename a fighter", x, 652f, 32f, PAPER); Who.entries.forEachIndexed { i, f -> val bw = (w - 260) / 3; button(c, "rename:$f", nameOf(f).uppercase(), x + 246 + i * bw, 612f, bw - 12, 74f, size = 28f) }
    }

    companion object {
        const val BILL = 4
        /** Moves that need both hands free of the bucket. */
        private val EMPTY = setOf("kame", "ki", "cannon", "warp", "power")
        const val PAPER = 0xFFF6F2E8.toInt()
        const val SUN = 0xFFFFC23D.toInt()
        const val ICY = 0xFF55B8FF.toInt()
        val TINT = intArrayOf(0xFF1F8A55.toInt(), 0xFF3B4E9E.toInt(), 0xFFB4202F.toInt())
    }
}
