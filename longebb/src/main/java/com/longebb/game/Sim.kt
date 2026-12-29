package com.longebb.game

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class Slot(val item: Item, var count: Int, var dur: Int = item.durability)

enum class Cue { PICK, CHOP, MINE, HIT, HURT, EAT, CRAFT, PLACE, DENY, FIRE, TIDE_IN, TIDE_OUT, MEND, WIN, DIE }

class Light(val x: Float, val y: Float, val r: Float)

/** The whole game, with no Android in it. Call [step]; read the fields to draw. */
class Sim(val seed: Long, fresh: Boolean = true) {
    val world = World(seed)
    val rng = Random(seed xor 0x5EA)

    var x = World.MID
    var y = World.MID + 60f
    var faceX = 1f
    var faceY = 0f
    var faceLeft = false
    var walking = false
    var stride = 0f
    var health = 100f
    var belly = 100f
    var dry = 100f
    var time = 0f
    var stage = 0
    var won = false
    var dead = false
    var lanternLit = false
    var wearing = false
    val mended = HashMap<Item, Int>()
    val slots = ArrayList<Slot>()

    var moveX = 0f
    var moveY = 0f
    var acting = false
    private var cooldown = 0f
    var swing = 0f
    var swingItem: Item? = null
    var hurtFlash = 0f
    private var soakTick = 0f

    /** Drained by the view each frame for sound and floating text. */
    val cues = ArrayList<Cue>()
    var message = ""
    var messageAge = 99f

    val day get() = (time / DAY).toInt() + 1
    val phase get() = (time % DAY) / DAY
    /** Every fifth night the tide comes in higher and hungrier. */
    val kingTide get() = day % 5 == 0
    val tide get() = tideAt(phase)

    init {
        if (fresh) world.generate()
    }

    fun say(s: String) { message = s; messageAge = 0f }

    // ---- inventory ----

    fun count(i: Item) = slots.sumOf { if (it.item == i) it.count else 0 }
    fun has(i: Item) = slots.any { it.item == i }

    /** Returns how many did not fit. */
    fun give(i: Item, n: Int, dur: Int = i.durability): Int {
        var left = n
        for (s in slots) if (s.item == i && s.count < i.stack && left > 0) {
            val k = min(left, i.stack - s.count); s.count += k; left -= k
        }
        while (left > 0 && slots.size < SLOTS) {
            val k = min(left, i.stack); slots.add(Slot(i, k, dur)); left -= k
        }
        return left
    }

    fun take(i: Item, n: Int) {
        var left = n
        for (k in slots.indices.reversed()) {
            val s = slots[k]
            if (s.item != i || left == 0) continue
            val t = min(left, s.count); s.count -= t; left -= t
            if (s.count == 0) slots.removeAt(k)
        }
        tidyWorn()
    }

    private fun tidyWorn() {
        if (!has(Item.LANTERN)) lanternLit = false
        if (!has(Item.OILSKIN)) wearing = false
    }

    private fun loot(i: Item, n: Int, tx: Float, ty: Float) {
        val left = give(i, n)
        if (left < n) say("+${n - left} ${i.title}")
        if (left > 0) spill(i, left, tx, ty)
    }

    private fun spill(i: Item, n: Int, tx: Float, ty: Float, dur: Int = i.durability) {
        world.add(Thing(Kind.DROP, tx, ty).also { it.item = i; it.count = n; it.dur = dur })
    }

    private fun wear(i: Item) {
        val s = slots.firstOrNull { it.item == i } ?: return
        if (--s.dur <= 0) {
            slots.remove(s); tidyWorn()
            say("Your ${i.title.lowercase()} gave out")
        }
    }

    fun canCraft(r: Recipe) = r.needs.all { count(it.first) >= it.second }

    fun craft(r: Recipe): Boolean {
        if (dead || !canCraft(r)) { cues += Cue.DENY; return false }
        r.needs.forEach { take(it.first, it.second) }
        if (give(r.makes, 1) > 0) spill(r.makes, 1, x, y + 20f)
        cues += Cue.CRAFT
        say("Made: ${r.makes.title}")
        return true
    }

    fun useSlot(i: Int) {
        val s = slots.getOrNull(i) ?: return
        if (dead) return
        val it = s.item
        when {
            it.food > 0 -> {
                belly = min(100f, belly + it.food)
                health = (health + it.heal).coerceIn(1f, 100f)
                take1(i); cues += Cue.EAT
            }
            it.places != null -> {
                val r = it.places.radius
                val px = x + faceX * (r + 34f); val py = y + faceY * (r + 34f)
                if (!world.free(px, py, r)) { say("No room there"); cues += Cue.DENY; return }
                world.add(Thing(it.places, px, py).also { t ->
                    if (t.kind == Kind.FIRE) t.fuel = 70f
                    if (t.kind == Kind.TENT) t.hp = 4
                })
                take1(i); cues += Cue.PLACE
            }
            it == Item.LANTERN -> { lanternLit = !lanternLit; cues += Cue.FIRE }
            it == Item.OILSKIN -> { wearing = !wearing; cues += Cue.PLACE; say(if (wearing) "Buttoned up" else "Oilskin off") }
            else -> say("${it.title}: ${it.blurb}")
        }
    }

    private fun take1(i: Int) {
        val s = slots[i]
        if (--s.count <= 0) slots.removeAt(i)
        tidyWorn()
    }

    fun dropSlot(i: Int) {
        val s = slots.getOrNull(i) ?: return
        slots.removeAt(i); tidyWorn()
        spill(s.item, s.count, x - faceX * 70f, y - faceY * 70f, s.dur)
    }

    // ---- light ----

    val lights = ArrayList<Light>()

    private fun findLights() {
        lights.clear()
        val squeeze = if (kingTide) 0.82f else 1f
        for (t in fires) if (t.fuel > 0) lights += Light(t.x, t.y, (130f + 120f * min(1f, t.fuel / 90f)) * squeeze)
        if (lanternLit) lights += Light(x, y, 165f * squeeze)
        if (stage > 0) lights += Light(World.MID, World.MID - 60f, floatArrayOf(0f, 250f, 420f, 1100f)[stage])
    }

    private val fires get() = world.things.filter { it.kind == Kind.FIRE }

    fun litAt(px: Float, py: Float, margin: Float = 0f) = lights.any { hypot(it.x - px, it.y - py) < it.r + margin }

    // ---- the action button ----

    class Target(val label: String, val x: Float, val y: Float, val reach: Float, val ready: Boolean, val run: () -> Unit)

    private var lastTarget: Target? = null
    val target get() = lastTarget

    private fun findTarget(): Target? {
        var best: Target? = null
        var bestScore = SEEK
        fun offer(t: Target, bias: Float) {
            val score = hypot(t.x - x, t.y - y) - t.reach + bias
            if (score < bestScore) { bestScore = score; best = t }
        }
        for (m in world.mobs) {
            val d = hypot(m.x - x, m.y - y)
            if (d > 280f) continue
            val hostile = m.beast == Beast.ANGLER || m.angry > 0 || m.beast == Beast.PINCHER
            val reach = m.beast.radius + if (has(Item.HARPOON)) 78f else 52f
            offer(Target("Strike", m.x, m.y, reach, true) { strike(m) }, if (hostile) -70f else 25f)
        }
        world.near(x, y, 260f) { t -> interact(t)?.let { offer(it, if (it.ready) 0f else 45f) } }
        return best
    }

    private fun interact(t: Thing): Target? {
        val reach = t.kind.radius + 42f
        fun act(label: String, ready: Boolean = true, run: () -> Unit) = Target(label, t.x, t.y, reach, ready, run)
        fun work(label: String, tool: Item, cue: Cue, done: () -> Unit) = act(label, has(tool)) {
            if (!has(tool)) { say("Needs a ${tool.title.lowercase()}"); cues += Cue.DENY; return@act }
            swingItem = tool; cues += cue; t.shake = 1f
            wear(tool)
            if (--t.hp <= 0) done()
        }
        return when (t.kind) {
            Kind.EELGRASS -> if (t.regrow > 0) null else act("Gather") {
                loot(Item.FIBRE, 2, t.x, t.y); t.regrow = DAY * 1.5f; cues += Cue.PICK
            }
            Kind.GRAPES -> if (t.regrow > 0) null else act("Pick") {
                loot(Item.GRAPES, 3, t.x, t.y); t.regrow = DAY * 2f; cues += Cue.PICK
            }
            Kind.DRIFTWOOD -> act("Gather") { world.remove(t); loot(Item.TIMBER, 2, t.x, t.y); cues += Cue.PICK }
            Kind.SHELLS -> act("Gather") { world.remove(t); loot(Item.SHELL, 2, t.x, t.y); cues += Cue.PICK }
            Kind.SCRAP_HEAP -> act("Scavenge") { world.remove(t); loot(Item.SCRAP, 2, t.x, t.y); cues += Cue.PICK }
            Kind.MAST_KELP -> if (t.regrow > 0) null else work("Chop", Item.HATCHET, Cue.CHOP) {
                t.regrow = DAY * 4; t.hp = World.toughness(t.kind)
                spill(Item.TIMBER, 4, t.x + 26f, t.y + 14f); spill(Item.FIBRE, 1, t.x - 26f, t.y + 14f)
            }
            Kind.WRECK -> work("Break up", Item.HATCHET, Cue.CHOP) {
                world.remove(t)
                spill(Item.SCRAP, 4, t.x + 20f, t.y); spill(Item.TIMBER, 3, t.x - 24f, t.y)
            }
            Kind.BOULDER -> work("Mine", Item.PICK, Cue.MINE) {
                world.remove(t)
                spill(Item.STONE, 4, t.x + 16f, t.y); spill(Item.SHELL, 1, t.x - 18f, t.y)
            }
            Kind.CLAM -> work("Prise", Item.PICK, Cue.MINE) {
                world.remove(t)
                spill(Item.PEARL, 1, t.x + 16f, t.y); spill(Item.MEAT, 1, t.x - 18f, t.y)
            }
            Kind.FIRE -> {
                val raw = slots.firstOrNull { it.item.cooked != null }?.item
                when {
                    t.fuel > 0 && t.fuel < 40f && has(Item.TIMBER) -> act("Stoke") { stoke(t) }
                    t.fuel > 0 && raw != null -> act("Cook") {
                        take(raw, 1); loot(raw.cooked!!, 1, x, y); cues += Cue.FIRE
                    }
                    t.fuel < 140f -> act(if (t.fuel > 0) "Stoke" else "Relight", has(Item.TIMBER)) { stoke(t) }
                    else -> null
                }
            }
            Kind.POT -> {
                val crab = when { has(Item.MEAT) -> Item.MEAT; has(Item.ROAST) -> Item.ROAST; else -> null }
                val ready = crab != null && count(Item.GRAPES) >= 2
                act("Stew", ready) {
                    if (!ready) { say("Chowder takes 1 crab and 2 sea grapes"); cues += Cue.DENY; return@act }
                    take(crab!!, 1); take(Item.GRAPES, 2); loot(Item.CHOWDER, 1, x, y); cues += Cue.FIRE
                }
            }
            Kind.TENT -> act("Sleep", tide > 0.25f) { sleep(t) }
            Kind.LIGHTHOUSE -> if (stage >= 3) null else {
                val ready = REPAIRS[stage].any { (i, n) -> has(i) && (mended[i] ?: 0) < n }
                act("Mend", ready) { mend(ready) }
            }
            Kind.DROP -> null
        }
    }

    private fun stoke(t: Thing) {
        if (!has(Item.TIMBER)) { say("Needs driftwood"); cues += Cue.DENY; return }
        take(Item.TIMBER, 1); t.fuel = min(150f, t.fuel + 40f); cues += Cue.FIRE
    }

    private fun sleep(t: Thing) {
        if (tide <= 0.25f) { say("Too light out to sleep"); cues += Cue.DENY; return }
        if (world.mobs.any { it.beast == Beast.ANGLER && hypot(it.x - x, it.y - y) < 260f }) {
            say("Not with that thing out there"); cues += Cue.DENY; return
        }
        time = (time / DAY).toInt() * DAY + DAY
        for (f in fires) f.fuel = 0f
        belly = (belly - 22f).coerceAtLeast(1f)
        health = min(100f, health + 35f)
        dry = 100f
        if (--t.hp <= 0) world.remove(t)
        morning()
    }

    private fun mend(ready: Boolean) {
        if (!ready) {
            say("Still needs " + REPAIRS[stage].filter { (i, n) -> (mended[i] ?: 0) < n }
                .joinToString { (i, n) -> "${n - (mended[i] ?: 0)} ${i.title.lowercase()}" })
            cues += Cue.DENY; return
        }
        for ((i, n) in REPAIRS[stage]) {
            val k = min(count(i), n - (mended[i] ?: 0))
            if (k > 0) { take(i, k); mended[i] = (mended[i] ?: 0) + k }
        }
        cues += Cue.MEND
        if (REPAIRS[stage].all { (i, n) -> (mended[i] ?: 0) >= n }) {
            stage++; mended.clear()
            if (stage == 3) { won = true; cues += Cue.WIN } else say("The Dead Lamp glows a little")
        }
    }

    private fun strike(m: Mob) {
        val armed = has(Item.HARPOON)
        swingItem = if (armed) Item.HARPOON else if (has(Item.HATCHET)) Item.HATCHET else null
        m.hp -= if (armed) 20f else if (has(Item.HATCHET)) 11f else 6f
        swingItem?.let { wear(it) }
        m.hurt = 1f; m.angry = 12f
        val d = hypot(m.x - x, m.y - y).coerceAtLeast(1f)
        shove(m, (m.x - x) / d * 24f, (m.y - y) / d * 24f)
        cues += Cue.HIT
        if (m.hp > 0) return
        world.mobs.remove(m)
        when (m.beast) {
            Beast.SKITTER -> spill(Item.MEAT, 1, m.x, m.y)
            Beast.PINCHER -> spill(Item.MEAT, 2, m.x, m.y)
            Beast.BOATBACK -> { spill(Item.HIDE, 2, m.x - 18f, m.y); spill(Item.MEAT, 2, m.x + 18f, m.y); spill(Item.TIMBER, 2, m.x, m.y + 18f) }
            Beast.JELLY -> spill(Item.JELLY, 1, m.x, m.y)
            Beast.ANGLER -> { spill(Item.JELLY, 2, m.x - 14f, m.y); spill(Item.HIDE, 1, m.x + 14f, m.y) }
        }
    }

    // ---- the clock ----

    fun step(dt: Float) {
        if (dead) return
        messageAge += dt
        val before = tide
        val yesterday = day
        time += dt
        if (before < 0.15f && tide >= 0.15f) {
            cues += Cue.TIDE_IN
            say(if (kingTide) "A king tide. Get to the light!" else "The tide is coming. Find a light")
        }
        if (day != yesterday) morning()
        findLights()
        movePlayer(dt)
        act(dt)
        collectDrops()
        stepBody(dt)
        for (t in world.things) {
            if (t.regrow > 0) t.regrow -= dt
            if (t.fuel > 0) t.fuel -= dt
            if (t.shake > 0) t.shake -= dt * 4
        }
        spawnAnglers(dt)
        for (i in world.mobs.indices.reversed()) stepMob(world.mobs[i], dt)
        world.mobs.removeAll { it.hp <= 0 }
        if (health <= 0f) { health = 0f; dead = true; cues += Cue.DIE }
    }

    /** The tide leaves something behind every time it goes out. */
    private fun morning() {
        cues += Cue.TIDE_OUT
        say("Day $day. The tide left you things")
        world.mobs.removeAll { it.beast == Beast.ANGLER }
        repeat(45) {
            val px = rng.nextFloat() * World.SIZE * World.CELL; val py = rng.nextFloat() * World.SIZE * World.CELL
            val k = when (rng.nextInt(10)) { in 0..4 -> Kind.DRIFTWOOD; in 5..7 -> Kind.SHELLS; else -> Kind.SCRAP_HEAP }
            if (world.things.size < 3500) world.plant(k, px, py, rng)
        }
        repeat(4) {
            world.plant(Kind.DRIFTWOOD, x + rng.nextInt(-400, 400), y + rng.nextInt(-400, 400), rng)
        }
        if (world.mobs.size < 45) world.spawnMobs(rng, 24, x, y)
    }

    private fun movePlayer(dt: Float) {
        var mx = moveX; var my = moveY
        val push = hypot(mx, my)
        if (push > 1f) { mx /= push; my /= push }
        lastTarget = findTarget()
        // Holding the button walks you the last few steps to whatever it points at.
        val t = lastTarget
        if (push < 0.12f && acting && t != null) {
            val d = hypot(t.x - x, t.y - y)
            if (d > t.reach) { mx = (t.x - x) / d; my = (t.y - y) / d } else { mx = 0f; my = 0f }
        } else if (push < 0.12f) { mx = 0f; my = 0f }
        val sp = hypot(mx, my)
        walking = sp > 0.05f && swing < 0.5f
        if (!walking) return
        faceX = mx / sp; faceY = my / sp
        if (abs(mx) > 0.1f) faceLeft = mx < 0
        val v = SPEED * dt
        stride += v * sp
        slide(mx * v, my * v)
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
            if (it.kind.radius > 0) {
                val d = hypot(it.x - px, it.y - py)
                if (d < it.kind.radius + 12f && d < hypot(it.x - x, it.y - y)) return false
            }
        }
        return true
    }

    private fun act(dt: Float) {
        swing = (swing - dt * 2.6f).coerceAtLeast(0f)
        cooldown -= dt
        val t = lastTarget
        if (!acting || cooldown > 0 || t == null) return
        if (hypot(t.x - x, t.y - y) > t.reach) return
        cooldown = 0.42f; swing = 1f; swingItem = null
        if (abs(t.x - x) > 4) faceLeft = t.x < x
        t.run()
        lastTarget = null
    }

    private fun collectDrops() {
        val got = ArrayList<Thing>()
        world.near(x, y, 50f) { if (it.kind == Kind.DROP && hypot(it.x - x, it.y - y) < 48f) got += it }
        for (t in got) {
            val left = give(t.item!!, t.count, t.dur)
            if (left == t.count) continue
            say("+${t.count - left} ${t.item!!.title}"); cues += Cue.PICK
            if (left == 0) world.remove(t) else t.count = left
        }
    }

    private fun stepBody(dt: Float) {
        hurtFlash = (hurtFlash - dt * 2).coerceAtLeast(0f)
        belly = (belly - dt * 0.23f).coerceAtLeast(0f)
        val lit = litAt(x, y)
        if (tide > 0.35f && !lit) dry -= dt * 5.5f * tide * if (wearing) 0.5f else 1f
        else dry += dt * if (lit) 12f else 4f
        dry = dry.coerceIn(0f, 100f)
        if (belly <= 0f) health -= dt * 1.1f
        if (dry <= 0f) health -= dt * 5f
        if (belly > 55f && dry > 50f) health += dt * 0.35f
        health = health.coerceAtMost(100f)
        if (lanternLit && tide > 0.1f) {
            soakTick += dt
            if (soakTick >= 1f) { soakTick -= 1f; wear(Item.LANTERN) }
        }
    }

    private fun hurt(amount: Float) {
        health -= amount * if (wearing) 0.6f else 1f
        if (wearing) wear(Item.OILSKIN)
        hurtFlash = 1f; cues += Cue.HURT
    }

    // ---- beasts ----

    private fun spawnAnglers(dt: Float) {
        if (tide < 0.7f || won) return
        val cap = min(4, 1 + day / 3) + if (kingTide) 2 else 0
        if (world.mobs.count { it.beast == Beast.ANGLER } >= cap || rng.nextFloat() > dt * 0.12f) return
        val a = rng.nextFloat() * World.TAU
        val px = x + cos(a) * 620f; val py = y + sin(a) * 620f
        if (world.biomeAt(px, py) != Biome.TRENCH && !litAt(px, py)) world.mobs += Mob(Beast.ANGLER, px, py)
    }

    private fun stepMob(m: Mob, dt: Float) {
        val dx = x - m.x; val dy = y - m.y
        val d = hypot(dx, dy).coerceAtLeast(1f)
        if (d > 1500f && m.beast != Beast.ANGLER) return
        m.think -= dt; m.cooldown -= dt
        m.angry = (m.angry - dt).coerceAtLeast(0f)
        m.hurt = (m.hurt - dt * 4).coerceAtLeast(0f)
        if (m.beast == Beast.ANGLER && (tide < 0.3f || litAt(m.x, m.y, -60f))) {
            m.hp -= dt * 30f; m.hurt = 0.4f // light burns them away
        }
        if (m.windup > 0) {
            m.windup -= dt
            if (m.windup <= 0) {
                m.cooldown = 1.3f
                if (d < m.beast.radius + 48f) hurt(m.beast.damage)
            }
            return
        }
        val hunting = when (m.beast) {
            Beast.ANGLER -> true
            Beast.PINCHER -> d < 210f || m.angry > 0
            Beast.BOATBACK -> m.angry > 0
            else -> false
        }
        var speed = m.beast.speed
        if (hunting) {
            if (d < m.beast.radius + 32f) {
                m.vx = 0f; m.vy = 0f; m.faceLeft = dx < 0
                if (m.cooldown <= 0) m.windup = 0.45f
                return
            }
            m.vx = dx / d; m.vy = dy / d
            // An angler will not cross into the light; it circles, waiting.
            if (m.beast == Beast.ANGLER && litAt(m.x + m.vx * 40, m.y + m.vy * 40)) {
                val side = if ((m.homeX.toInt() and 1) == 0) 1f else -1f
                m.vx = -dy / d * side; m.vy = dx / d * side; speed *= 0.55f
                if (litAt(m.x + m.vx * 40, m.y + m.vy * 40)) { m.vx = -dx / d; m.vy = -dy / d }
            }
        } else if (m.beast == Beast.SKITTER && d < 130f) {
            m.vx = -dx / d; m.vy = -dy / d; m.think = 0.8f
        } else {
            if (m.think <= 0) {
                m.think = 1.2f + rng.nextFloat() * 2.5f
                val a = rng.nextFloat() * World.TAU
                if (rng.nextFloat() < 0.45f) { m.vx = 0f; m.vy = 0f } else { m.vx = cos(a); m.vy = sin(a) }
                val hx = m.homeX - m.x; val hy = m.homeY - m.y; val h = hypot(hx, hy)
                if (h > 320f) { m.vx = hx / h; m.vy = hy / h }
            }
            if (m.beast != Beast.JELLY && !(m.beast == Beast.SKITTER && d < 190f)) speed *= 0.35f
        }
        if (m.vx != 0f || m.vy != 0f) {
            if (abs(m.vx) > 0.1f) m.faceLeft = m.vx < 0
            m.walk += speed * dt
            if (!shove(m, m.vx * speed * dt, m.vy * speed * dt)) m.think = min(m.think, 0.15f)
        }
        if (m.beast == Beast.JELLY && d < 34f && m.cooldown <= 0) { m.cooldown = 1.5f; hurt(m.beast.damage) }
    }

    private fun shove(m: Mob, dx: Float, dy: Float): Boolean {
        fun ok(px: Float, py: Float): Boolean {
            if (world.biomeAt(px, py) == Biome.TRENCH) return false
            if (m.beast == Beast.ANGLER || m.beast == Beast.JELLY) return true // these swim over things
            world.near(px, py, 100f) {
                val gap = it.kind.radius + m.beast.radius * 0.5f
                if (it.kind.radius > 0 && hypot(it.x - px, it.y - py) < gap && hypot(it.x - m.x, it.y - m.y) >= hypot(it.x - px, it.y - py)) return false
            }
            return true
        }
        if (ok(m.x + dx, m.y + dy)) { m.x += dx; m.y += dy; return true }
        if (ok(m.x + dx, m.y)) { m.x += dx; return true }
        if (ok(m.x, m.y + dy)) { m.y += dy; return true }
        return false
    }

    /** One line of what to do next, for people who have never played. */
    fun goal(): String = when {
        won -> "The sea is home. Stay as long as you like"
        tide > 0.3f && !litAt(x, y) -> "Get into the light"
        !has(Item.HATCHET) && !canCraft(RECIPES[0]) && stage == 0 && day == 1 -> "Gather driftwood, shells and eelgrass"
        !has(Item.HATCHET) && stage == 0 && day == 1 -> "Craft a shell hatchet"
        day == 1 && has(Item.DRIFTFIRE) && phase > 0.45f -> "Tap the driftfire in your pack to set it down"
        day == 1 && !has(Item.DRIFTFIRE) && world.things.none { it.kind == Kind.FIRE } -> "Craft a driftfire before the tide"
        belly < 30f -> "Find something to eat"
        stage == 0 -> "Mend the Dead Lamp: driftwood and saltstone"
        stage == 1 -> "Mend the Dead Lamp: ship's scrap and tarred hide"
        else -> "Mend the Dead Lamp: a pearl lens and moon jelly"
    }

    companion object {
        const val DAY = 300f
        const val SPEED = 205f
        const val SLOTS = 12
        const val SEEK = 130f

        fun tideAt(p: Float): Float {
            fun ease(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
            return ease((p - 0.6f) / 0.13f) * (1 - ease((p - 0.94f) / 0.06f))
        }
    }
}
