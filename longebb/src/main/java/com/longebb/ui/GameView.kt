package com.longebb.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.longebb.audio.Sound
import com.longebb.game.*
import java.io.File
import java.io.IOException
import kotlin.math.hypot

/** Which way up the game is held. */
enum class Turn(val title: String) { AUTO("Auto"), WIDE("Wide"), TALL("Tall") }

enum class Mode { TITLE, PLAY, CRAFT, CHEST, MAP, PAUSE, JOURNAL, SETTINGS, HELP, NEW, OVER, WON }

@SuppressLint("ViewConstructor")
class GameView(context: Context, face: Typeface, private val sound: Sound?) : View(context) {
    private val file = File(context.filesDir, "world.sav")
    private val notes = File(context.filesDir, "journal.txt")
    private val prefs = context.getSharedPreferences("longebb", Context.MODE_PRIVATE)
    internal lateinit var scene: Scene
    private lateinit var hud: Hud
    private val typeface = face
    private var unit = 1f
    private var last = 0L
    private var warming = false
    var clock = 0f
    var mode = Mode.TITLE
    private var backTo = Mode.TITLE
    val ui = Ui()
    val journal = try { Journal.read(notes.readText()) } catch (_: IOException) { Journal() }
    private var people = Hero.entries.filter { journal.unlocked(it) }.toSet()
    var sim = Sim(7).also { dress(it) }
    /** How far a camera reaches in from the sides, and from the top. */
    var cutout = 0f
    var cutoutTop = 0f
    var onTurn: ((Turn) -> Unit)? = null
    private var sketched = 0f
    private val tall get() = height > width
    /** Pixels to a world unit. */
    private val zoom get() = if (tall) width / TALL else height / VIEW

    private var stickId = -1
    private var actId = -1
    private var strikeId = -1
    private val stick = FloatArray(4)
    private var stickAge = 0f
    private var stickFar = false
    private var pressSlot = -1
    private var pressId = -1
    private var pressAge = 0f
    private var sinceSave = 0f

    init {
        ui.sound = prefs.getBoolean("sound", true); ui.buzz = prefs.getBoolean("buzz", true); ui.autoLight = prefs.getBoolean("autolight", true)
        ui.lefty = prefs.getBoolean("lefty", false); ui.hints = prefs.getBoolean("hints", true); ui.ink = prefs.getBoolean("ink", true)
        ui.turn = Turn.entries.getOrElse(prefs.getInt("turn", 0)) { Turn.AUTO }
        ui.gentle = prefs.getBoolean("gentle", true); ui.saved = prefs.getString("saved", "") ?: ""
        ui.hero = Hero.entries.getOrNull(prefs.getInt("hero", 0))?.takeIf { journal.unlocked(it) } ?: Hero.PIM
        sound?.on = ui.sound
        contentDescription = "The Long Ebb game"
    }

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
        letGo()
        unit = minOf(minOf(w, h) / 400f, maxOf(w, h) / 640f)
        // Turning the phone over keeps the drawings: they are as fine as the short side needs, and that hasn't changed.
        val fine = minOf(w, h) / VIEW
        if (fine != sketched) { sketched = fine; warming = false; scene = Scene(fine, typeface, resources); hud = Hud(scene, typeface) }
        if (mode == Mode.MAP) hud.survey(sim.world)
    }

    override fun onDraw(c: Canvas) {
        if (!warming) { warming = true; scene.warm() }
        val now = System.nanoTime()
        val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceIn(0f, 0.05f)
        last = now
        advance(dt)
        render(c)
        postInvalidateOnAnimation()
    }

    fun advance(dt: Float) {
        clock += dt
        stickAge += dt
        if (pressSlot >= 0) {
            pressAge += dt
            if (pressAge > 0.38f) { ui.selected = pressSlot; ui.placing = null; pressSlot = -1; pressId = -1; tick() }
        }
        // Panels hide the world, so nothing may sneak up behind them.
        if (mode == Mode.PLAY) play(dt)
        sim.cues.forEach { sound?.play(it) }
        sim.cues.clear()
        sound?.tide = sim.tide
        sound?.wind = if (sceneIsTitle()) 0f else sim.gust
        sound?.cave = !sceneIsTitle() && sim.world.cave
        sound?.danger = !sceneIsTitle() && (sim.drowning || sim.world.mobs.any { it.beast.boss && kotlin.math.hypot(it.x - sim.x, it.y - sim.y) < 580f })
        sound?.dread = if (sceneIsTitle()) 0f else sim.dread
    }

    private fun play(dt: Float) {
        val still = stickId < 0
        sim.moveX = if (still) 0f else stick[2]; sim.moveY = if (still) 0f else stick[3]
        sim.acting = actId >= 0 && ui.placing == null
        sim.striking = strikeId >= 0
        sim.upright = tall
        sim.step(dt)
        if (ui.placing?.let { !sim.has(it) } == true) ui.placing = null
        sinceSave += dt
        if (sinceSave > 30f) save()
        val open = sim.opened
        sim.opened = null
        for (q in sim.cues.toList()) {
            if (q == Cue.HURT) buzz(HapticFeedbackConstants.LONG_PRESS)
            if (q == Cue.DIE && sim.dead) { file.delete(); keepNotes(); go(Mode.OVER) }
            if (q == Cue.WIN) { go(Mode.WON); save() }
        }
        val now = Hero.entries.filter { journal.unlocked(it) }.toSet()
        (now - people).firstOrNull()?.let { sim.announce("${it.title} will come too", "A new character for your next game: ${it.trade.lowercase()}") }
        people = now
        if (open != null && mode == Mode.PLAY) when (open.kind) {
            Kind.CHEST -> { ui.chest = open; go(Mode.CHEST) }
            Kind.POT -> bench(Group.FOOD, Station.POT)
            Kind.KILN -> bench(Group.PARTS, Station.KILN)
            else -> bench(null, Station.BENCH)
        }
    }

    /** Opens the crafting sheet turned to what a station is for. */
    private fun bench(g: Group?, at: Station) {
        go(Mode.CRAFT)
        if (g != null) ui.tab = g.ordinal + 1
        val list = hud.recipes(sim, ui.tab)
        ui.page = 0; ui.hint = ""
        ui.recipe = (list.firstOrNull { it.at == at && sim.canCraft(it) } ?: list.firstOrNull { it.at == at } ?: list.firstOrNull())?.makes
    }

    fun render(c: Canvas) {
        hud.hits.clear()
        hud.w = width / unit; hud.h = height / unit
        hud.inset = 16f + cutout / unit; hud.top = if (tall) cutoutTop / unit else 0f
        val z = zoom
        c.save(); c.scale(z, z)
        // On the title the scene slides right, to leave room for the name. Upright, the name goes above it.
        val shift = if (sceneIsTitle() && !tall) width / z * 0.2f else 0f
        scene.placing = if (mode == Mode.PLAY) ui.placing?.places else null
        scene.showMarks = !sceneIsTitle()
        scene.living = ui.ink
        scene.draw(c, sim, width / z + shift * 2, height / z, clock)
        c.restore()
        c.save(); c.scale(unit, unit)
        when (mode) {
            Mode.TITLE -> hud.title(c, ui, file.exists())
            Mode.PLAY -> hud.play(c, sim, ui, clock, if (stickId >= 0 && stickFar) stick else null, actId >= 0)
            Mode.CRAFT -> hud.craft(c, sim, ui)
            Mode.CHEST -> hud.chest(c, sim, ui)
            Mode.MAP -> hud.map(c, sim)
            Mode.PAUSE -> hud.paused(c, sim)
            Mode.JOURNAL -> hud.journal(c, journal, ui)
            Mode.SETTINGS -> hud.settings(c, ui)
            Mode.HELP -> hud.help(c, ui)
            Mode.NEW -> hud.fresh(c, journal, ui, file.exists())
            Mode.OVER -> hud.over(c, sim)
            Mode.WON -> hud.victory(c, sim)
        }
        c.restore()
    }

    private fun sceneIsTitle() = mode == Mode.TITLE || mode in ABOVE && backTo == Mode.TITLE

    private fun go(m: Mode) {
        backTo = mode; mode = m
        letGo(); ui.selected = -1; ui.placing = null
    }

    private fun letGo() { stickId = -1; actId = -1; strikeId = -1; pressSlot = -1; pressId = -1 }

    private fun buzz(kind: Int) { if (ui.buzz) performHapticFeedback(kind) }
    private fun tick() = buzz(HapticFeedbackConstants.KEYBOARD_TAP)

    /** What can be pressed right now. For tests. */
    internal fun buttons(): List<Hud.Hit> = hud.hits

    private fun keepNotes() { try { notes.writeText(journal.write()) } catch (_: IOException) { } }

    fun save() {
        sinceSave = 0f
        if (sim.dead || sceneIsTitle()) return
        keepNotes()
        // Write beside the old save, then swap, so a crash cannot lose both.
        try {
            val tmp = File(file.path + ".tmp")
            tmp.outputStream().use { Save.write(sim, it) }
            if (tmp.renameTo(file)) { ui.saved = "${sim.hero.title}, day ${sim.day}, ${sim.season.title}"; prefs.edit().putString("saved", ui.saved).apply() }
        } catch (_: IOException) { }
    }

    /** Leaving the app: keep the world and stop the clock. */
    fun suspendGame() {
        save()
        if (mode in PANELS || mode == Mode.PLAY) go(Mode.PAUSE)
        last = 0L
    }

    /** False when there is nowhere further back to go. */
    fun back(): Boolean {
        when (mode) {
            Mode.TITLE -> return false
            Mode.PLAY -> if (ui.placing != null) ui.placing = null else press("pause")
            Mode.PAUSE, Mode.WON -> go(Mode.PLAY)
            Mode.OVER -> press("title")
            in PANELS -> go(Mode.PLAY)
            else -> go(backTo)
        }
        return true
    }

    private fun num(id: String) = id.dropWhile { !it.isDigit() }.toIntOrNull() ?: 0

    fun press(id: String) {
        if (id != "none") tick()
        when {
            id == "new" -> { if (!journal.unlocked(ui.hero)) ui.hero = Hero.PIM; go(Mode.NEW) }
            id == "begin" -> { file.delete(); journal.games++; begin(Sim(System.nanoTime(), hero = ui.hero).also { it.gentle = ui.gentle }); save() }
            id == "continue" -> resume()
            id.startsWith("hero") -> Hero.entries[num(id)].let { if (journal.unlocked(it)) { ui.hero = it; prefs.edit().putInt("hero", it.ordinal).apply() } }
            id == "gentle" || id == "hard" -> { ui.gentle = id == "gentle"; prefs.edit().putBoolean("gentle", ui.gentle).apply() }
            id == "help" -> { ui.helpPage = 0; go(Mode.HELP) }
            id == "next" -> ui.helpPage++
            id == "journal" -> { ui.entry = -1; go(Mode.JOURNAL) }
            id.startsWith("page") -> { ui.journalTab = num(id); ui.entry = -1 }
            id.startsWith("entry") -> ui.entry = num(id)
            id == "settings" -> go(Mode.SETTINGS)
            id == "sound" -> { ui.sound = !ui.sound; sound?.on = ui.sound; keep("sound", ui.sound) }
            id == "buzz" -> { ui.buzz = !ui.buzz; keep("buzz", ui.buzz) }
            id == "autolight" -> { ui.autoLight = !ui.autoLight; sim.autoLight = ui.autoLight; keep("autolight", ui.autoLight) }
            id == "lefty" -> { ui.lefty = !ui.lefty; keep("lefty", ui.lefty) }
            id == "ink" -> { ui.ink = !ui.ink; keep("ink", ui.ink) }
            id == "turn" -> { ui.turn = Turn.entries[(ui.turn.ordinal + 1) % Turn.entries.size]; prefs.edit().putInt("turn", ui.turn.ordinal).apply(); onTurn?.invoke(ui.turn) }
            id == "hints" -> { ui.hints = !ui.hints; keep("hints", ui.hints) }
            id == "back" -> if (backTo == Mode.OVER) { mode = Mode.OVER } else go(backTo)
            id == "pause" -> { go(Mode.PAUSE); save() }
            id == "resume" || id == "close" -> go(Mode.PLAY)
            id == "title" -> { save(); go(Mode.TITLE); sim = Sim(7).also { dress(it) } }
            id == "map" -> { hud.survey(sim.world); go(Mode.MAP) }

            id == "craft" -> { go(Mode.CRAFT); ui.page = 0; ui.hint = ""; ui.recipeBack.clear(); if (ui.recipe == null || hud.recipes(sim, ui.tab).none { it.makes == ui.recipe }) ui.recipe = hud.recipes(sim, ui.tab).firstOrNull()?.makes }
            id.startsWith("tab") -> { ui.tab = num(id); ui.page = 0; ui.hint = ""; ui.recipeBack.clear(); ui.recipe = hud.recipes(sim, ui.tab).let { l -> l.firstOrNull { sim.canCraft(it) } ?: l.firstOrNull() }?.makes }
            id == "more" -> ui.page = if ((ui.page + 1) * 20 < hud.recipes(sim, ui.tab).size) ui.page + 1 else 0
            id == "make" || id.startsWith("many") -> ui.recipe?.let { recipeFor(it) }?.let { r ->
                repeat(if (id == "make") 1 else num(id)) { if (sim.canCraft(r) || id == "make") sim.craft(r) }
                ui.hint = sim.message
            }
            id == "pin" -> sim.pinned = if (sim.pinned == ui.recipe) null else ui.recipe
            id == "pinned" -> sim.pinned?.let { recipeFor(it) }?.let { r ->
                if (sim.canCraft(r)) { sim.craft(r); sim.pinned = null } else { go(Mode.CRAFT); ui.tab = r.makes.group.ordinal + 1; ui.page = 0; ui.recipe = r.makes; ui.recipeBack.clear(); ui.hint = "" }
            }
            id.startsWith("pick") -> { ui.recipe = Item.valueOf(id.drop(4)); ui.recipeBack.clear(); ui.hint = "" }
            id == "recipeback" -> if (ui.recipeBack.isNotEmpty()) {
                val (prev, tab) = ui.recipeBack.removeAt(ui.recipeBack.lastIndex)
                ui.recipe = prev; ui.tab = tab; ui.page = 0; ui.hint = ""
            }
            id.startsWith("need") -> Item.valueOf(id.drop(4)).let { i ->
                val r = recipeFor(i)
                ui.hint = i.from
                if (r != null) {
                    ui.recipe?.takeIf { it != i }?.let { cur -> if (ui.recipeBack.size < 8) ui.recipeBack += cur to ui.tab }
                    ui.recipe = i; ui.tab = i.group.ordinal + 1; ui.page = 0
                }
            }

            id == "alike" -> ui.chest?.let { sim.stashAlike(it) }
            id.startsWith("out") -> ui.chest?.let { sim.unstash(it, num(id)) }
            id.startsWith("in") -> ui.chest?.let { sim.stash(it, num(id)) }

            id == "eat" -> sim.eatSomething()
            id == "sort" -> { sim.sortPack(); ui.selected = -1 }
            id == "light" -> sim.slots.indexOfFirst { it.on && it.item.wear == Wear.LIGHT }.let { on ->
                val i = if (on >= 0) on else listOf(Item.BRASS_LANTERN, Item.LANTERN, Item.TORCH).firstNotNullOfOrNull { l -> sim.slots.indexOfFirst { it.item == l }.takeIf { it >= 0 } } ?: return
                sim.useSlot(i)
            }
            id == "takedown" -> sim.takeDown()
            id == "dodge" -> sim.dodge()
            id == "stoke" -> sim.stokeNearby()
            id == "unplace" -> ui.placing = null
            id.startsWith("use") -> { ui.selected = -1; use(num(id)) }
            id.startsWith("one") -> sim.dropSlot(num(id), all = false)
            id.startsWith("drop") -> { sim.dropSlot(num(id)); ui.selected = -1 }
        }
    }

    private fun keep(name: String, v: Boolean) = prefs.edit().putBoolean(name, v).apply()

    /** A tap on something in the pack. Things that get set down are shown where they will land first. */
    private fun use(i: Int) {
        val it = sim.slots.getOrNull(i)?.item ?: return
        when {
            it.places != null -> ui.placing = if (ui.placing == it) null else it
            sim.verb(it) == null -> ui.selected = i
            else -> sim.useSlot(i)
        }
    }

    private fun setDown() {
        val i = sim.slots.indexOfFirst { it.item == ui.placing }
        if (i >= 0) sim.useSlot(i)
        if (ui.placing?.let { sim.has(it) } != true) ui.placing = null
    }

    private fun resume() {
        val s = try { file.inputStream().use { Save.read(it) } } catch (_: IOException) { null }
        if (s != null) { begin(s); return }
        // Never throw away a save we couldn't read: set it aside and say so.
        file.renameTo(File(file.path + ".unread"))
        ui.saved = "That save could not be read"
    }

    private fun begin(s: Sim) {
        s.slots.forEach { journal.found += it.item }
        s.log = journal; s.autoLight = ui.autoLight
        sim = s
        ui.recipe = null; ui.tab = 0
        go(Mode.PLAY)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex; val id = e.getPointerId(i)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> down(e.getX(i) / unit, e.getY(i) / unit, id)
            MotionEvent.ACTION_MOVE -> for (k in 0 until e.pointerCount) if (e.getPointerId(k) == stickId) drag(e.getX(k) / unit, e.getY(k) / unit)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> up(id)
            MotionEvent.ACTION_CANCEL -> letGo()
        }
        return true
    }

    private fun down(x: Float, y: Float, id: Int) {
        val hit = hud.hits.lastOrNull { it.box.contains(x, y) }?.id
        val walkSide = if (ui.lefty) x > hud.w * .5f else x < hud.w * .5f
        when {
            hit == "act" && mode == Mode.PLAY -> { if (ui.placing != null) setDown() else actId = id; ui.selected = -1 }
            hit == "strike" && mode == Mode.PLAY -> strikeId = id
            hit != null && hit.startsWith("slot") -> { pressSlot = num(hit); pressId = id; pressAge = 0f; ui.selected = -1 }
            hit != null -> press(hit)
            mode != Mode.PLAY -> Unit
            walkSide && stickId < 0 -> {
                stickId = id; ui.selected = -1; stickAge = 0f; stickFar = false
                stick[0] = x; stick[1] = y; stick[2] = 0f; stick[3] = 0f
            }
            else -> { ui.selected = -1; touchGround(x, y) }
        }
    }

    /** A tap on the world: go there, or go and deal with what is there. */
    private fun touchGround(x: Float, y: Float) {
        val z = zoom
        val (wx, wy) = scene.spotAt(sim, x * unit / z, y * unit / z, width / z, height / z)
        if (ui.placing == null) { sim.tapAt(wx, wy); return }
        val d = hypot(wx - sim.x, wy - sim.y).coerceAtLeast(1f)
        sim.faceX = (wx - sim.x) / d; sim.faceY = (wy - sim.y) / d
    }

    private fun drag(x: Float, y: Float) {
        var dx = (x - stick[0]) / 40; var dy = (y - stick[1]) / 40
        val d = hypot(dx, dy)
        if (d > .2f) stickFar = true
        if (d > 1) { dx /= d; dy /= d }
        stick[2] = dx; stick[3] = dy
    }

    private fun up(id: Int) {
        if (id == stickId) { stickId = -1; if (!stickFar && stickAge < .3f) touchGround(stick[0], stick[1]) }
        if (id == actId) actId = -1
        if (id == strikeId) strikeId = -1
        if (id == pressId) { if (pressSlot >= 0) { tick(); use(pressSlot) }; pressSlot = -1; pressId = -1 }
    }

    companion object {
        /** World units from top to bottom of the screen, and from side to side when it is upright. */
        const val VIEW = 600f
        const val TALL = 640f
        /** Sheets that open over a game in progress. */
        private val PANELS = setOf(Mode.CRAFT, Mode.CHEST, Mode.MAP)
        /** Sheets that can open over the title as well. */
        private val ABOVE = setOf(Mode.JOURNAL, Mode.SETTINGS, Mode.HELP, Mode.NEW)
    }
}
