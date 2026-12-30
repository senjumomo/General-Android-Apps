package com.longebb.game

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.random.Random

class Slot(val item: Item, var count: Int, var dur: Int = item.durability, var fresh: Float = 1f, var on: Boolean = false)

enum class Cue {
    PICK, CHOP, MINE, HIT, HURT, EAT, CRAFT, PLACE, DENY, FIRE, TIDE_IN, TIDE_OUT, MEND, WIN, DIE,
    BELL, BOOM, SPLASH, WHISTLE, BLOCK, PAGE, ROAR, BREAK,
}

enum class FxKind { CHIP, SPARK, INK, BLOOD, LEAF, SPLASH, DUST }

/** A short-lived world particle driven by the sim. */
class Fx(val kind: FxKind, var x: Float, var y: Float, var z: Float, var vx: Float, var vy: Float, var vz: Float, var life: Float, val maxLife: Float, val size: Float)

/** A floating ink number or short callout above an event. */
class Pop(val text: String, var x: Float, var y: Float, val color: Int, var age: Float = 0f, val maxAge: Float = 1.05f)

/** A shadow that manifests when your nerve breaks. */
class Wraith(var x: Float, var y: Float, var hp: Float = 36f, var hurt: Float = 0f, var windup: Float = 0f, var cooldown: Float = 0f, var faceLeft: Boolean = false)

/** [flame] is how high off the ground the fire in it burns, for throwing shadows; 0 for cold lights, which throw none. */
class Light(val x: Float, val y: Float, val r: Float, val warm: Boolean = false, val flame: Float = 0f)

/** Something just picked up, for the running list at the side of the screen. */
class Gain(val item: Item, var count: Int, var age: Float = 0f)

/** The whole game, with no Android in it. Call [step]; read the fields to draw. */
class Sim(val seed: Long, fresh: Boolean = true, val hero: Hero = Hero.PIM) {
    val surface = World(seed)
    val caves = World(seed xor 0x7EA5, cave = true)
    var world = surface
        internal set
    val rng = Random(seed xor 0x5EA)
    private val fxRng = Random(seed xor 0xF1F1)
    private val beasts = Beasts(this)
    var log = Journal()

    var x = World.MID
    var y = World.MID + 60f
    var faceX = 1f
    var faceY = 0f
    var faceLeft = false
    var walking = false
    var stride = 0f
    var health = hero.maxHealth
    var belly = 100f
    var dry = 100f
    var nerve = 100f
    var time = 0f
    var stage = 0
    var won = false
    var dead = false
    /** Gentle games wake you at the lamp instead of ending. */
    var gentle = false
    val mended = HashMap<Item, Int>()
    val slots = ArrayList<Slot>()
    val learned = HashSet<Item>()
    val boons = HashMap<Boon, Float>()
    var pinned: Item? = null

    var mouthX = World.MID
    var mouthY = World.MID
    var graveX = 0f
    var graveY = 0f
    var graveCave = false
    var hasGrave = false
    var widowFell = -99

    // What the player is doing with their thumbs
    var moveX = 0f
    var moveY = 0f
    var acting = false
    var striking = false
    var autoLight = false
    /** Seen on an upright screen, which shows less to either side and much more above and below. Not saved. */
    var upright = false

    internal var cooldown = 0f
    var swing = 0f
    var swingItem: Item? = null
    var hurtFlash = 0f
    /** A storm jar or flare going off. */
    var flash = 0f
    /** Seconds the tide glass still holds the clock. */
    var held = 0f
    /** Seconds the Widow keeps your light out. */
    var snuffed = 0f
    /** Seconds the Toller's bell keeps you slow. */
    var rung = 0f
    private var shieldRest = 0f
    private var lampTick = 0f
    private var miteTick = 30f
    private var wraithTick = 12f
    private var autoLit = false
    private var hushed = false
    var dashTime = 0f
        private set
    private var dashX = 0f
    private var dashY = 0f
    var dodgeCool = 0f
        private set
    private var iFrames = 0f
    private var steerDir = 0
    private var steerLeft = 0f

    /** Set when an action wants a panel opened: a bench, kiln, pot or chest. */
    var opened: Thing? = null
    private var ranThisHold = false
    private var lastKind: Kind? = null
    private var errand: Thing? = null
    private var hunt: Mob? = null
    private var errandX = 0f
    private var errandY = 0f
    private var errandLeft = 0f

    /** Drained by the view each frame for sound. */
    val cues = ArrayList<Cue>()
    val gains = ArrayList<Gain>()
    val fx = ArrayList<Fx>()
    val pops = ArrayList<Pop>()
    val wraiths = ArrayList<Wraith>()
    val dread get() = ((45f - nerve) / 45f).coerceIn(0f, 1f)
    var shake = 0f
    internal var hitstop = 0f
    private var stepDist = 0f
    var chilled = false
        private set
    var drowning = false
        private set
    var message = ""
    var messageAge = 99f
    var banner = ""
    var bannerSub = ""
    var bannerAge = 99f

    val day get() = (time / DAY).toInt() + 1
    val phase get() = (time % DAY) / DAY
    /** Every fifth night the tide comes in higher and hungrier. */
    val kingTide get() = day % 5 == 0
    /** The tide over the open seabed, wherever you happen to be. */
    val skyTide get() = tideAt(phase)
    /** How drowned it is where you are standing. It never leaves the trench. */
    val tide get() = if (world.cave) .9f else skyTide
    val season get() = seasonOn(day)
    private val year get() = (day - 1) / (SEASON * Season.entries.size)
    /** 0 to 1: how hard a salt wind is blowing right now. */
    val gust: Float get() {
        if (season != Season.WINDS || world.cave) return 0f
        val k = time % 46f
        return (min(k, 13f - k) / 1.5f).coerceIn(0f, 1f)
    }

    init {
        if (fresh) {
            surface.generate()
            when (hero) {
                Hero.PIM -> give(Item.TORCH, 1).also { give(Item.TORCH, 1) }
                Hero.OLLA -> { give(Item.JAM, 2); give(Item.SALT, 4) }
                Hero.MARROW -> give(Item.HARPOON, 1)
                Hero.FENN -> { give(Item.SCRAP, 6); repeat(2) { learn() } }
                Hero.SUNNY -> give(Item.SHELL, 6)
            }
            banner = "Day 1"; bannerSub = "The sea walked out this morning"; bannerAge = 0f
        }
    }

    fun say(s: String) { message = s; messageAge = 0f }
    internal fun announce(s: String, sub: String) { banner = s; bannerSub = sub; bannerAge = 0f }

    // ---- inventory ----

    fun count(i: Item) = slots.sumOf { if (it.item == i) it.count else 0 }
    fun has(i: Item) = slots.any { it.item == i }
    /** Whether a wearable is switched on. */
    fun using(i: Item) = slots.any { it.item == i && it.on }
    val lightSlot get() = slots.firstOrNull { it.on && it.item.wear == Wear.LIGHT }
    val body get() = slots.firstOrNull { it.on && it.item.wear == Wear.BODY }?.item

    /** Chests close enough to craft out of. */
    private fun chests() = world.built.filter { it.kind == Kind.CHEST && hypot(it.x - x, it.y - y) < REACH_CHEST }
    fun stock(i: Item): Int {
        var n = count(i)
        for (t in world.built) if (t.kind == Kind.CHEST && hypot(t.x - x, t.y - y) < REACH_CHEST) t.store?.forEach { if (it.item == i) n += it.count }
        return n
    }

    private fun put(into: ArrayList<Slot>, room: Int, i: Item, n: Int, dur: Int, fresh: Float): Int {
        var left = n
        for (s in into) if (s.item == i && s.count < i.stack && left > 0) {
            val k = min(left, i.stack - s.count)
            s.fresh = (s.fresh * s.count + fresh * k) / (s.count + k)
            s.count += k; left -= k
        }
        while (left > 0 && into.size < room) {
            val k = min(left, i.stack); into.add(Slot(i, k, dur, fresh)); left -= k
        }
        return left
    }

    /** Returns how many did not fit. */
    fun give(i: Item, n: Int, dur: Int = i.durability, fresh: Float = 1f): Int {
        val left = put(slots, SLOTS, i, n, dur, fresh)
        if (left < n) log.found += i
        return left
    }

    private fun drain(from: ArrayList<Slot>, i: Item, n: Int): Int {
        var left = n
        for (k in from.indices.reversed()) {
            val s = from[k]
            if (s.item != i || left == 0) continue
            val t = min(left, s.count); s.count -= t; left -= t
            if (s.count == 0) from.removeAt(k)
        }
        return left
    }

    fun take(i: Item, n: Int) {
        var left = drain(slots, i, n)
        if (left > 0) for (c in chests()) { left = drain(c.store ?: continue, i, left); if (left == 0) break }
    }

    internal fun gain(i: Item, n: Int) {
        val g = gains.firstOrNull { it.item == i && it.age < 2f }
        if (g != null) { g.count += n; g.age = 0f } else gains += Gain(i, n)
        if (gains.size > 5) gains.removeAt(0)
    }

    internal fun loot(i: Item, n: Int, tx: Float, ty: Float) {
        val left = give(i, n)
        if (left < n) gain(i, n - left)
        if (left > 0) { spill(i, left, tx, ty); say("Your pack is full") }
    }

    internal fun burst(kind: FxKind, bx: Float, by: Float, n: Int, speed: Float = 85f, z: Float = 26f, size: Float = 4f) {
        repeat(n) {
            if (fx.size >= 140) fx.removeAt(0)
            val a = fxRng.nextFloat() * World.TAU
            val sp = speed * (.45f + fxRng.nextFloat() * .85f)
            val life = .28f + fxRng.nextFloat() * .34f
            fx += Fx(kind, bx + (fxRng.nextFloat() - .5f) * 14f, by + (fxRng.nextFloat() - .5f) * 10f, z + fxRng.nextFloat() * 14f,
                cos(a) * sp, sin(a) * sp * .75f, 45f + fxRng.nextFloat() * 75f, life, life, size * (.7f + fxRng.nextFloat() * .6f))
        }
    }

    internal fun pop(text: String, px: Float, py: Float, color: Int) {
        if (pops.size >= 16) pops.removeAt(0)
        pops += Pop(text, px + (fxRng.nextFloat() - .5f) * 18f, py - 42f, color)
    }

    internal fun jolt(amount: Float, pause: Float = 0f) {
        shake = max(shake, amount)
        hitstop = max(hitstop, pause)
    }

    private fun safeDrop(tx: Float, ty: Float): Pair<Float, Float> {
        if (world.biomeAt(tx, ty) != Biome.TRENCH) return tx to ty
        // Pull drops back toward walkable ground so nothing is lost in the trench.
        for (r in 1..6) for (k in 0 until 8) {
            val a = k * World.TAU / 8f
            val px = tx + cos(a) * r * 26f
            val py = ty + sin(a) * r * 26f
            if (world.biomeAt(px, py) != Biome.TRENCH) return px to py
        }
        return if (world.biomeAt(x, y) != Biome.TRENCH) x to y else World.MID to World.MID + 40f
    }

    internal fun spill(i: Item, n: Int, tx: Float, ty: Float, dur: Int = i.durability, fresh: Float = 1f) {
        val (px, py) = safeDrop(tx, ty)
        world.add(Thing(Kind.DROP, px, py).also { it.item = i; it.count = n; it.dur = dur; it.fresh = fresh })
    }

    /** One use off a tool. Fenn's go twice as far. */
    internal fun wear(s: Slot) {
        if (hero.wear < 1f && rng.nextFloat() > hero.wear) return
        if (--s.dur > 0) return
        slots.remove(s)
        cues += Cue.BREAK
        jolt(4f)
        pop("${s.item.title} broke", x, y, 0xFFE0A184.toInt())
        say("Your ${s.item.title.lowercase()} gave out")
    }

    /** Whichever of these you own, best first. */
    internal fun best(vararg tools: Item): Slot? = tools.firstNotNullOfOrNull { t -> slots.firstOrNull { it.item == t } }

    fun sortPack() {
        val all = slots.toList()
        slots.clear()
        for (s in all.sortedWith(compareBy({ ORDER.indexOf(it.item.group) }, { it.item.ordinal }))) {
            if (s.item.stack > 1) put(slots, SLOTS, s.item, s.count, s.dur, s.fresh) else slots += s
        }
    }

    // ---- crafting ----

    fun near(at: Station) = at.kind == null || world.built.any { it.kind == at.kind && hypot(it.x - x, it.y - y) < REACH_STATION }
    fun knows(r: Recipe) = !r.paged || r.makes in learned
    fun affords(r: Recipe) = r.needs.all { stock(it.first) >= it.second }
    fun canCraft(r: Recipe) = knows(r) && near(r.at) && affords(r)

    fun craft(r: Recipe): Boolean {
        if (dead || !canCraft(r)) {
            say(if (!knows(r)) "You need a logbook page for that" else if (!near(r.at)) "Stand by a ${r.at.title.lowercase()}" else "Not enough to make that")
            cues += Cue.DENY
            return false
        }
        r.needs.forEach { take(it.first, it.second) }
        val left = give(r.makes, r.count)
        if (left > 0) spill(r.makes, left, x, y + 20f)
        gain(r.makes, r.count)
        log.made += r.makes
        cues += if (r.at == Station.POT) Cue.FIRE else Cue.CRAFT
        say("Made: ${r.makes.title}")
        return true
    }

    private fun learn(): Item? {
        val left = RECIPES.filter { it.paged && it.makes !in learned }.map { it.makes }
        return left.randomOrNull(rng)?.also { learned += it }
    }

    internal fun findPage(tx: Float, ty: Float) {
        val i = learn() ?: return spill(Item.AMBERGRIS, 1, tx, ty)
        cues += Cue.PAGE
        announce("Logbook page", "You can now make: ${i.title}")
    }

    // ---- using things ----

    /** What tapping a slot will do, or null when there is nothing to do with it. */
    fun verb(i: Item) = when {
        i.food > 0 -> "Eat"
        i.places != null -> "Set down"
        i.wear == Wear.LIGHT -> if (using(i)) "Put out" else "Light"
        i.wear != null -> if (using(i)) "Take off" else "Wear"
        i == Item.MENDING_KIT -> "Mend"
        i == Item.THROW_NET -> "Throw"
        i in setOf(Item.FLARE, Item.TIDE_GLASS, Item.WHISTLE, Item.STORM_JAR) -> "Use"
        else -> null
    }

    fun useSlot(i: Int) {
        val s = slots.getOrNull(i) ?: return
        if (dead) return
        val it = s.item
        when {
            it.food > 0 -> eat(s)
            it.places != null -> place(s)
            it.wear != null -> toggle(s)
            it == Item.MENDING_KIT -> {
                val w = slots.filter { q -> q.item.durability > 0 && q.item != Item.TORCH && q.dur < q.item.durability }.minByOrNull { q -> q.dur / q.item.durability.toFloat() }
                if (w == null) { deny("Nothing needs mending"); return }
                w.dur = min(w.item.durability, w.dur + (w.item.durability * .7f).toInt())
                spend(s); cues += Cue.CRAFT; say("Mended your ${w.item.title.lowercase()}")
            }
            it == Item.THROW_NET -> {
                val m = world.mobs.filter { q -> hypot(q.x - x, q.y - y) < 340f && !q.beast.boss }.minByOrNull { q -> hypot(q.x - x, q.y - y) - if (beasts.hostile(q)) 200 else 0 }
                if (m == null) { deny("Nothing close enough to net"); return }
                m.pinned = 6f; m.windup = 0f; spend(s); cues += Cue.PICK; say("Netted!")
            }
            it == Item.FLARE -> {
                world.add(Thing(Kind.FLARE, x, y - 10f).also { t -> t.fuel = 15f })
                spend(s); flash = .5f; cues += Cue.BOOM
            }
            it == Item.STORM_JAR -> {
                spend(s); flash = 1f; cues += Cue.BOOM
                for (m in world.mobs.toList()) if (hypot(m.x - x, m.y - y) < 260f) beasts.wound(m, 70f)
            }
            it == Item.WHISTLE -> { beasts.scare(440f, 8f); wear(s); cues += Cue.WHISTLE }
            it == Item.TIDE_GLASS -> {
                if (skyTide > .15f) { deny("The tide is already in"); return }
                held += 60f; wear(s); cues += Cue.PAGE; say("The clock stops for a minute")
            }
            else -> say("${it.title}: ${it.blurb}")
        }
    }

    private fun deny(why: String) { say(why); cues += Cue.DENY }
    private fun spend(s: Slot) { if (--s.count <= 0) slots.remove(s) }

    private fun eat(s: Slot) {
        val f = hero.feast.takeIf { s.item.keeps > 4 } ?: 1f
        val healed = s.item.heal * f
        belly = min(100f, belly + s.item.food * f)
        health = (health + healed).coerceIn(1f, hero.maxHealth)
        val nerveDelta = when {
            s.item == Item.ROT -> -12f
            s.item.raw -> -4f
            s.item == Item.CAPTAINS_CAKE -> 50f
            s.item.boon != null || s.item.keeps > 4f -> 15f * f
            s.item == Item.ROAST || s.item == Item.GRILLED || s.item == Item.TOASTED -> 5f
            else -> 0f
        }
        if (nerveDelta != 0f) nerve = (nerve + nerveDelta).coerceIn(0f, 100f)
        if (healed >= 1f) pop("+${healed.toInt()} HP", x, y, 0xFF9FB88A.toInt())
        else if (healed <= -1f) pop("${healed.toInt()} HP", x, y, 0xFFE07A5F.toInt())
        s.item.boon?.let { b -> boons[b] = b.seconds; say("${b.title} for ${b.seconds.toInt()} seconds") }
        if (s.item == Item.CAPTAINS_CAKE) for (b in Boon.entries) boons[b] = b.seconds
        spend(s); cues += Cue.EAT
    }

    /** Short cooldown sidestep with brief invulnerability frames. */
    fun dodge(): Boolean {
        if (dead || dodgeCool > 0f || dashTime > 0f) return false
        val len = hypot(moveX, moveY)
        if (len > .15f) { dashX = moveX / len; dashY = moveY / len }
        else { dashX = faceX; dashY = faceY }
        faceX = dashX; faceY = dashY
        if (abs(dashX) > .1f) faceLeft = dashX < 0
        dashTime = .17f; iFrames = .28f; dodgeCool = 2.1f
        dropErrand(); cues += Cue.SPLASH
        burst(FxKind.DUST, x, y, 6, 85f, 6f, 4f)
        return true
    }

    /** A nearby burning fire that can take driftwood while the main button is busy cooking. */
    val stokeable: Thing? get() {
        if (!has(Item.TIMBER) || target?.label != "Cook") return null
        return world.built.firstOrNull {
            (it.kind == Kind.FIRE || it.kind == Kind.HEARTH) && it.fuel > 0f &&
                it.fuel < (if (it.kind == Kind.HEARTH) 480f else 150f) - 10f &&
                hypot(it.x - x, it.y - y) < it.kind.radius + 54f
        }
    }

    fun stokeNearby() {
        val f = stokeable ?: return
        val full = if (f.kind == Kind.HEARTH) 480f else 150f
        take(Item.TIMBER, 1); f.fuel = min(full, f.fuel + 40f); f.shake = .6f
        cues += Cue.FIRE; burst(FxKind.SPARK, f.x, f.y, 5, 80f, 22f, 3.2f)
    }

    /** Tapping the belly gauge: eat whatever is plainest and will spoil soonest. */
    fun eatSomething() {
        val s = slots.filter { it.item.food > 0 && it.item.heal >= 0 && it.item.boon == null }
            .minByOrNull { (if (it.item.keeps > 0f) it.fresh * it.item.keeps else 999f) * 10f + it.item.food * .2f }
        when {
            s == null -> deny(if (slots.any { it.item.food > 0 }) "Only raw food or treats left. Tap one to eat it" else "Nothing to eat")
            belly > 97f -> deny("You're full")
            else -> eat(s)
        }
    }

    /** Classic Don't Starve-style character commentary when inspecting an item. */
    fun inspect(i: Item): String {
        val voice = when (hero) {
            Hero.OLLA -> when (i) {
                Item.MEAT, Item.FISH -> "Give me a flame and two minutes."
                Item.GRAPES -> "Sweet enough for jam if I stop eating them."
                Item.ROT -> "Even I can't save that."
                Item.POT -> "Now we're properly at sea."
                Item.CHOWDER, Item.STEW, Item.CAPTAINS_CAKE -> "My finest work."
                Item.AMBERGRIS -> "Worth a galley full of spices."
                else -> i.blurb
            }
            Hero.MARROW -> when (i) {
                Item.WIDOW_LURE -> "I heard stories about her in the deep dark."
                Item.BELL_HEART -> "Still humming. Don't like it."
                Item.LANTERN, Item.BRASS_LANTERN -> "Good brass never fails a diver."
                Item.BOOTS -> "Feels just like the old lead shoes."
                Item.HARPOON, Item.TRIDENT -> "Heavy enough to answer back."
                else -> i.blurb
            }
            Hero.FENN -> when (i) {
                Item.BENCH -> "A flat plank is half an engine."
                Item.KILN -> "Hot enough to bend salt and wreck-plate."
                Item.SCRAP, Item.BRASS -> "Every rivet remembers a ship."
                Item.TIDE_GLASS -> "Time keeps better than I thought."
                Item.STORM_JAR -> "Best opened at arm's length. Or longer."
                else -> i.blurb
            }
            Hero.SUNNY -> when (i) {
                Item.SHELL -> "Pretty. I've got a jar of these at home."
                Item.TORCH, Item.LANTERN, Item.BRASS_LANTERN -> "Finally, something I don't have to squint at."
                Item.DRIFTFIRE, Item.HEARTH -> "Not the sun, but it'll do."
                Item.LENS -> "Point that somewhere else, would you?"
                Item.GRAPES -> "Beach snacks!"
                Item.ROT -> "I'm making this face on purpose now."
                Item.WIDOW_LURE, Item.BELL_HEART -> "I'd like to go back up to the sunny bit."
                else -> i.blurb
            }
            Hero.PIM -> when (i) {
                Item.LENS -> "The lamp's been waiting a long time for this."
                Item.TORCH, Item.LANTERN, Item.BRASS_LANTERN -> "Keep the dark at arm's length."
                Item.DRIFTFIRE, Item.HEARTH -> "Better than wet boots."
                Item.BELL_HEART -> "Too loud for my pockets."
                Item.WIDOW_LURE -> "It burns colder than it looks."
                else -> i.blurb
            }
        }
        return voice
    }

    private fun toggle(s: Slot) {
        if (s.item == Item.BRASS_LANTERN && !s.on && s.dur <= 0 && !refill(s)) return
        val on = !s.on
        for (o in slots) if (o.item.wear == s.item.wear) o.on = false
        s.on = on
        if (s.item.wear == Wear.LIGHT) { autoLit = false; hushed = !on; cues += Cue.FIRE } else { cues += Cue.PLACE; say(if (on) "Wearing: ${s.item.title}" else "${s.item.title} off") }
    }

    private fun refill(s: Slot): Boolean {
        if (stock(Item.OIL) <= 0) { deny("The lantern needs lamp oil"); s.on = false; return false }
        take(Item.OIL, 1); s.dur = s.item.durability
        say("Refilled the brass lantern")
        return true
    }

    /** Where something would land if set down now, and whether it fits. Walls and gates keep to a grid. */
    fun spot(k: Kind): Triple<Float, Float, Boolean> {
        var px = x + faceX * (k.radius + 36f); var py = y + faceY * (k.radius + 36f)
        if (k == Kind.WALL || k == Kind.GATE) { px = round(px / 50) * 50; py = round(py / 50) * 50 }
        return Triple(px, py, world.free(px, py, k.radius) && hypot(px - x, py - y) >= min(k.radius + 10f, 34f))
    }

    private fun place(s: Slot) {
        val k = s.item.places!!
        val (px, py, ok) = spot(k)
        if (!ok) { deny("No room there"); return }
        world.add(Thing(k, px, py).also { t ->
            t.hp = if (k == Kind.TENT) 4 else World.toughness(k)
            when (k) {
                Kind.FIRE -> t.fuel = 70f
                Kind.GLOW -> t.fuel = 330f
                Kind.DECOY -> t.fuel = 75f
                Kind.TRAP -> { t.regrow = trapTime(); t.count = 1 }
                Kind.CHEST -> t.store = ArrayList()
                else -> Unit
            }
        })
        spend(s); cues += Cue.PLACE
    }

    private fun trapTime() = DAY * (.3f + rng.nextFloat() * .4f)

    fun dropSlot(i: Int, all: Boolean = true) {
        val s = slots.getOrNull(i) ?: return
        val n = if (all) s.count else 1
        s.count -= n
        if (s.count <= 0) slots.removeAt(i)
        spill(s.item, n, x - faceX * 72f, y - faceY * 72f, s.dur, s.fresh)
    }

    /** Something you built, close enough to pick back up. */
    val removable: Thing? get() = world.built.filter { it.kind in MOVABLE && hypot(it.x - x, it.y - y) < it.kind.radius + 48f }.minByOrNull { hypot(it.x - x, it.y - y) }

    fun takeDown() {
        val t = removable ?: return
        t.store?.forEach { spill(it.item, it.count, t.x + rng.nextInt(-40, 40), t.y + rng.nextInt(-30, 30), it.dur, it.fresh) }
        when (t.kind) {
            Kind.RACK -> if (t.count > 0) {
                if (t.regrow <= 0) spill(Item.JERKY, t.count, t.x, t.y + 10f)
                else spill(t.item ?: Item.MEAT, t.count, t.x, t.y + 10f)
            }
            Kind.BARREL -> if (t.count > 0) {
                if (t.regrow <= 0) spill(Item.RATION, t.count * 2, t.x, t.y + 10f)
                else { spill(t.item ?: Item.MEAT, t.count, t.x - 14f, t.y + 10f); spill(Item.SALT, t.count, t.x + 14f, t.y + 10f) }
            }
            else -> t.item?.let { if (t.count > 0) spill(it, t.count, t.x, t.y + 10f) }
        }
        world.remove(t)
        loot(t.kind.item!!, 1, t.x, t.y)
        cues += Cue.PLACE
    }

    // ---- chests ----

    fun stash(c: Thing, i: Int) {
        val s = slots.getOrNull(i) ?: return
        val left = put(c.store ?: return, CHEST_ROOM, s.item, s.count, s.dur, s.fresh)
        if (left == s.count) deny("The chest is full")
        s.count = left
        if (left == 0) slots.remove(s) else s.on = false
        cues += Cue.PICK
    }

    fun unstash(c: Thing, i: Int) {
        val s = c.store?.getOrNull(i) ?: return
        val left = give(s.item, s.count, s.dur, s.fresh)
        if (left == s.count) deny("Your pack is full")
        s.count = left
        if (left == 0) c.store!!.remove(s)
        cues += Cue.PICK
    }

    /** Everything the chest already holds some of. */
    fun stashAlike(c: Thing) {
        val kinds = c.store?.map { it.item }?.toSet() ?: return
        for (s in slots.toList()) if (s.item in kinds && s.item.stack > 1) { val i = slots.indexOf(s); if (i >= 0) stash(c, i) }
    }

    // ---- light ----

    val lights = ArrayList<Light>()

    private fun findLights() {
        lights.clear()
        val squeeze = if (kingTide && !world.cave) .82f else 1f
        for (t in world.built) {
            val r = when (t.kind) {
                Kind.FIRE -> if (t.fuel > 0) 130f + 120f * min(1f, t.fuel / 90f) else 0f
                Kind.HEARTH -> if (t.fuel > 0) 170f + 130f * min(1f, t.fuel / 120f) else 0f
                Kind.LAMP_POST -> if (t.fuel > 0 && tide > .05f) 215f else 0f
                Kind.GLOW -> 84f
                Kind.FLARE -> 350f * min(1f, t.fuel)
                else -> 0f
            }
            val flame = when (t.kind) { Kind.FIRE -> 44f; Kind.HEARTH -> 50f; Kind.LAMP_POST -> 95f; Kind.FLARE -> 38f; else -> 0f }
            if (r > 0) lights += Light(t.x, t.y, r * squeeze, t.kind == Kind.FIRE || t.kind == Kind.HEARTH, flame)
        }
        if (world.cave) world.near(x, y, 800f) {
            if (it.kind == Kind.GLOWCAP && it.regrow <= 0) lights += Light(it.x, it.y, 92f)
            if (it.kind == Kind.CAVE_ROPE) lights += Light(it.x, it.y + 30f, 170f)
        } else if (stage > 0) lights += Light(World.MID, World.MID - 60f, LAMP_REACH[stage], true, 330f)
        tendLight()
        if (snuffed <= 0) when (lightSlot?.item) {
            Item.TORCH -> lights += Light(x, y, 132f * squeeze, flame = 62f)
            Item.LANTERN -> lights += Light(x, y, 168f * squeeze, flame = 48f)
            Item.BRASS_LANTERN -> lights += Light(x, y, 215f * squeeze, flame = 48f)
            else -> Unit
        }
        if (Boon.GLOW in boons) lights += Light(x, y, 125f)
    }

    /** Lights the best thing you carry when the dark comes, and saves it when there is light already. */
    private fun tendLight() {
        val on = lightSlot
        val safe = tide < .1f || litAt(x, y, -35f)
        if (safe) hushed = false
        if (!autoLight) return
        if (on == null && !hushed && tide > .3f && !litAt(x, y)) {
            val s = slots.firstOrNull { it.item == Item.BRASS_LANTERN && (it.dur > 0 || has(Item.OIL)) } ?: best(Item.LANTERN, Item.TORCH) ?: return
            if (s.dur <= 0 && !refill(s)) return
            s.on = true; autoLit = true; cues += Cue.FIRE
        } else if (on != null && autoLit && safe) { on.on = false; autoLit = false }
    }

    fun litAt(px: Float, py: Float, margin: Float = 0f) = lights.any { hypot(it.x - px, it.y - py) < it.r + margin }

    // ---- the action button ----

    class Target(
        val label: String, val what: String, val x: Float, val y: Float, val reach: Float, val ready: Boolean,
        val pace: Float = .42f, val panel: Boolean = false, val thing: Thing? = null, val mob: Mob? = null, val run: () -> Unit,
    )

    var target: Target? = null
        private set
    /** The nearest beast, for the strike button. */
    var foe: Target? = null
        private set

    private fun findTargets() {
        var pick: Target? = null; var score = SEEK
        var enemy: Target? = null; var gap = 300f
        fun offer(t: Target, bias: Float) {
            val s = hypot(t.x - x, t.y - y) - t.reach + bias
            if (s < score) { score = s; pick = t }
        }
        val net = best(Item.HAND_NET)
        for (m in world.mobs) {
            val d = hypot(m.x - x, m.y - y)
            if (d > 340f || m.beast == Beast.MIMIC && !m.awake) continue
            val hit = beasts.strikeAt(m)
            if (d < gap) { gap = d; enemy = hit }
            if (beasts.hostile(m)) offer(hit, -60f)
            else if (net != null && (m.beast == Beast.JELLY || m.beast == Beast.SKITTER)) offer(Target("Net", m.beast.title, m.x, m.y, 74f, true, mob = m) {
                swingItem = Item.HAND_NET; world.mobs.remove(m); wear(net); cues += Cue.PICK
                loot(if (m.beast == Beast.JELLY) Item.JELLY else Item.MEAT, if (m.beast == Beast.JELLY) 2 else 1, m.x, m.y)
            }, 0f)
            else offer(hit, 40f)
        }
        for (w in wraiths) {
            val d = hypot(w.x - x, w.y - y)
            if (d > 340f) continue
            val wp = best(Item.TRIDENT, Item.CLUB, Item.HARPOON, Item.BRASS_HATCHET, Item.HATCHET)
            val long = wp?.item == Item.TRIDENT || wp?.item == Item.HARPOON
            val hit = Target("Strike", "Tide wraith", w.x, w.y, 24f + if (long) 78f else 52f, true) {
                swingItem = wp?.item
                val dmg = (when (wp?.item) { Item.TRIDENT -> 34f; Item.CLUB -> 28f; Item.HARPOON -> 20f; Item.BRASS_HATCHET -> 16f; Item.HATCHET -> 11f; else -> 6f }) * hero.hit * if (Boon.STRONG in boons) 1.5f else 1f
                wp?.let { wear(it) }
                cues += Cue.HIT
                w.hp -= dmg; w.hurt = 1f
                burst(FxKind.INK, w.x, w.y, 7, 120f, 30f, 4.2f)
                pop("-${round(dmg).toInt()}", w.x, w.y, 0xFFB8A2D4.toInt())
                jolt(3f, .024f)
                if (w.hp <= 0f && wraiths.remove(w)) {
                    nerve = min(100f, nerve + 18f)
                    pop("+18 Nerve", x, y, 0xFFB8A2D4.toInt())
                    spill(if (rng.nextFloat() < .25f) Item.PEARL else Item.JELLY, 1, w.x, w.y)
                    burst(FxKind.INK, w.x, w.y, 14, 140f, 28f, 4.8f)
                }
            }
            if (d < gap) { gap = d; enemy = hit }
            offer(hit, -70f)
        }
        val holding = acting && ranThisHold
        world.near(x, y, 300f) { t ->
            interact(t)?.let {
                if (!(it.panel && holding)) offer(it, (if (it.ready) 0f else 45f) + (if (it.panel) 12f else 0f) - if (holding && t.kind == lastKind) 95f else 0f)
            }
        }
        fishing()?.let { offer(it, 50f) }
        target = pick; foe = enemy
    }

    private fun fishing(): Target? {
        if (world.cave) return null
        val line = best(Item.LINE) ?: return null
        val cx = World.cell(x); val cy = World.cell(y)
        var bx = 0f; var by = 0f; var gap = 120f
        for (dy in -1..1) for (dx in -1..1) if (world.biomeAt(cx + dx, cy + dy) == Biome.TRENCH) {
            val px = x.coerceIn((cx + dx) * 100f, (cx + dx) * 100f + 100f); val py = y.coerceIn((cy + dy) * 100f, (cy + dy) * 100f + 100f)
            val d = hypot(px - x, py - y)
            if (d < gap) { gap = d; bx = px; by = py }
        }
        if (gap >= 120f) return null
        return Target("Fish", "The trench", bx, by, 95f, true, pace = 1.3f) {
            swingItem = Item.LINE; wear(line); cues += Cue.SPLASH
            burst(FxKind.SPLASH, bx, by, 6, 70f, 8f, 3.5f)
            if (rng.nextFloat() < if (tide > .3f) .62f else .4f) loot(Item.FISH, 1, x, y) else say("Nothing bites")
        }
    }

    internal fun interact(t: Thing): Target? {
        val reach = t.kind.radius + 42f
        fun act(label: String, ready: Boolean = true, panel: Boolean = false, run: () -> Unit) =
            Target(label, t.kind.title, t.x, t.y, reach, ready, panel = panel, thing = t, run = run)
        fun pickUp(label: String, days: Float, vararg what: Pair<Item, Int>) = if (t.regrow > 0) null else act(label) {
            if (days > 0) t.regrow = DAY * days else world.remove(t)
            for ((i, n) in what) loot(i, n, t.x, t.y)
            burst(FxKind.LEAF, t.x, t.y, 4, 55f, 18f, 3f)
            cues += Cue.PICK
        }
        fun work(label: String, cue: Cue, vararg tools: Item, done: (Slot) -> Unit) = if (t.regrow > 0) null else act(label, tools.any { has(it) }) {
            val tool = best(*tools)
            if (tool == null) { deny("Needs a ${tools.last().title.lowercase()}"); return@act }
            swingItem = tool.item; cues += cue; t.shake = 1f
            burst(if (cue == Cue.MINE) FxKind.SPARK else FxKind.CHIP, t.x, t.y, 5, 95f, 36f, 3.8f)
            jolt(2.2f)
            t.hp -= if (tool.item == Item.BRASS_HATCHET || tool.item == Item.BRASS_PICK) 2 else 1
            wear(tool)
            if (t.hp <= 0) { t.hp = World.toughness(t.kind); jolt(4.2f, .028f); burst(if (cue == Cue.MINE) FxKind.SPARK else FxKind.CHIP, t.x, t.y, 9, 120f, 30f, 4.5f); done(tool) }
        }
        fun panel(label: String) = act(label, panel = true) { opened = t }
        return when (t.kind) {
            Kind.EELGRASS -> pickUp("Gather", 1.5f, Item.FIBRE to 2)
            Kind.GRAPES -> pickUp("Pick", 2f, Item.GRAPES to 3)
            Kind.DRIFTWOOD -> pickUp("Gather", 0f, Item.TIMBER to 2)
            Kind.SHELLS -> pickUp("Gather", 0f, Item.SHELL to 2)
            Kind.SCRAP_HEAP -> pickUp("Scavenge", 0f, Item.SCRAP to 2)
            Kind.BONES -> pickUp("Gather", 0f, Item.BONE to 2)
            Kind.SALT_CRUST -> pickUp("Scrape", 3f, Item.SALT to 2)
            Kind.SEA_GLASS -> pickUp("Gather", 4f, Item.GLASS to 1)
            Kind.OIL_SEEP -> pickUp("Bottle", 4f, Item.OIL to 1)
            Kind.GLOWCAP -> pickUp("Pick", 3f, Item.JELLY to 1)
            Kind.SEA_KALE -> if (t.regrow > 0) null else act("Pick") {
                t.regrow = DAY * 2; cues += Cue.PICK
                loot(Item.KALE, 2, t.x, t.y); if (rng.nextFloat() < .5f) loot(Item.SEED, 1, t.x, t.y)
            }
            Kind.MAST_KELP -> work("Chop", Cue.CHOP, Item.BRASS_HATCHET, Item.HATCHET) {
                t.regrow = DAY * 4
                spill(Item.TIMBER, 4, t.x + 26f, t.y + 14f); spill(Item.FIBRE, 1, t.x - 26f, t.y + 14f)
                if (rng.nextFloat() < .2f) spill(Item.SEED, 1, t.x, t.y + 24f)
            }
            Kind.WRECK -> work("Break up", Cue.CHOP, Item.SALVAGE_BAR, Item.BRASS_HATCHET, Item.HATCHET) { tool ->
                val pry = tool.item == Item.SALVAGE_BAR
                world.remove(t)
                spill(Item.SCRAP, if (pry) 8 else 4, t.x + 20f, t.y); spill(Item.TIMBER, 3, t.x - 24f, t.y)
                if (pry && rng.nextFloat() < .5f) spill(Item.BRASS, 1, t.x, t.y + 22f)
                if (rng.nextFloat() < if (pry) .3f else .15f) findPage(t.x, t.y)
            }
            Kind.BOULDER -> work("Mine", Cue.MINE, Item.BRASS_PICK, Item.PICK) {
                world.remove(t)
                spill(Item.STONE, 4, t.x + 16f, t.y); spill(Item.SHELL, 1, t.x - 18f, t.y)
            }
            Kind.CLAM -> work("Prise", Cue.MINE, Item.BRASS_PICK, Item.PICK) {
                world.remove(t)
                spill(Item.PEARL, 1, t.x + 16f, t.y); spill(Item.MEAT, 1, t.x - 18f, t.y)
            }
            Kind.CORAL_TREE -> work("Break", Cue.MINE, Item.BRASS_PICK, Item.PICK) { t.regrow = DAY * 5; spill(Item.CORAL, 3, t.x + 14f, t.y + 14f) }
            Kind.CLAY_BED -> work("Dig", Cue.CHOP, Item.SPADE) { t.regrow = DAY * 3; spill(Item.CLAY, 3, t.x + 18f, t.y + 8f); spill(Item.SAND, 2, t.x - 18f, t.y + 8f) }
            Kind.WHALE -> work("Break", Cue.MINE, Item.BRASS_PICK, Item.PICK) {
                world.remove(t)
                spill(Item.BONE, 10, t.x + 30f, t.y); spill(Item.AMBERGRIS, 2, t.x - 30f, t.y); spill(Item.OIL, 4, t.x, t.y + 26f)
            }
            Kind.BURIED_CHEST -> work("Dig", Cue.CHOP, Item.SPADE) { unearth(t) }
            Kind.SATCHEL -> act("Search") {
                world.remove(t); cues += Cue.PICK
                loot(Item.JERKY, 2, t.x, t.y); loot(Item.ROPE, 2, t.x, t.y); if (rng.nextBoolean()) loot(Item.GLASS, 1, t.x, t.y)
                findPage(t.x, t.y)
            }
            Kind.CAVE_MOUTH -> act("Climb down", panel = true) { descend(t) }
            Kind.CAVE_ROPE -> act("Climb up", panel = true) { ascend() }
            Kind.FIRE, Kind.HEARTH -> tendFire(t, ::act)
            Kind.LAMP_POST -> if (t.fuel > 260f || t.fuel > 0 && !has(Item.OIL)) null else act("Fill", has(Item.OIL)) {
                if (!has(Item.OIL)) { deny("Needs lamp oil"); return@act }
                take(Item.OIL, 1); t.fuel += 240f; cues += Cue.FIRE
            }
            Kind.POT -> panel("Cook")
            Kind.BENCH -> panel("Tinker")
            Kind.KILN -> panel("Fire up")
            Kind.CHEST -> panel("Open")
            Kind.RACK -> cure(t, "Hang", 100f, null, Item.JERKY, 1, ::act)
            Kind.BARREL -> cure(t, "Salt", 150f, Item.SALT, Item.RATION, 2, ::act)
            Kind.KELP_BED -> when {
                t.count == 0 -> act("Plant", has(Item.SEED)) {
                    if (!has(Item.SEED)) { deny("Needs a kale seed"); return@act }
                    take(Item.SEED, 1); t.count = 1; t.regrow = DAY * .9f; cues += Cue.PLACE
                }
                t.regrow <= 0 -> act("Harvest") {
                    t.count = 0; cues += Cue.PICK
                    loot(Item.KALE, 4, t.x, t.y); loot(Item.SEED, if (rng.nextBoolean()) 2 else 1, t.x, t.y)
                }
                has(Item.ROT) -> act("Feed") { take(Item.ROT, 1); t.regrow *= .5f; cues += Cue.PLACE; say("The kale perks up") }
                else -> null
            }
            Kind.TRAP -> if (t.regrow > 0) null else act("Empty") {
                loot(if (rng.nextFloat() < .65f) Item.MEAT else Item.FISH, 2, t.x, t.y); cues += Cue.PICK
                if (--t.hp <= 0) { world.remove(t); say("The trap fell apart") } else t.regrow = trapTime()
            }
            Kind.TENT -> act("Sleep", tide > .25f && !world.cave, panel = true) { sleep(t, 35f) }
            Kind.BEDROLL -> act("Sleep", tide > .25f && !world.cave && litAt(x, y), panel = true) {
                if (!litAt(x, y) && tide > .25f) deny("Too dark. Sleep beside a light") else sleep(t, 15f)
            }
            Kind.TIDE_BELL -> if (t.regrow > 0) null else act("Ring", panel = true) { t.regrow = 40f; t.shake = 1f; beasts.scare(560f, 9f); cues += Cue.BELL }
            Kind.LIGHTHOUSE -> if (stage >= REPAIRS.size) null else {
                val ready = REPAIRS[stage].needs.any { (i, n) -> stock(i) > 0 && (mended[i] ?: 0) < n }
                act("Mend", ready) { mend(ready) }
            }
            Kind.GLOW, Kind.FLARE, Kind.SPIKES, Kind.DECOY, Kind.WALL, Kind.GATE, Kind.SIGNPOST, Kind.DROP -> null
        }
    }

    private fun tendFire(t: Thing, act: (String, Boolean, Boolean, () -> Unit) -> Target): Target? {
        val full = if (t.kind == Kind.HEARTH) 480f else 150f
        val raw = slots.firstOrNull { it.item.cooked != null }?.item
        val stoke = {
            if (!has(Item.TIMBER)) deny("Needs driftwood")
            else { take(Item.TIMBER, 1); t.fuel = min(full, t.fuel + 40f); cues += Cue.FIRE }
        }
        return when {
            t.fuel > 0 && t.fuel < 40f && has(Item.TIMBER) -> act("Stoke", true, false, stoke)
            t.fuel > 0 && raw != null -> act("Cook", true, false) { take(raw, 1); loot(raw.cooked!!, 1, x, y); log.made += raw.cooked!!; cues += Cue.FIRE }
            t.fuel < full - 10f -> act(if (t.fuel > 0) "Stoke" else "Light", has(Item.TIMBER), false, stoke)
            else -> null
        }
    }

    /** Racks and barrels: load raw food, come back later. */
    private fun cure(t: Thing, label: String, time: Float, extra: Item?, into: Item, each: Int, act: (String, Boolean, Boolean, () -> Unit) -> Target): Target? {
        if (t.count > 0) return if (t.regrow > 0) null else act("Take", true, false) {
            loot(into, t.count * each, t.x, t.y); log.made += into; t.count = 0; t.item = null; cues += Cue.PICK
        }
        val raw = slots.filter { it.item.raw }.minByOrNull { it.fresh }?.item
        val ok = raw != null && (extra == null || has(extra))
        return act(label, ok, false) {
            if (raw == null) { deny("Needs raw crab or fish"); return@act }
            if (!ok) { deny("Needs ${extra!!.title.lowercase()}"); return@act }
            val n = min(3, min(count(raw), extra?.let { count(it) } ?: 3))
            take(raw, n); extra?.let { take(it, n) }
            t.item = raw; t.count = n; t.regrow = time; cues += Cue.PLACE
        }
    }

    private fun unearth(t: Thing) {
        world.remove(t)
        cues += Cue.CRAFT
        val table = listOf(Item.PEARL to 2, Item.SCRAP to 5, Item.ROPE to 3, Item.GLASS to 2, Item.OIL to 3, Item.HIDE to 2, Item.BRASS to 2, Item.FLARE to 2)
        table.shuffled(rng).take(3).forEachIndexed { k, (i, n) -> spill(i, n, t.x + (k - 1) * 30f, t.y + 12f) }
        if (rng.nextFloat() < if (world.cave) .7f else .25f) spill(Item.AMBERGRIS, 1, t.x, t.y - 14f)
        if (world.cave || rng.nextFloat() < .6f) findPage(t.x, t.y)
    }

    private fun mend(ready: Boolean) {
        val job = REPAIRS[stage]
        if (!ready) {
            deny("Still needs " + job.needs.filter { (i, n) -> (mended[i] ?: 0) < n }.joinToString { (i, n) -> "${n - (mended[i] ?: 0)} ${i.title.lowercase()}" })
            return
        }
        for ((i, n) in job.needs) {
            val k = min(stock(i), n - (mended[i] ?: 0))
            if (k > 0) { take(i, k); mended[i] = (mended[i] ?: 0) + k }
        }
        cues += Cue.MEND
        if (job.needs.any { (i, n) -> (mended[i] ?: 0) < n }) return
        stage++; mended.clear()
        if (stage == REPAIRS.size) { won = true; log.lampsLit++; cues += Cue.WIN }
        else announce("You mended ${job.title}", "Next: ${REPAIRS[stage].title}. Its light reaches a little further")
    }

    // ---- tapping the world ----

    /** Walk to whatever was tapped and deal with it, or just walk there. */
    fun tapAt(wx: Float, wy: Float) {
        errand = null; hunt = null
        var best = 60f
        for (m in world.mobs) {
            val d = hypot(m.x - wx, m.y - 25f - wy)
            if (d < best && !(m.beast == Beast.MIMIC && !m.awake)) { best = d; hunt = m }
        }
        if (hunt == null) world.near(wx, wy + 90f, 260f) { t ->
            val tall = when (t.kind) { Kind.MAST_KELP -> 290f; Kind.LIGHTHOUSE -> 460f; Kind.TENT, Kind.WRECK, Kind.WHALE -> 140f; else -> 90f }
            val dy = t.y - wy
            if (interact(t) != null && dy > -34f && dy < tall) {
                val d = abs(t.x - wx) + abs(dy) * .12f
                if (d < best && abs(t.x - wx) < maxOf(38f, t.kind.radius + 8f)) { best = d; errand = t }
            }
        }
        errandX = errand?.x ?: wx; errandY = errand?.y ?: wy
        errandLeft = 9f
    }

    val errandActive get() = errandLeft > 0
    val errandSpot get() = errandX to errandY

    private fun dropErrand() { errand = null; hunt = null; errandLeft = 0f }

    // ---- the clock ----

    fun step(dt: Float) {
        if (dead) return
        messageAge += dt; bannerAge += dt
        shake = (shake - dt * 22f).coerceAtLeast(0f)
        for (g in gains) g.age += dt
        gains.removeAll { it.age > 3.5f }
        var k = fx.size
        while (--k >= 0) {
            val f = fx[k]
            f.life -= dt
            if (f.life <= 0f) { fx.removeAt(k); continue }
            f.x += f.vx * dt; f.y += f.vy * dt; f.z += f.vz * dt
            if (f.kind != FxKind.DUST) f.vz -= 290f * dt
            if (f.z < 0f) { f.z = 0f; f.vz *= -.3f; f.vx *= .5f; f.vy *= .5f }
        }
        var j = pops.size
        while (--j >= 0) {
            val q = pops[j]
            q.age += dt; q.y -= 28f * dt
            if (q.age >= q.maxAge) pops.removeAt(j)
        }
        if (hitstop > 0f) { hitstop = (hitstop - dt).coerceAtLeast(0f); return }
        clock(dt)
        findLights()
        findTargets()
        movePlayer(dt)
        act(dt)
        collectDrops()
        lookAround()
        stepBody(dt)
        age(dt, false)
        if (season == Season.BLOOM && !world.cave) { miteTick -= dt; if (miteTick <= 0) { miteTick = 55f + rng.nextFloat() * 30f; beasts.swarm() } }
        beasts.step(dt)
        if (health <= 0f) fall()
    }

    private fun clock(dt: Float) {
        val before = skyTide; val was = phase; val yesterday = day; val blew = gust
        if (held > 0) held -= dt else time += dt
        if (day != yesterday) { morning(); return }
        if (world.cave) return
        if (was < .52f && phase >= .52f && surface.built.any { it.kind == Kind.TIDE_BELL && hypot(it.x - x, it.y - y) < 1200f }) { cues += Cue.BELL; say("The tide bell stirs. Not long now") }
        if (before < .15f && skyTide >= .15f) { cues += Cue.TIDE_IN; say(if (kingTide) "A king tide. Get to the light!" else "The tide is coming. Find a light") }
        if (blew == 0f && gust > 0f) { cues += Cue.FIRE; say("The wind is getting up. Get behind something") }
    }

    /** Growth, burning and rot for [dt] seconds. Used live, after sleeping, and to catch up a world you left. */
    private fun age(dt: Float, away: Boolean) {
        val cold = season == Season.COLD && !world.cave
        val grow = dt * when { cold -> .15f; season == Season.BLOOM && !world.cave -> 2f; else -> 1f }
        val burn = dt * (if (cold) 1.35f else 1f) * (1f + gust)
        val all = world.things
        for (k in all.indices.reversed()) {
            val t = all[k]
            if (t.shake > 0) t.shake -= dt * 4
            if (t.regrow > 0) t.regrow -= if (t.kind.built) dt else grow
            if (t.fuel <= 0) continue
            t.fuel -= when (t.kind) {
                Kind.HEARTH -> burn * .5f
                Kind.LAMP_POST, Kind.GLOW -> if (tide > .05f && !away) dt else if (away) dt * .4f else 0f
                Kind.FIRE -> burn
                else -> dt
            }
            if (t.fuel <= 0 && (t.kind == Kind.GLOW || t.kind == Kind.FLARE || t.kind == Kind.DECOY)) world.remove(t)
        }
        val rot = dt / DAY * hero.spoil * if (season == Season.BLOOM) 2.5f else 1f
        spoil(slots, rot)
        for (t in world.built) t.store?.let { spoil(it, rot * .5f) }
    }

    private fun spoil(list: ArrayList<Slot>, rot: Float) {
        var k = list.size
        while (--k >= 0) {
            val s = list[k]
            if (s.item.keeps <= 0f) continue
            s.fresh -= rot / s.item.keeps
            if (s.fresh > 0) continue
            val name = s.item.title.lowercase()
            val n = s.count
            list.removeAt(k)
            val left = put(list, if (list === slots) SLOTS else CHEST_ROOM, Item.ROT, n, 0, 1f)
            if (left > 0) spill(Item.ROT, left, x, y + 14f)
            if (list === slots) say("Your $name rotted")
        }
    }

    private fun sleep(t: Thing, rest: Float) {
        if (world.cave) { deny("Not down here"); return }
        if (tide <= .25f) { deny("Too light out to sleep"); return }
        if (world.mobs.any { beasts.hostile(it) && hypot(it.x - x, it.y - y) < 280f }) { deny("Not with that thing out there"); return }
        val gone = (time / DAY).toInt() * DAY + DAY - time
        age(gone, true)
        time += gone
        for (f in world.built) if (f.kind == Kind.FIRE) f.fuel = 0f
        belly = (belly - 22f * hero.hunger).coerceAtLeast(1f)
        health = min(hero.maxHealth, health + rest)
        dry = 100f
        nerve = min(100f, nerve + 35f)
        wraiths.clear()
        if (--t.hp <= 0) world.remove(t)
        morning()
    }

    /** The tide leaves something behind every time it goes out. */
    private fun morning() {
        log.bestDay = max(log.bestDay, day)
        log.seasons += season
        val turned = seasonOn(day - 1) != season
        val afterKing = day > 1 && (day - 1) % 5 == 0
        if (turned) announce(season.title, season.blurb)
        else if (afterKing) announce("The king tide retreated", "It left strange salvage behind")
        else announce("Day $day", when { kingTide -> "King tide tonight. Be ready"; day % 5 == 4 -> "King tide tomorrow night"; else -> "The tide left you things" })
        cues += Cue.TIDE_OUT
        surface.mobs.removeAll { it.beast == Beast.ANGLER || it.beast == Beast.HOLLOW || it.beast == Beast.MITE && season != Season.BLOOM }
        fun washUp(k: Kind, px: Float, py: Float) { if (surface.things.size < 3800) surface.plant(k, px, py, rng) }
        repeat(if (afterKing) 70 else 50) {
            val k = when (rng.nextInt(12)) { in 0..4 -> Kind.DRIFTWOOD; in 5..7 -> Kind.SHELLS; in 8..9 -> Kind.SCRAP_HEAP; else -> Kind.BONES }
            washUp(k, rng.nextFloat() * World.SIZE * World.CELL, rng.nextFloat() * World.SIZE * World.CELL)
        }
        if (!world.cave) {
            repeat(4) { washUp(Kind.DRIFTWOOD, x + rng.nextInt(-400, 400), y + rng.nextInt(-400, 400)) }
            val ax = x + rng.nextInt(-700, 700); val ay = y + rng.nextInt(-700, 700)
            if (rng.nextFloat() < (if (afterKing) .6f else .22f) && surface.free(ax, ay, 20f)) spill(Item.AMBERGRIS, 1, ax, ay)
            if (afterKing) {
                repeat(2) {
                    val bx = x + rng.nextInt(-500, 500); val by = y + rng.nextInt(-500, 500)
                    spill(if (it == 0) Item.PEARL else Item.BRASS, 1, bx, by)
                }
            }
        }
        if (surface.mobs.size < 60) surface.spawnMobs(rng, 30, if (world.cave) mouthX else x, if (world.cave) mouthY else y, if (upright) 1050f else 650f)
        if (day >= 10 && (day - 10) % 20 == 0) wakeToller()
    }

    private fun wakeToller() {
        if (surface.mobs.any { it.beast == Beast.TOLLER }) return
        repeat(400) {
            val a = rng.nextFloat() * World.TAU; val d = 1000f + rng.nextFloat() * 900f
            val px = World.MID + cos(a) * d; val py = World.MID + sin(a) * d
            if (hypot(px - x, py - y) > 700f && surface.free(px, py, 80f)) {
                surface.mobs += Mob(Beast.TOLLER, px, py)
                announce("A bell is tolling", "Something very large is out on the seabed"); cues += Cue.BELL
                return
            }
        }
    }

    // ---- up and down ----

    private fun descend(t: Thing) {
        if (caves.things.isEmpty()) caves.generateCave()
        mouthX = t.x; mouthY = t.y
        move(caves, World.MID, World.MID + 10f)
        log.caved = true
        if (caves.mobs.none { it.beast == Beast.WIDOW } && day - widowFell >= 20) caves.placeWidow()
        announce("The trench caves", "The tide never leaves here. Neither does she")
    }

    private fun ascend() = move(surface, mouthX, mouthY + 46f)

    private fun move(to: World, px: Float, py: Float) {
        world.leftAt = time
        world.mobs.removeAll { it.beast == Beast.ANGLER || it.beast == Beast.HOLLOW }
        world = to
        if (to.leftAt > 0) age(time - to.leftAt, true)
        x = px; y = py
        wraiths.clear()
        dropErrand(); target = null; foe = null
        cues += Cue.SPLASH
    }

    // ---- the body ----

    private fun movePlayer(dt: Float) {
        dodgeCool = (dodgeCool - dt).coerceAtLeast(0f)
        iFrames = (iFrames - dt).coerceAtLeast(0f)
        if (dashTime > 0f) {
            dashTime = (dashTime - dt).coerceAtLeast(0f)
            walking = true
            val v = SPEED * 3.1f * dt
            slide(dashX * v, dashY * v)
            if (fxRng.nextFloat() < .65f) burst(FxKind.DUST, x, y, 1, 28f, 4f, 3.6f)
            return
        }
        var mx = moveX; var my = moveY
        val push = hypot(mx, my)
        if (push > 1f) { mx /= push; my /= push }
        if (push >= .12f) { dropErrand(); steerLeft = 0f; steerDir = 0 }
        else {
            mx = 0f; my = 0f
            fun toward(tx: Float, ty: Float, reach: Float) { val d = hypot(tx - x, ty - y); if (d > reach) { mx = (tx - x) / d; my = (ty - y) / d } }
            val t = if (striking) foe else if (acting) target else null
            if (t != null) toward(t.x, t.y, t.reach) // holding a button walks you the last few steps
            else if (errandLeft > 0) runErrand(dt, ::toward)
        }
        val sp = hypot(mx, my)
        walking = sp > .05f && swing < .5f
        if (!walking) return
        faceX = mx / sp; faceY = my / sp
        if (abs(mx) > .1f) faceLeft = mx < 0
        var v = SPEED * dt
        if (Boon.QUICK in boons) v *= 1.25f
        if (using(Item.BOOTS)) v *= .93f
        if (rung > 0) v *= .5f
        if (gust > 0 && mx < 0) v *= 1 - .35f * gust // the wind always blows from the west
        stride += v * sp
        stepDist += v * sp
        if (stepDist > 42f) {
            stepDist = 0f
            burst(if (tide > .4f && !world.cave) FxKind.SPLASH else FxKind.DUST, x, y, 2, 26f, 2f, 3.2f)
        }
        if (steerLeft > 0f && push < .12f) {
            steerLeft -= dt
            val sx = -my * steerDir; val sy = mx * steerDir
            if (open(x + mx * v, y + my * v)) { steerLeft = 0f; x += mx * v; y += my * v }
            else slide(sx * v, sy * v)
        } else {
            val ox = x; val oy = y
            slide(mx * v, my * v)
            if (push < .12f && hypot(x - ox, y - oy) < v * .25f) {
                steerDir = if (open(x - my * 18f, y + mx * 18f)) 1 else -1
                steerLeft = .45f
            }
        }
    }

    private fun runErrand(dt: Float, toward: (Float, Float, Float) -> Unit) {
        errandLeft -= dt
        val m = hunt; val e = errand
        when {
            m != null -> if (m.hp <= 0 || m !in world.mobs) dropErrand() else { val s = beasts.strikeAt(m); errandLeft = max(errandLeft, 1f); toward(m.x, m.y, s.reach); perform(s) }
            e != null -> {
                val s = if (e.gone) null else interact(e)
                if (s == null) { dropErrand(); return }
                toward(s.x, s.y, s.reach)
                if (perform(s)) { if (!s.ready || s.panel || e.kind.built || e.kind == Kind.LIGHTHOUSE) dropErrand() else errandLeft = 3f }
            }
            hypot(errandX - x, errandY - y) < 12f -> dropErrand()
            else -> toward(errandX, errandY, 10f)
        }
    }

    private fun slide(dx: Float, dy: Float) {
        if (open(x + dx, y + dy)) { x += dx; y += dy; return }
        if (open(x + dx, y)) { x += dx; return }
        if (open(x, y + dy)) { y += dy; return }
        // Slip round whatever is in the way instead of sticking to it.
        for (s in floatArrayOf(1f, -1f)) if (open(x - dy * s, y + dx * s)) { x -= dy * s; y += dx * s; return }
    }

    private fun open(px: Float, py: Float): Boolean {
        if (world.biomeAt(px, py) == Biome.TRENCH) return false
        world.near(px, py, 100f) {
            if (it.kind.radius > 0 && it.kind != Kind.GATE) {
                val d = hypot(it.x - px, it.y - py)
                if (d < it.kind.radius + 12f && d < hypot(it.x - x, it.y - y)) return false
            }
        }
        return true
    }

    private fun act(dt: Float) {
        swing = (swing - dt * 2.6f).coerceAtLeast(0f)
        cooldown -= dt
        if (!acting && !striking) { ranThisHold = false; lastKind = null; return }
        val t = (if (striking) foe else target) ?: return
        if (t.panel && ranThisHold) return
        if (perform(t)) { ranThisHold = true; lastKind = t.thing?.kind }
    }

    /** Does it if it is in reach and the last swing has finished. */
    private fun perform(t: Target): Boolean {
        if (cooldown > 0 || hypot(t.x - x, t.y - y) > t.reach) return false
        cooldown = t.pace * if (Boon.BUSY in boons) .6f else 1f
        swing = 1f; swingItem = null
        if (abs(t.x - x) > 4) faceLeft = t.x < x
        t.run()
        target = null; foe = null
        return true
    }

    private fun collectDrops() {
        val got = ArrayList<Thing>()
        world.near(x, y, 52f) { if (it.kind == Kind.DROP && hypot(it.x - x, it.y - y) < 50f) got += it }
        for (t in got) {
            val left = give(t.item!!, t.count, t.dur, t.fresh)
            if (left == t.count) continue
            gain(t.item!!, t.count - left); cues += Cue.PICK
            if (left == 0) world.remove(t) else t.count = left
        }
        if (hasGrave && graveCave == world.cave && hypot(graveX - x, graveY - y) < 90f) hasGrave = false
    }

    private fun lookAround() {
        val cx = World.cell(x); val cy = World.cell(y)
        val r = if (tide > .4f || season == Season.FOG) 3 else 6
        for (dy in -r..r) for (dx in -r..r) if (dx * dx + dy * dy <= r * r + 1) {
            val i = (cy + dy) * World.SIZE + cx + dx
            if (cx + dx in 0 until World.SIZE && cy + dy in 0 until World.SIZE) world.seen[i] = 1
        }
    }

    /** Behind something solid enough to break the wind. */
    val sheltered: Boolean get() {
        world.near(x, y, 170f) { if (it.kind in SHELTER && hypot(it.x - x, it.y - y) < it.kind.radius + 62f) return true }
        return false
    }

    private fun stepBody(dt: Float) {
        hurtFlash = (hurtFlash - dt * 2).coerceAtLeast(0f)
        flash = (flash - dt * 1.6f).coerceAtLeast(0f)
        snuffed = (snuffed - dt).coerceAtLeast(0f); rung = (rung - dt).coerceAtLeast(0f); shieldRest -= dt
        for (b in boons.keys.toList()) { boons[b] = boons[b]!! - dt; if (boons[b]!! <= 0) boons -= b }
        belly = (belly - dt * .23f * hero.hunger * if (Boon.FULL in boons) .35f else 1f).coerceAtLeast(0f)

        val lit = litAt(x, y)
        drowning = tide > .35f && !lit && !won
        val guard = hero.soak * (if (body == Item.OILSKIN) .5f else 1f) * (if (using(Item.BOOTS)) .55f else 1f) * if (Boon.DRYSHOD in boons) .4f else 1f
        chilled = season == Season.COLD && !world.cave && lights.none { it.warm && hypot(it.x - x, it.y - y) < it.r }
        dry += dt * when { drowning -> -5.5f * tide * guard; chilled -> -1.1f * guard; lit -> 12f; else -> 4f }
        dry = dry.coerceIn(0f, 100f)

        // Nerve: drains in caves, fog, darkness, and near bosses; recovers by warm fire and the Dead Lamp.
        var nerveRate = 0f
        val warmHere = lights.any { it.warm && hypot(it.x - x, it.y - y) < it.r }
        if (warmHere) nerveRate += 1.9f
        if (!world.cave && stage > 0 && hypot(World.MID - x, World.MID - 60f - y) < LAMP_REACH[stage]) nerveRate += .35f + stage * .08f
        if (lightSlot?.item == Item.LANTERN || lightSlot?.item == Item.BRASS_LANTERN) nerveRate += .25f
        if (has(Item.CHARM)) nerveRate += .2f
        if (!world.cave && tide < .1f && season != Season.FOG) nerveRate += hero.sun
        if (drowning) nerveRate -= 2.6f * hero.dark
        else if (world.cave && !warmHere) nerveRate -= .35f * hero.dark
        else if (season == Season.FOG && !lit) nerveRate -= .35f
        if (world.mobs.any { it.beast.boss && hypot(it.x - x, it.y - y) < 520f }) nerveRate -= .9f
        nerve = (nerve + dt * nerveRate).coerceIn(0f, 100f)
        stepWraiths(dt)

        if (belly <= 0f) health -= dt * 1.1f
        if (dry <= 0f) health -= dt * if (drowning) 5f else 1.5f
        if (gust > .5f && !sheltered) health -= dt * if (body != null) .5f else 1f
        if (belly > 55f && dry > 50f) health += dt * .35f
        health = health.coerceAtMost(hero.maxHealth)

        lampTick += dt
        if (lampTick < 1f) return
        lampTick -= 1f
        lightSlot?.let { s ->
            if (s.item == Item.TORCH || tide > .1f) {
                if (s.item == Item.BRASS_LANTERN) { if (--s.dur <= 0) { s.dur = 0; refill(s) } } else if (--s.dur <= 0) { slots.remove(s); cues += Cue.BREAK; say("Your ${s.item.title.lowercase()} burned out") }
            }
        }
        if (tide > .35f) slots.firstOrNull { it.on && it.item == Item.CLOAK }?.let { wear(it) }
        if (drowning) slots.firstOrNull { it.on && it.item == Item.BOOTS }?.let { wear(it) }
    }

    private fun stepWraiths(dt: Float) {
        if (nerve > 55f && wraiths.isNotEmpty()) {
            for (w in wraiths) burst(FxKind.INK, w.x, w.y, 8, 90f, 24f, 4f)
            wraiths.clear()
            return
        }
        if (nerve < 25f && !won) {
            wraithTick -= dt
            if (wraithTick <= 0f && wraiths.size < 2) {
                val a = rng.nextFloat() * World.TAU
                wraiths += Wraith(x + cos(a) * 320f, y + sin(a) * 320f)
                wraithTick = 18f
                say("Something stepped out of the dark")
                cues += Cue.ROAR
            }
        }
        var k = wraiths.size
        while (--k >= 0) {
            val w = wraiths[k]
            w.hurt = (w.hurt - dt * 4f).coerceAtLeast(0f)
            w.cooldown = (w.cooldown - dt).coerceAtLeast(0f)
            val dx = x - w.x; val dy = y - w.y; val d = hypot(dx, dy).coerceAtLeast(1f)
            w.faceLeft = dx < 0
            if (w.windup > 0f) {
                w.windup -= dt
                if (w.windup <= 0f) {
                    w.cooldown = 1.6f
                    if (d < 78f) hurt(14f)
                }
                continue
            }
            if (d < 56f) { if (w.cooldown <= 0f) w.windup = .55f }
            else {
                val sp = 148f * dt
                w.x += dx / d * sp; w.y += dy / d * sp
            }
        }
    }

    internal fun hurt(amount: Float) {
        if (iFrames > 0f) { pop("Dodged", x, y, 0xFFD6CBAE.toInt()); return }
        slots.firstOrNull { it.on && it.item == Item.SHIELD }?.let { if (shieldRest <= 0) { shieldRest = 7f; wear(it); cues += Cue.BLOCK; jolt(3.5f, .025f); burst(FxKind.SPARK, x, y, 6, 110f, 36f, 4f); pop("Blocked", x, y, 0xFFD9A44E.toInt()); say("Blocked"); return } }
        val suit = slots.firstOrNull { it.on && it.item.wear == Wear.BODY && it.item != Item.CLOAK }
        val dmg = amount * (1 + .2f * year) * when (suit?.item) { Item.OILSKIN -> .6f; Item.SHELL_ARMOUR -> .42f; else -> 1f }
        health -= dmg
        suit?.let { wear(it) }
        hurtFlash = 1f; cues += Cue.HURT
        jolt(6f, .032f)
        burst(FxKind.BLOOD, x, y, 7, 115f, 30f, 4.2f)
        pop("-${max(1, round(dmg).toInt())}", x, y, 0xFFE07A5F.toInt())
    }

    private fun fall() {
        val charm = slots.firstOrNull { it.item == Item.CHARM }
        if (charm != null) {
            spend(charm); health = 45f; dry = max(dry, 70f); belly = max(belly, 35f); nerve = max(nerve, 60f); wraiths.clear()
            beasts.scare(420f, 7f); flash = .7f; cues += Cue.PAGE; announce("The pearl charm broke", "You didn't")
            return
        }
        health = 0f; cues += Cue.DIE
        if (!gentle) { dead = true; return }
        // A gentle game: you wake at the lamp at first light, and your things wait where you fell.
        graveX = x; graveY = y; graveCave = world.cave; hasGrave = slots.isNotEmpty()
        slots.forEachIndexed { k, s -> spill(s.item, s.count, x + cos(k * .8f) * (18 + k * 3), y + sin(k * .8f) * (14 + k * 2), s.dur, s.fresh) }
        slots.clear(); boons.clear(); wraiths.clear()
        if (world.cave) move(surface, World.MID, World.MID + 60f)
        x = World.MID; y = World.MID + 60f
        val gone = (time / DAY).toInt() * DAY + DAY - time
        age(gone, true); time += gone
        health = hero.maxHealth * .6f; belly = max(belly, 45f); dry = 100f; nerve = 100f
        morning()
        announce("You washed up by the lamp", "Your things are where you fell")
    }

    /** One line of what to do next, for people who have never played. */
    fun goal(): String {
        val first = day <= 2 && stage == 0
        val hatchet = best(Item.HATCHET, Item.BRASS_HATCHET) != null
        val fire = has(Item.DRIFTFIRE) || surface.built.any { (it.kind == Kind.FIRE || it.kind == Kind.HEARTH) && it.fuel > 0 && hypot(it.x - x, it.y - y) < 1200f }
        return when {
            hasGrave -> "Get your things back"
            tide > .3f && !litAt(x, y) -> if (lightSlot != null || best(Item.TORCH, Item.LANTERN, Item.BRASS_LANTERN) == null) "Get into the light" else "Light something in your pack"
            belly < 25f -> "Find something to eat"
            gust > .3f && !sheltered -> "Get behind a wall, wreck or boulder"
            season == Season.COLD && dry < 45f && !world.cave -> "Warm up beside a fire"
            world.cave -> "Search the caves. Climb the rope to leave"
            first && !hatchet -> if (canCraft(recipeFor(Item.HATCHET)!!)) "Craft a shell hatchet" else "Gather driftwood, shells and eelgrass"
            day == 1 && !fire -> "Craft a driftfire before the tide"
            day == 1 && has(Item.DRIFTFIRE) && phase > .45f -> "Tap the driftfire in your pack to set it down"
            won -> "The sea is home. Stay as long as you like"
            stage < 3 && !has(Item.PICK) && !has(Item.BRASS_PICK) && surface.built.none { it.kind == Kind.BENCH } -> "Craft a shell pick and mine a boulder"
            stage < 4 && !has(Item.BENCH) && surface.built.none { it.kind == Kind.BENCH } -> "Build a tinker's bench"
            else -> "Mend ${REPAIRS[stage].title}: " + REPAIRS[stage].needs.filter { (i, n) -> (mended[i] ?: 0) < n }.joinToString { (i, n) -> "${n - (mended[i] ?: 0)} ${i.title.lowercase()}" }
        }
    }

    companion object {
        const val DAY = 300f
        const val SPEED = 205f
        const val SLOTS = 16
        const val CHEST_ROOM = 16
        const val SEEK = 130f
        const val SEASON = 4
        const val REACH_STATION = 180f
        const val REACH_CHEST = 260f
        val LAMP_REACH = floatArrayOf(0f, 210f, 250f, 300f, 360f, 430f, 520f, 1100f)
        val ORDER = listOf(Group.TOOLS, Group.FIGHT, Group.LIGHT, Group.ODD, Group.FOOD, Group.PARTS, Group.CAMP)
        val SHELTER = setOf(Kind.WALL, Kind.TENT, Kind.WRECK, Kind.BOULDER, Kind.LIGHTHOUSE, Kind.WHALE, Kind.KILN)
        val MOVABLE = setOf(
            Kind.POT, Kind.HEARTH, Kind.BENCH, Kind.KILN, Kind.CHEST, Kind.WALL, Kind.GATE, Kind.TIDE_BELL, Kind.SIGNPOST,
            Kind.RACK, Kind.BARREL, Kind.KELP_BED, Kind.LAMP_POST, Kind.TRAP, Kind.BEDROLL,
        )

        fun seasonOn(day: Int) = Season.entries[((day - 1).coerceAtLeast(0) / SEASON) % Season.entries.size]

        fun tideAt(p: Float): Float {
            fun ease(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
            return ease((p - .6f) / .13f) * (1 - ease((p - .94f) / .06f))
        }
    }
}
