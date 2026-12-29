package com.longebb.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import com.longebb.audio.Sound
import com.longebb.game.*
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.hypot

enum class Mode { TITLE, PLAY, CRAFT, PAUSE, HELP, CONFIRM, OVER, WON }

@SuppressLint("ViewConstructor")
class GameView(context: Context, face: Typeface, private val sound: Sound?) : View(context) {
    private val file = File(context.filesDir, "world.sav")
    private val prefs = context.getSharedPreferences("longebb", Context.MODE_PRIVATE)
    private lateinit var scene: Scene
    private lateinit var hud: Hud
    private val typeface = face
    private var unit = 1f
    private var last = 0L
    private var warming = false
    var clock = 0f
    var mode = Mode.TITLE
    private var backTo = Mode.TITLE
    var sim = Sim(7).also { dress(it) }
    var cutout = 0f

    private var stickId = -1
    private var actId = -1
    private val stick = FloatArray(4)
    private var pressSlot = -1
    private var pressId = -1
    private var pressAge = 0f
    var selected = -1
    private var sinceSave = 0f

    init { sound?.on = prefs.getBoolean("sound", true); contentDescription = "The Long Ebb game" }

    /** The still life behind the title. */
    private fun dress(s: Sim) {
        s.time = Sim.DAY * 0.68f; s.x = World.MID - 90; s.y = World.MID + 70
        s.world.mobs.clear()
        s.world.add(Thing(Kind.FIRE, World.MID + 40, World.MID + 110).also { it.fuel = 1e9f })
        s.world.mobs += Mob(Beast.ANGLER, World.MID + 330, World.MID + 40).also { it.faceLeft = true }
        s.step(0.001f)
        s.cues.clear(); s.messageAge = 99f
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (w == 0 || h == 0) return
        unit = h / 400f
        scene = Scene(h / VIEW)
        hud = Hud(scene, typeface)
    }

    override fun onDraw(c: Canvas) {
        if (!warming) { warming = true; val b = scene.blocks; thread(name = "sketching", priority = Thread.MIN_PRIORITY) { b.warm() } }
        val now = System.nanoTime()
        val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceIn(0f, 0.05f)
        last = now
        advance(dt)
        render(c)
        postInvalidateOnAnimation()
    }

    fun advance(dt: Float) {
        clock += dt
        if (pressSlot >= 0) {
            pressAge += dt
            if (pressAge > 0.38f) { selected = pressSlot; pressSlot = -1; pressId = -1 }
        }
        // The craft panel hides the world, so nothing may sneak up behind it.
        if (mode == Mode.CRAFT) sim.messageAge += dt
        if (mode == Mode.PLAY) {
            val still = stickId < 0
            sim.moveX = if (still) 0f else stick[2]; sim.moveY = if (still) 0f else stick[3]
            sim.acting = actId >= 0
            sim.step(dt)
            sinceSave += dt
            if (sinceSave > 30f) save()
            for (q in sim.cues) {
                if (q == Cue.DIE) { file.delete(); go(Mode.OVER) }
                if (q == Cue.WIN) { go(Mode.WON); save() }
                if (q == Cue.HURT) performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            }
        }
        sim.cues.forEach { sound?.play(it) }
        sim.cues.clear()
        sound?.tide = sim.tide
    }

    fun render(c: Canvas) {
        hud.hits.clear()
        hud.w = width / unit
        hud.inset = 16f + cutout / unit
        val z = height / VIEW
        c.save(); c.scale(z, z)
        // On the title the scene slides right, to leave room for the name.
        val shift = if (sceneIsTitle()) width / z * 0.2f else 0f
        scene.draw(c, sim, width / z + shift * 2, VIEW, clock)
        c.restore()
        c.save(); c.scale(unit, unit)
        when (mode) {
            Mode.TITLE -> hud.title(c, file.exists())
            Mode.PLAY, Mode.CRAFT -> hud.play(c, sim, clock, if (stickId >= 0) stick else null, actId >= 0, mode == Mode.CRAFT, selected)
            Mode.PAUSE -> hud.paused(c, sound?.on ?: true)
            Mode.HELP -> hud.help(c)
            Mode.CONFIRM -> hud.confirmNew(c)
            Mode.OVER -> hud.over(c, sim)
            Mode.WON -> hud.victory(c, sim)
        }
        c.restore()
    }

    private fun sceneIsTitle() = mode == Mode.TITLE || (mode == Mode.HELP || mode == Mode.CONFIRM) && backTo == Mode.TITLE

    private fun go(m: Mode) {
        backTo = mode; mode = m
        stickId = -1; actId = -1; pressSlot = -1; pressId = -1; selected = -1
    }

    fun save() {
        sinceSave = 0f
        if (sim.dead || sceneIsTitle()) return
        // Write beside the old save, then swap, so a crash cannot lose both.
        try {
            val tmp = File(file.path + ".tmp")
            tmp.outputStream().use { Save.write(sim, it) }
            tmp.renameTo(file)
        } catch (_: java.io.IOException) { }
    }

    /** Leaving the app: keep the world and stop the clock. */
    fun suspendGame() {
        save()
        if (mode == Mode.PLAY || mode == Mode.CRAFT) go(Mode.PAUSE)
        last = 0L
    }

    /** False when there is nowhere further back to go. */
    fun back(): Boolean {
        when (mode) {
            Mode.TITLE -> return false
            Mode.PLAY -> go(Mode.PAUSE)
            Mode.CRAFT, Mode.PAUSE, Mode.WON -> go(Mode.PLAY)
            Mode.HELP, Mode.CONFIRM -> go(backTo)
            Mode.OVER -> press("title")
        }
        return true
    }

    fun press(id: String) {
        when {
            id == "new" -> if (file.exists()) go(Mode.CONFIRM) else begin(Sim(System.nanoTime()))
            id == "newyes" -> { file.delete(); begin(Sim(System.nanoTime())) }
            id == "continue" -> {
                val s = try { file.inputStream().use { Save.read(it) } } catch (_: java.io.IOException) { null }
                if (s != null) begin(s) else { file.delete(); begin(Sim(System.nanoTime())) }
            }
            id == "help" -> go(Mode.HELP)
            id == "back" -> go(backTo)
            id == "pause" -> { go(Mode.PAUSE); save() }
            id == "resume" -> go(Mode.PLAY)
            id == "title" -> { save(); go(Mode.TITLE); sim = Sim(7).also { dress(it) } }
            id == "sound" -> sound?.let { it.on = !it.on; prefs.edit().putBoolean("sound", it.on).apply() }
            id == "craft" -> go(Mode.CRAFT)
            id == "close" -> go(Mode.PLAY)
            id.startsWith("make") -> sim.craft(RECIPES[id.drop(4).toInt()])
            id.startsWith("drop") -> { sim.dropSlot(id.drop(4).toInt()); selected = -1 }
        }
    }

    private fun begin(s: Sim) { sim = s; go(Mode.PLAY) }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex; val id = e.getPointerId(i)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> down(e.getX(i) / unit, e.getY(i) / unit, id)
            MotionEvent.ACTION_MOVE -> for (k in 0 until e.pointerCount) if (e.getPointerId(k) == stickId) drag(e.getX(k) / unit, e.getY(k) / unit)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> up(id)
            MotionEvent.ACTION_CANCEL -> { stickId = -1; actId = -1; pressSlot = -1; pressId = -1 }
        }
        return true
    }

    private fun down(x: Float, y: Float, id: Int) {
        val hit = hud.hits.lastOrNull { it.box.contains(x, y) }?.id
        when {
            hit == "act" && mode == Mode.PLAY -> { actId = id; selected = -1 }
            hit != null && hit.startsWith("slot") -> { pressSlot = hit.drop(4).toInt(); pressId = id; pressAge = 0f; selected = -1 }
            hit != null -> press(hit)
            mode == Mode.PLAY && x < hud.w * .5f && stickId < 0 -> {
                stickId = id; selected = -1
                stick[0] = x; stick[1] = y; stick[2] = 0f; stick[3] = 0f
            }
            else -> selected = -1
        }
    }

    private fun drag(x: Float, y: Float) {
        var dx = (x - stick[0]) / 40; var dy = (y - stick[1]) / 40
        val d = hypot(dx, dy)
        if (d > 1) { dx /= d; dy /= d }
        stick[2] = dx; stick[3] = dy
    }

    private fun up(id: Int) {
        if (id == stickId) stickId = -1
        if (id == actId) actId = -1
        if (id == pressId) { if (pressSlot >= 0) sim.useSlot(pressSlot); pressSlot = -1; pressId = -1 }
    }

    companion object {
        /** World units from top to bottom of the screen. */
        const val VIEW = 600f
    }
}
