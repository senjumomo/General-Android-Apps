package com.headliners.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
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
    private class Ghost(val pose: Pose, val x: Float, val y: Float, val face: Int, val puff: Float)
    private class Hands(val who: Int) { var stick = -1; var bx = 0f; var by = 0f; var kx = 0f; var ky = 0f; val down = HashMap<Int, Button>() }

    private val prefs = ctx.getSharedPreferences("headliners", 0)
    private val pen = Pen()
    private val glow = Glow()
    private val rig = Rig(pen, if (photographs) photos(ctx) else emptyMap())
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
    private val poses = Array(2) { Poses.guard.getValue(Who.FLAG).copy() }
    private val ghosts = List(2) { ArrayList<Ghost>() }
    private val puffs = FloatArray(2)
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
    private fun on(k: String) = prefs.getBoolean(k, true)
    fun nameOf(w: Who) = prefs.getString("name_$w", null) ?: w.title
    fun setName(w: Who, n: String) { prefs.edit().putString("name_$w", n.trim().ifEmpty { w.title }).apply(); invalidate() }

    init { isFocusable = true; isFocusableInTouchMode = true; settle() }

    private fun photos(ctx: Context): Map<Who, Bitmap> = Who.entries.mapNotNull { w ->
        try { ctx.assets.open("heads/${w.name.lowercase()}.webp").use { BitmapFactory.decodeStream(it) }?.let { b -> w to b } } catch (_: java.io.IOException) { null }
    }.toMap()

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
        val slow = if (g.stage == Stage.KO && g.clock < 45 && g.winner >= 0) .4f else 1f
        spare += dt * slow * 60
        while (spare >= 1f) { spare -= 1f; tick(g); if (mode != Mode.FIGHT) return }
    }

    fun tick(g: Fight) {
        feed(g); brain?.step(g)
        g.step()
        for (e in g.events) { magic.on(e); sound?.play(e); buzz(e) }
        g.events.clear()
        if (g.showT == 0) for (p in g.f) {
            val i = p.index
            if (g.freeze == 0) { val (to, k) = Poses.target(p, clock); poses[i].towards(to, k); magic.trail(p) }
            val full = if (p.move?.id == "puff" && p.phase == 1) (if (p.countered) 1.35f else .9f) else 0f
            puffs[i] += (full - puffs[i]) * .35f
            val hp = p.hp.toFloat() / p.who.hp; if (p.act !in Fight.STUNNED || hp > shown[i]) shown[i] += (hp - shown[i]) * .09f
            val trail = p.act == Act.DASH || (p.move?.let { it.rank == 1 && it.shot == null && p.phase == 1 } == true)
            if (trail && g.ticks % 3 == 0) ghosts[i] += Ghost(poses[i].copy(), p.x, p.y, p.face, puffs[i])
            if (ghosts[i].size > 3 || (!trail && g.ticks % 3 == 0 && ghosts[i].isNotEmpty())) ghosts[i].removeAt(0)
            if (p.combo > 1) { comboShown[i] = p.combo; comboAge[i] = 0f } else comboAge[i] += 1 / 60f
        }
        magic.step()
        hype += ((if (g.stage == Stage.KO || g.f.any { it.act in Fight.STUNNED }) 1f else .25f) - hype) * .04f
        if (g.stage == Stage.KO && g.clock > 95 || g.stage == Stage.OVER) if (g.ticks % 3 == 0) magic.paper(cam + (Math.random().toFloat() - .5f) * wide, 640f)
        val (a, b) = g.f; val want = if (g.showing >= 0) g.f[g.showing].x else (a.x + b.x) / 2; val z = if (g.showing >= 0) 1.5f else (wide / (abs(a.x - b.x) + 560f)).coerceIn(.55f, 1.24f)
        zoom += (z - zoom) * .09f; cam += (want - cam) * .14f
        val half = wide / 2 / zoom; cam = if (half * 2 >= Fight.WIDE) Fight.WIDE / 2 else cam.coerceIn(half, Fight.WIDE - half)
        sound?.hot = g.f.any { it.hp < it.who.hp * .3f }
        if (g.stage == Stage.OVER && g.clock > 60) { go(Mode.OVER) }
    }

    private fun buzz(e: Event) {
        val ms = when (e.sfx) { Sfx.HEAVY, Sfx.COUNTER -> 24L; Sfx.JAB -> 9L; Sfx.KO -> 90L; Sfx.SUPER -> 45L; else -> return }
        if (!on("buzz") || sound == null) return
        val v = context.getSystemService(Vibrator::class.java) ?: return
        if (v.hasVibrator()) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    // ---- getting about ----

    private fun go(m: Mode) { mode = m; hits.clear(); hands.forEach { it.stick = -1; it.down.clear() }; fight?.f?.forEach { it.pad.clear() }; settle() }

    fun start() {
        if (play == Play.ARCADE) { val rest = Who.entries.filter { it != picks[0] }; picks[1] = if (bout < 2) rest[bout] else picks[0]; place = Place.entries[bout % 3] }
        val g = Fight(picks[0], picks[1], (System.nanoTime() and 0xFFFF).toInt(), play == Play.TRAINING)
        fight = g
        brain = when (play) { Play.ARCADE -> Brain(1, minOf(5, level + bout), g.seed); Play.VERSUS -> Brain(1, level * 2, g.seed); else -> null }
        for (i in 0..1) { Poses.guard.getValue(picks[i]).v.copyInto(poses[i].v); ghosts[i].clear(); shown[i] = 1f; comboAge[i] = 9f }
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
            "pick" -> { picks[picking] = Who.valueOf(v); if (picking == 1 || play == Play.ARCADE) start() else picking = 1 }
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
            "sound", "music", "buzz" -> { prefs.edit().putBoolean(k, !on(k)).apply(); settle() }
        }
    }

    // ---- hands ----

    private val duo get() = play == Play.DUO
    private fun spots(i: Int): List<Pair<Button, FloatArray>> {
        val right = if (duo && i == 0) wide / 2 - 30 else wide - edge
        val z = if (duo) .8f else 1f
        return listOf(Button.PUNCH to floatArrayOf(right - 212 * z, 520f, 62 * z), Button.KICK to floatArrayOf(right - 76 * z, 462f, 62 * z), Button.SPECIAL to floatArrayOf(right - 66 * z, 616f, 66 * z), Button.GRAB to floatArrayOf(right - 196 * z, 652f, 50 * z), Button.SUPER to floatArrayOf(right - 82 * z, 316f, 66 * z))
    }
    private fun home(i: Int) = if (i == 0) edge + 130 else wide / 2 + 150
    private fun side(x: Float) = if (duo && x > wide / 2) 1 else 0

    private fun feed(g: Fight) {
        for (h in hands) { if (h.who == 1 && !duo) continue
            val p = g.f[h.who].pad
            if (h.stick >= 0) { val dx = h.kx - h.bx; val dy = h.by - h.ky; val d = hypot(dx, dy); if (d < 20) { p.x = 0f; p.y = 0f } else { p.x = dx / d; p.y = dy / d; if (abs(p.x) < .36f) p.x = 0f; if (abs(p.y) < .5f) p.y = 0f } }
            else if (h.who == 0 && keys.isNotEmpty()) { p.x = (if (1 in keys) 1f else 0f) - (if (-1 in keys) 1f else 0f); p.y = (if (2 in keys) 1f else 0f) - (if (-2 in keys) 1f else 0f) }
            else { p.x = 0f; p.y = 0f } }
    }

    private val keys = HashSet<Int>()
    private fun key(code: Int) = when (code) { KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> -1; KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> 1; KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> 2; KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> -2; else -> 0 }

    /** A controller or keyboard works too, during a fight. */
    override fun onKeyDown(code: Int, e: KeyEvent): Boolean {
        val g = fight; if (mode != Mode.FIGHT || g == null) return super.onKeyDown(code, e)
        val d = key(code); if (d != 0) { keys += d; return true }
        val b = when (code) { KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_J -> Button.PUNCH; KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_K -> Button.KICK; KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_L -> Button.SPECIAL; KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_I -> Button.GRAB; KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_O -> Button.SUPER; KeyEvent.KEYCODE_BUTTON_START -> { press("pause"); return true }; else -> return super.onKeyDown(code, e) }
        if (e.repeatCount == 0) g.f[0].pad.press(b); return true
    }
    override fun onKeyUp(code: Int, e: KeyEvent): Boolean { val d = key(code); if (d != 0 && keys.remove(d)) return true; return super.onKeyUp(code, e) }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex; val id = e.getPointerId(i); val x = e.getX(i) / u; val y = e.getY(i) / u
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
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

    // ---- drawing ----

    fun render(c: Canvas) {
        hits.clear()
        c.save(); c.scale(u, u)
        when (mode) {
            Mode.TITLE -> title(c)
            Mode.SELECT -> select(c)
            Mode.FIGHT -> { scene(c); hud(c); pads(c); words(c) }
            Mode.PAUSE -> { scene(c); hud(c); veil(c, .72f); pause(c) }
            Mode.OVER -> { scene(c); veil(c, .74f); over(c) }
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

    /** Big lettering with an outline, for shouting. */
    private fun shout(c: Canvas, s: String, x: Float, y: Float, size: Float, col: Int, align: Paint.Align = Paint.Align.CENTER, max: Float = 0f) {
        type.typeface = poster; type.textSize = size; type.textAlign = align; type.textSkewX = -.14f
        val w = type.measureText(s); if (max > 0 && w > max) type.textSize = size * max / w
        type.style = Paint.Style.STROKE; type.strokeJoin = Paint.Join.ROUND; type.strokeWidth = type.textSize * .17f; type.color = INK; c.drawText(s, x, y, type)
        type.style = Paint.Style.FILL; type.color = col; c.drawText(s, x, y, type)
    }

    private val slab = android.graphics.Path()
    private fun slant(l: Float, t: Float, r: Float, b: Float, k: Float = .14f) = slab.apply { rewind(); val d = (b - t) * k; moveTo(l + d, t); lineTo(r + d, t); lineTo(r, b); lineTo(l, b); close() }

    private fun button(c: Canvas, id: String, s: String, l: Float, t: Float, w: Float, h: Float = 78f, main: Boolean = false, chosen: Boolean = false, size: Float = 36f) {
        hits += Hit(id, RectF(l, t, l + w, t + h)); val hot = pressed == id
        val lit = main || chosen
        pen.fill(c, slant(l, t, l + w, t + h), if (hot) SUN else if (lit) PAPER else fade(0xFF1A1E30.toInt(), .9f))
        if (!lit && !hot) pen.line(c, slab, fade(PAPER, .34f), 2.4f)
        text(c, s, l + w / 2 + h * .06f, t + h / 2 + size * .37f, size, if (lit || hot) INK else PAPER, Paint.Align.CENTER, big = true, max = w - 40)
    }

    private fun veil(c: Canvas, a: Float) = pen.rect(c, 0f, 0f, wide, 720f, fade(INK, a))
    private fun stage(): Arena = arena?.takeIf { it.place == place } ?: Arena(place, pen, glow).also { arena = it }

    private fun body(c: Canvas, w: Who, x: Float, y: Float, z: Float, face: Int, pose: Pose, alt: Boolean = false, mood: Mood = Mood.CALM) { c.save(); c.translate(x, y); c.scale(z * face, z); rig.draw(c, w, pose, DRESS.getValue(w)[if (alt) 1 else 0], mood, clock); c.restore() }
    private val still = Poses.guard.mapValues { it.value.copy() }
    private fun idle(w: Who, i: Int = 0): Pose = still.getValue(w).also { p -> val g = Poses.guard.getValue(w).v; g.copyInto(p.v); val b = sin(clock * 5.2f + i * 1.7f); p.v[1] += b * 3; p.v[5] += b * 3; p.v[7] += b * 2 }
    private fun face(c: Canvas, w: Who, x: Float, y: Float, z: Float, dir: Int, alt: Boolean, mood: Mood = Mood.CALM) { c.save(); c.translate(x, y); c.scale(z * dir, z); rig.head(c, w, DRESS.getValue(w)[if (alt) 1 else 0], mood); c.restore() }

    private fun title(c: Canvas) {
        if (place != Place.MAIN) place = Place.MAIN
        c.save(); c.translate(wide / 2, 0f); stage().draw(c, Fight.WIDE / 2 + sin(clock * .2f) * 60, wide, clock, .5f); c.restore()
        pen.fill.shader = android.graphics.LinearGradient(0f, 0f, wide * .62f, 0f, fade(INK, .94f), fade(INK, 0f), android.graphics.Shader.TileMode.CLAMP); c.drawRect(0f, 0f, wide * .62f, 720f, pen.fill); pen.fill.shader = null
        val gap = minOf(250f, (wide - 640) / 2.3f); val z = minOf(1.62f, gap / 118f); val right = wide - edge - 88 * z
        for ((i, w) in listOf(Who.FLAG, Who.RED, Who.BASS).withIndex()) { val x = right - gap * (2 - i); pen.oval(c, x, 694f, 80f * z, 16f, fade(INK, .5f)) }
        body(c, Who.FLAG, right - gap * 2, 690f, z, 1, idle(Who.FLAG, 0)); body(c, Who.RED, right, 690f, z, -1, idle(Who.RED, 1)); body(c, Who.BASS, right - gap, 706f, z * 1.06f, 1, idle(Who.BASS, 2))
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
            c.save(); slant(x + 8, top, x + w - 24, bottom, .05f); c.clipPath(slab)
            pen.rect(c, x, top, x + w + 40, bottom, TINT[i]); glow.draw(c, x + w * .5f, top + 190, w * .7f, 330f, -1, .22f)
            c.save(); c.translate(x + w * .5f, 0f); c.rotate(-12f, 0f, 400f); text(c, nameOf(f).uppercase(), 0f, 380f, 210f, fade(INK, .16f), Paint.Align.CENTER, big = true, max = w * .98f); c.restore()
            body(c, f, x + w * .46f, bottom + (if (slim) 40 else 96), (if (hot) 1.86f else 1.76f) * (bottom - top) / 520f * (if (slim) .8f else 1f), if (i == 2) -1 else 1, idle(f, i), alt = taken)
            pen.fill.shader = android.graphics.LinearGradient(0f, bottom - 190, 0f, bottom - 50, fade(INK, 0f), fade(INK, .92f), android.graphics.Shader.TileMode.CLAMP); c.drawRect(x, bottom - 190, x + w + 40, bottom, pen.fill); pen.fill.shader = null
            c.restore()
            slant(x + 8, top, x + w - 24, bottom, .05f); pen.line(c, slab, if (hot) SUN else PAPER, if (hot) 9f else 4f)
            shout(c, nameOf(f).uppercase(), x + 34, bottom - 54, 54f, PAPER, Paint.Align.LEFT, max = w - if (slim) 74 else 190)
            text(c, f.style, x + 32, bottom - 20, 27f, SUN)
            button(c, "rename:$f", "RENAME", x + w - 142, if (slim) top + 12 else bottom - 78, 112f, 64f, size = 22f)
            if (taken) text(c, if (duo) "P1" else "YOU", x + 40, top + 48, 34f, PAPER, big = true)
        }
        if (!arcade) { val pw = (wide - 2 * l - 48) / 3; Place.entries.forEachIndexed { i, p -> button(c, "place:$p", p.title.uppercase(), l + i * (pw + 24), 622f, pw - 14, 74f, chosen = place == p, size = 32f) } }
    }

    private fun scene(c: Canvas) {
        val g = fight ?: return
        val sx = sin(clock * 91f) * magic.shake; val sy = sin(clock * 77f + 1) * magic.shake * .7f
        c.save(); c.translate(wide / 2 + sx, Arena.FLOOR + sy); val bz = maxOf(1f, zoom)
        c.save(); c.scale(bz, bz); c.translate(0f, -Arena.FLOOR); stage().draw(c, cam, wide / bz, clock, hype); c.restore()
        if (g.showing >= 0) { pen.rect(c, -wide, -1200f, wide, 400f, fade(INK, .62f)) }
        c.scale(zoom, zoom); c.translate(-cam, 34f)
        for (p in g.f) pen.oval(c, p.x, 2f, 84f * (1 - p.y / 900), 13f * (1 - p.y / 900), fade(INK, .42f))
        val order = if (g.f[0].act == Act.ATTACK || g.f[1].act in Fight.STUNNED) intArrayOf(1, 0) else intArrayOf(0, 1)
        val same = g.f[0].who == g.f[1].who
        for (s in g.shots) if (s.kind == ShotKind.BUCKET) magic.shot(c, s, rig, DRESS.getValue(Who.RED)[if (same && s.owner == 1) 1 else 0].prop, clock)
        for (i in order) { val p = g.f[i]; val d = DRESS.getValue(p.who)[if (same && i == 1) 1 else 0]
            if (p.meter >= 100f && g.stage == Stage.FIGHT) glow.draw(c, p.x, -p.y - 150, 170f, 230f, SUN, .24f + .1f * sin(clock * 8))
            ghosts[i].forEachIndexed { n, q -> c.save(); c.translate(q.x, -q.y); c.scale(q.face.toFloat(), 1f); c.saveLayerAlpha(-260f, -400f, 260f, 60f, 34 + n * 26); rig.draw(c, p.who, q.pose, d, Mood.EFFORT, clock, 0f, q.puff); c.restore(); c.restore() }
            val m = when { p.hp <= 0 || p.act == Act.DOWN -> Mood.OUT; p.act == Act.HURT || p.act == Act.FALL || p.act == Act.HELD -> Mood.HIT; p.act == Act.WIN -> Mood.GRIN; p.act == Act.ATTACK -> Mood.EFFORT; else -> Mood.CALM }
            val jolt = if (g.freeze > 0 && p.act in Fight.STUNNED) sin(clock * 160f) * 5f else 0f
            c.save(); c.translate(p.x + jolt, -p.y); c.scale(p.face.toFloat(), 1f)
            if (p.invulnerable > 0 && p.act == Act.RISE && g.ticks % 6 < 3) c.saveLayerAlpha(-260f, -420f, 260f, 60f, 130) else c.save()
            rig.draw(c, p.who, poses[i], d, m, clock, p.vx * p.face, puffs[i], prop = !(p.move?.id == "toss" && p.phase == 1)); c.restore()
            if (p.move?.id == "whip" && p.phase >= 1 && p.t < 30) { val k = minOf(1f, (p.t - 12) / 2f) * (if (p.phase == 2) maxOf(0f, 1 - (p.t - 19) / 11f) else 1f); rig.ribbon(c, 122f, -186f, 122f + 205f * k, -176f + 14 * sin(clock * 20), 76f, clock * 2, .8f) }
            c.restore()
        }
        for (s in g.shots) if (s.kind != ShotKind.BUCKET) magic.shot(c, s, rig, 0, clock)
        magic.draw(c, clock)
        c.restore()
        if (magic.flash > .02f) pen.rect(c, 0f, 0f, wide, 720f, fade(-1, magic.flash))
    }

    private val shadeTop = android.graphics.LinearGradient(0f, 0f, 0f, 190f, fade(INK, .82f), fade(INK, 0f), android.graphics.Shader.TileMode.CLAMP)
    private fun hud(c: Canvas) {
        pen.fill.shader = shadeTop; c.drawRect(0f, 0f, wide, 190f, pen.fill); pen.fill.shader = null
        val g = fight ?: return; val mid = wide / 2; val same = g.f[0].who == g.f[1].who
        for (p in g.f) { val s = if (p.index == 0) -1 else 1; val out = if (p.index == 0) edge + 92 else wide - edge - 92; val inner = mid + s * 66
            fun bar(k: Float, t: Float, b: Float, col: Int) { val e = inner + (out - inner) * k.coerceIn(0f, 1f); if (abs(e - inner) > 1) pen.fill(c, slant(minOf(e, inner), t, maxOf(e, inner), b, .3f * -s), col) }
            pen.line(c, slant(minOf(out, inner), 26f, maxOf(out, inner), 60f, .3f * -s), INK, 9f); bar(1f, 26f, 60f, 0xFF3A2230.toInt())
            val k = p.hp.toFloat() / p.who.hp; bar(shown[p.index], 26f, 60f, PAPER); bar(k, 26f, 60f, if (k < .3f) 0xFFFF4A3A.toInt() else SUN); if (k > .02f) bar(k, 28f, 37f, fade(-1, .35f))
            val far = inner + (out - inner) * .62f; val full = p.meter >= 100f
            pen.line(c, slant(minOf(far, inner), 70f, maxOf(far, inner), 84f, .3f * -s), INK, 7f); val e = inner + (far - inner) * p.meter / 100f; if (p.meter > 1) pen.fill(c, slant(minOf(e, inner), 70f, maxOf(e, inner), 84f, .3f * -s), if (full) mix(ICY, -1, .5f + .5f * sin(clock * 10)) else ICY)
            text(c, nameOf(p.who), out, 90f, 28f, PAPER, if (s < 0) Paint.Align.LEFT else Paint.Align.RIGHT, max = abs(out - far) - 14)
            for (n in 0..1) { val x = inner + s * (12 + n * 28); pen.dot(c, x, 108f, 11f, INK); pen.dot(c, x, 108f, 8f, if (p.rounds > n) SUN else 0xFF4A4F66.toInt()) }
            val hx = if (s < 0) edge + 40 else wide - edge - 40; pen.dot(c, hx, 60f, 51f, INK); pen.dot(c, hx, 60f, 46f, TINT[p.who.ordinal]); face(c, p.who, hx - 2 * -s, 62f, .78f, -s, same && p.index == 1, if (p.hp <= 0) Mood.OUT else if (p.act in Fight.STUNNED) Mood.HIT else Mood.CALM)
            val o = g.other(p); val i = o.index
            if (comboAge[i] < .9f) { val x = if (s < 0) edge + 20 else wide - edge - 20; val al = if (s < 0) Paint.Align.LEFT else Paint.Align.RIGHT; shout(c, "${comboShown[i]} HITS", x, 206f, 64f, SUN, al) }
        }
        if (g.training) text(c, "TRAINING", mid, 58f, 26f, PAPER, Paint.Align.CENTER, big = true) else shout(c, "${(g.time + 59) / 60}", mid, 66f, 56f, if (g.time < 600) 0xFFFF6A5A.toInt() else PAPER)
        if (mode == Mode.FIGHT) { hits += Hit("pause", RectF(mid - 44, 84f, mid + 44, 164f)); pen.dot(c, mid, 122f, 27f, fade(INK, .6f)); for (k in intArrayOf(-1, 1)) pen.rect(c, mid + k * 7 - 3.5f, 111f, mid + k * 7 + 3.5f, 133f, PAPER) }
    }

    private fun pads(c: Canvas) {
        val g = fight ?: return
        for (i in 0..(if (duo) 1 else 0)) { val h = hands[i]; val held = h.stick >= 0
            val x = if (held) h.bx else home(i); val y = if (held) h.by else 574f
            pen.dot(c, x, y, 96f, fade(INK, .3f)); pen.line.color = fade(PAPER, if (held) .7f else .4f); pen.line.strokeWidth = 4f; c.drawCircle(x, y, 96f, pen.line)
            val d = maxOf(1f, hypot(h.kx - h.bx, h.ky - h.by)); val r = minOf(62f, d); val kx = if (held) x + (h.kx - h.bx) / d * r else x; val ky = if (held) y + (h.ky - h.by) / d * r else y
            pen.dot(c, kx, ky, 42f, fade(PAPER, if (held) .85f else .5f))
            for ((b, q) in spots(i)) { val on = b in h.down.values
                if (b == Button.SUPER) { if (g.f[i].meter < 100f) continue; glow.draw(c, q[0], q[1], q[2] * 1.9f, q[2] * 1.9f, SUN, .6f + .3f * sin(clock * 8)) }
                val col = when (b) { Button.PUNCH -> 0xFFE8483C.toInt(); Button.KICK -> 0xFF2C7BE0.toInt(); Button.SPECIAL -> 0xFF1E9E5E.toInt(); Button.GRAB -> 0xFF5B6078.toInt(); Button.SUPER -> SUN }
                pen.dot(c, q[0], q[1], q[2], fade(INK, .55f)); pen.dot(c, q[0], q[1], q[2] - 5, fade(col, if (on) 1f else .72f))
                text(c, b.name, q[0], q[1] + 10, 28f * q[2] / 62f, if (b == Button.SUPER) INK else -1, Paint.Align.CENTER, big = true, max = q[2] * 1.66f) }
        }
        if (duo) pen.stroke(c, wide / 2, 440f, wide / 2, 710f, fade(PAPER, .25f), 3f)
    }

    private fun words(c: Canvas) {
        val g = fight ?: return; val mid = wide / 2
        if (g.showing >= 0) { // The cut-in: a slab, a face and the name of what is coming.
            val p = g.f[g.showing]; val t = 48 - g.showT; val k = 1 - (1 - minOf(1f, t / 9f)).let { it * it }; val s = if (p.index == 0) 1 else -1
            val out = if (g.showT < 7) (7 - g.showT) / 7f else 0f; val off = -s * (1 - k) * wide + s * out * wide
            c.save(); c.translate(off, 0f); c.save(); pen.fill(c, slab.apply { rewind(); moveTo(-200f, 270f); lineTo(wide + 200, 220f); lineTo(wide + 200, 500f); lineTo(-200f, 550f); close() }, TINT[p.who.ordinal]); c.clipPath(slab)
            for (i in 0..13) { val x = ((i * 173f + clock * 1500 * s) % (wide + 400) + wide + 400) % (wide + 400) - 200; pen.stroke(c, x, 240f + i * 21, x + 190, 236f + i * 21, fade(-1, .4f), 5f) }
            face(c, p.who, if (s > 0) wide * .24f else wide * .76f, 400f, 3.1f, s, g.f[0].who == g.f[1].who && p.index == 1, Mood.EFFORT); c.restore()
            shout(c, Moves.specials(p.who)[3].name.uppercase(), if (s > 0) wide * .39f else wide * .61f, 428f, 118f, PAPER, if (s > 0) Paint.Align.LEFT else Paint.Align.RIGHT, max = wide * .52f)
            c.restore(); return
        }
        fun pop(t: Int): Float = 1f + maxOf(0f, 1 - t / 7f) * 1.3f
        fun big(s: String, t: Int, col: Int = PAPER, size: Float = 170f) { c.save(); val z = pop(t); c.translate(mid, 340f); c.scale(z, z); shout(c, s, 0f, 60f, size, col, max = wide * .8f); c.restore() }
        when (g.stage) {
            Stage.INTRO -> if (g.clock < 62) big(if (g.f[0].rounds == 1 && g.f[1].rounds == 1) "FINAL ROUND" else if (g.training) "TRAINING" else "ROUND ${g.round}", g.clock) else if (g.clock > 68) big("FIGHT!", g.clock - 68, SUN, 220f)
            Stage.KO -> if (g.clock < 95) big(if (g.time <= 0) "TIME!" else "K.O.!", g.clock, if (g.time <= 0) PAPER else 0xFFFF4A3A.toInt(), 240f) else big(if (g.winner < 0) "DRAW" else if (g.perfect) "PERFECT!" else "${nameOf(g.f[g.winner].who).uppercase()} TAKES IT", g.clock - 95, SUN, 130f)
            else -> {}
        }
    }

    private fun pause(c: Canvas) {
        val m = wide / 2; shout(c, "PAUSED", m, 226f, 110f, PAPER)
        button(c, "resume", "RESUME", m - 190, 270f, 380f, 84f, main = true); button(c, "moves", "MOVES", m - 190, 366f, 380f, 84f); button(c, "settings", "SETTINGS", m - 190, 462f, 380f, 84f); button(c, "title", "QUIT", m - 190, 558f, 380f, 84f)
    }

    private fun over(c: Canvas) {
        val g = fight ?: return; val m = wide / 2; val won = g.winner == 0; val arcade = play == Play.ARCADE; val champ = arcade && won && bout >= BILL - 1
        val w = if (g.winner >= 0) g.f[g.winner].who else g.f[0].who
        c.save(); face(c, w, wide * .25f, 390f, 3.6f, 1, g.winner == 1 && g.f[0].who == g.f[1].who, Mood.GRIN); c.restore()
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
        body(c, page, l + wide * .13f, 690f, 1.6f, 1, idle(page))
        val x = wide * .33f; val room = wide - x - l; val s = Moves.specials(page)
        val about = mapOf("whip" to "Long reach. Keeps people away.", "surf" to "A flying dive. Knocks them flat.", "pyro" to "Rising flame. Beats jump-ins.", "finale" to "Seven rockets on their head.",
            "drop" to "Shockwave along the floor. Jump it or block low.", "charge" to "Shrugs off one hit on the way in.", "hug" to "Up close only. Cannot be blocked.", "wall" to "A stack of speakers, straight ahead.",
            "toss" to "A thrown splash. Your ranged poke.", "swing" to "Three hits, moving forward.", "puff" to "Wait for their hit, then bounce them away.", "ice" to "A giant bucket falls where they stand.")
        listOf("SPECIAL", "FORWARD + SPECIAL", "DOWN + SPECIAL", "SUPER, WHEN THE METER IS FULL").forEachIndexed { i, key -> val y = 156f + i * 68
            pen.fill(c, slant(x, y - 34, x + room, y + 26), fade(if (i == 3) 0xFF6A4A10.toInt() else 0xFF1A1E30.toInt(), .85f))
            text(c, s[i].name.uppercase(), x + 24, y + 9, 33f, SUN, big = true, max = room * .3f); text(c, key, x + room * .35f, y - 7, 23f, PAPER, max = room * .6f); text(c, about.getValue(s[i].id), x + room * .35f, y + 18, 23f, 0xFFB9C2DC.toInt(), max = room * .62f) }
        val tips = listOf("Block" to "Hold away from them. Hold down too for sweeps and shockwaves.", "Combo" to "Tap PUNCH three times. If it lands, go straight into SPECIAL, then SUPER.", "Launch" to "Down + PUNCH throws them up. Down + KICK sweeps the legs.",
            "Overhead" to "Forward + KICK, or any jump attack, beats a crouching block.", "Grab" to "Beats blocking. Jump to escape it.", "Dash" to "Tap left or right twice.")
        tips.forEachIndexed { i, (a, b) -> val y = 446f + i * 45; text(c, a, x + 14, y, 28f, SUN); text(c, b, x + 134, y, 27f, PAPER, max = room - 140) }
    }

    private fun settings(c: Canvas) {
        backdrop(c); val l = edge; button(c, "back", "BACK", l, 22f, 130f, 72f, size = 28f)
        text(c, "SETTINGS", wide / 2, 78f, 52f, PAPER, Paint.Align.CENTER, big = true)
        val w = minOf(900f, wide - 2 * l); val x = (wide - w) / 2
        text(c, "Computer opponents", x, 172f, 32f, PAPER); listOf("EASY", "NORMAL", "HARD").forEachIndexed { i, s -> button(c, "level:$i", s, x + i * (w / 3), 190f, w / 3 - 14, 80f, chosen = level == i, size = 32f) }
        listOf("sound" to "Sound effects", "music" to "Music", "buzz" to "Vibration").forEachIndexed { i, (k, s) -> val y = 306f + i * 94; text(c, s, x, y + 50, 32f, PAPER); button(c, k, if (on(k)) "ON" else "OFF", x + w - 200, y, 186f, 80f, chosen = on(k), size = 32f) }
        text(c, "Rename a fighter", x, 634f, 32f, PAPER); Who.entries.forEachIndexed { i, f -> val bw = (w - 260) / 3; button(c, "rename:$f", nameOf(f).uppercase(), x + 246 + i * bw, 592f, bw - 12, 80f, size = 28f) }
    }

    companion object {
        const val BILL = 4
        const val PAPER = 0xFFF6F2E8.toInt()
        const val SUN = 0xFFFFC23D.toInt()
        const val ICY = 0xFF55B8FF.toInt()
        val TINT = intArrayOf(0xFF1F8A55.toInt(), 0xFF3B4E9E.toInt(), 0xFFC3283A.toInt())
    }
}
