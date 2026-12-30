package com.longebb.game

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** How everything that moves behaves. */
internal class Beasts(private val s: Sim) {
    private val rng get() = s.rng
    private val world get() = s.world

    fun hostile(m: Mob) = m.pinned <= 0 && m.scared <= 0 && (m.angry > 0 || m.awake || when (m.beast) {
        Beast.ANGLER -> s.body != Item.CLOAK
        Beast.PINCHER, Beast.EEL, Beast.HOLLOW, Beast.MITE, Beast.WIDOW -> true
        else -> false
    })

    // ---- fighting ----

    fun strikeAt(m: Mob): Sim.Target {
        val w = s.best(Item.TRIDENT, Item.CLUB, Item.HARPOON, Item.BRASS_HATCHET, Item.HATCHET)
        val long = w?.item == Item.TRIDENT || w?.item == Item.HARPOON
        return Sim.Target("Strike", m.beast.title, m.x, m.y, m.beast.radius + if (long) 78f else 52f, true, mob = m) {
            s.swingItem = w?.item
            val hit = when (w?.item) { Item.TRIDENT -> 34f; Item.CLUB -> 28f; Item.HARPOON -> 20f; Item.BRASS_HATCHET -> 16f; Item.HATCHET -> 11f; else -> 6f }
            w?.let { s.wear(it) }
            val d = hypot(m.x - s.x, m.y - s.y).coerceAtLeast(1f)
            if (!m.beast.boss && m.beast != Beast.MIMIC) shove(m, (m.x - s.x) / d * 24f, (m.y - s.y) / d * 24f)
            s.cues += Cue.HIT
            wound(m, hit * s.hero.hit * if (Boon.STRONG in s.boons) 1.5f else 1f)
        }
    }

    /** [mine] is false when one beast hurts another: no grudge against the player, no credit for the kill, and no jolt. */
    fun wound(m: Mob, amount: Float, mine: Boolean = true) {
        m.hp -= amount; m.hurt = 1f
        if (mine) { m.angry = 12f; m.awake = true }
        if (mine && m.beast == Beast.BOATBACK) {
            for (o in world.mobs) if (o !== m && o.beast == Beast.BOATBACK && hypot(o.x - m.x, o.y - m.y) < 420f) {
                o.angry = 12f; o.awake = true
            }
        }
        // Nothing is drawn or felt for a fight that is off the screen.
        val seen = abs(m.x - s.x) < 760f && abs(m.y - s.y) < 1100f
        if (seen) {
            s.burst(if (m.beast == Beast.JELLY) FxKind.SPLASH else FxKind.INK, m.x, m.y, 5, 110f, 24f, 3.8f)
            s.pop("-${kotlin.math.round(amount).toInt()}", m.x, m.y, 0xFFD9A44E.toInt())
        }
        if (m.hp <= 0 && world.mobs.remove(m)) {
            if (seen) s.burst(FxKind.INK, m.x, m.y, if (m.beast.boss) 22 else 10, 140f, 28f, 4.6f)
            if (seen && mine) s.jolt(if (m.beast.boss) 10f else 4.5f, if (m.beast.boss) .07f else .032f)
            slay(m, mine)
        } else if (seen && mine) s.jolt(2.8f, .022f)
    }

    private fun slay(m: Mob, mine: Boolean) {
        if (mine) s.log.slain[m.beast] = (s.log.slain[m.beast] ?: 0) + 1
        fun drop(i: Item, n: Int, k: Int = 0) = s.spill(i, n, m.x + k * 24f, m.y + abs(k) * 6f)
        when (m.beast) {
            Beast.SKITTER -> drop(Item.MEAT, 1)
            Beast.PINCHER -> { drop(Item.MEAT, 2); drop(Item.SHELL, 1, 1) }
            Beast.BOATBACK -> { drop(Item.HIDE, 2, -1); drop(Item.MEAT, 2, 1); drop(Item.TIMBER, 2); drop(Item.BONE, 2, 2); if (rng.nextFloat() < .2f) drop(Item.AMBERGRIS, 1, -2) }
            Beast.JELLY -> drop(Item.JELLY, 1)
            Beast.ANGLER -> { drop(Item.OIL, 1, -1); drop(Item.HIDE, 1, 1); drop(Item.FISH, 1) }
            Beast.EEL -> drop(Item.FISH, 2)
            Beast.URCHIN -> { drop(Item.SHELL, 3); drop(Item.BONE, 1, 1) }
            Beast.HOLLOW -> { drop(Item.SCRAP, 3, -1); drop(Item.HIDE, 1, 1); if (rng.nextFloat() < .5f) drop(Item.BRASS, 1) }
            Beast.MIMIC -> { drop(Item.PEARL, 2, -1); drop(Item.MEAT, 1, 1) }
            Beast.MITE -> if (rng.nextFloat() < .3f) drop(Item.ROT, 1)
            Beast.TOLLER -> { drop(Item.BELL_HEART, 1); drop(Item.BRASS, 4, 1); drop(Item.HIDE, 3, -1); drop(Item.MEAT, 4, 2); s.cues += Cue.PAGE; s.say("The bell falls silent") }
            Beast.WIDOW -> { drop(Item.WIDOW_LURE, 1); drop(Item.OIL, 5, 1); drop(Item.PEARL, 2, -1); drop(Item.AMBERGRIS, 1, 2); s.widowFell = s.day; s.cues += Cue.PAGE; s.say("Her light is yours now") }
        }
    }

    fun scare(r: Float, seconds: Float) {
        for (m in world.mobs) if (!m.beast.boss && hypot(m.x - s.x, m.y - s.y) < r) { m.scared = seconds; m.angry = 0f; m.windup = 0f }
    }

    // ---- arriving ----

    private fun arrive(b: Beast, d: Float, n: Int = 1, inLight: Boolean = false): Boolean {
        // Nothing should appear out of thin air. An upright screen can see this far up and down, so there they come from the sides.
        val a = if (!s.upright) rng.nextFloat() * World.TAU else (rng.nextFloat() - .5f) * 1.6f + if (rng.nextBoolean()) World.TAU / 2 else 0f
        val px = s.x + cos(a) * d; val py = s.y + sin(a) * d
        if (world.biomeAt(px, py) == Biome.TRENCH || !inLight && s.litAt(px, py)) return false
        repeat(n) { world.mobs += Mob(b, px + it * 17f % 60, py + it * 29f % 50) }
        return true
    }

    fun swarm() {
        if (world.mobs.count { it.beast == Beast.MITE } < 6) repeat(6) { if (arrive(Beast.MITE, 560f, 4 + s.day / 15, true)) return }
    }

    private fun arrivals(dt: Float) {
        if (s.won && !world.cave) return
        val anglers = world.mobs.count { it.beast == Beast.ANGLER }
        val fogbound = s.season == Season.FOG && !world.cave && s.skyTide < .3f
        if (s.tide > .7f || fogbound) {
            val cap = if (fogbound) 1 else if (world.cave) 2 else min(4, 1 + s.day / 3) + if (s.kingTide) 2 else 0
            if (anglers < cap && rng.nextFloat() < dt * if (fogbound) .03f else .12f) arrive(Beast.ANGLER, 620f)
        }
        if (s.tide > .7f && !world.cave && s.day >= 5) {
            val cap = if (s.kingTide) 1 + s.day / 15 else if (world.biomeAt(s.x, s.y) == Biome.WRECKS) 1 else 0
            if (world.mobs.count { it.beast == Beast.HOLLOW } < cap && rng.nextFloat() < dt * .06f) arrive(Beast.HOLLOW, 640f, inLight = true)
        }
    }

    // ---- behaving ----

    fun step(dt: Float) {
        arrivals(dt)
        for (m in world.mobs.toList()) {
            val d = hypot(s.x - m.x, s.y - m.y)
            if (d > 1500f && m.beast != Beast.ANGLER) continue
            if (d < 420f && !(m.beast == Beast.MIMIC && !m.awake)) s.log.met += m.beast
            step(m, dt)
        }
        world.mobs.removeAll { it.hp <= 0 }
    }

    private fun step(m: Mob, dt: Float) {
        m.gait = max(0f, m.gait - dt * 4)
        m.think -= dt; m.cooldown -= dt
        m.angry = (m.angry - dt).coerceAtLeast(0f); m.hurt = (m.hurt - dt * 4).coerceAtLeast(0f)
        if (m.ring > 0) { m.ring += dt * 1.1f; if (m.ring > 1f) m.ring = 0f }
        spikes(m)
        if (m.hp <= 0) return
        if (m.pinned > 0) { m.pinned -= dt; return }

        // Hunters go for a decoy if there is one.
        val lure = if (hostile(m) && !m.beast.boss) world.built.firstOrNull { it.kind == Kind.DECOY && hypot(it.x - m.x, it.y - m.y) < 460f } else null
        val gx = lure?.x ?: s.x; val gy = lure?.y ?: s.y
        val dx = gx - m.x; val dy = gy - m.y; val d = hypot(dx, dy).coerceAtLeast(1f)

        if (m.beast == Beast.ANGLER) {
            val home = world.cave || s.season == Season.FOG || s.tide >= .3f
            if (!home || s.litAt(m.x, m.y, -60f)) { m.hp -= dt * 30f; m.hurt = .4f } // light burns them away
        }
        if (m.beast.boss && boss(m, dt, d)) return
        if (m.windup > 0) {
            m.windup -= dt
            if (m.windup <= 0) {
                m.cooldown = 1.3f
                if (d < m.beast.radius + 50f) { if (lure != null) { lure.fuel -= 14f; lure.shake = 1f } else s.hurt(m.beast.damage) }
            }
            return
        }
        if (m.scared > 0) { m.scared -= dt; walk(m, -dx / d, -dy / d, m.beast.speed, dt); return }

        if ((m.beast == Beast.PINCHER || m.beast == Beast.EEL) && snap(m)) return

        when (m.beast) {
            Beast.MIMIC -> { if (d < 92f && !m.awake) { m.awake = true; m.windup = .55f; s.cues += Cue.ROAR } else if (d > 420f) m.awake = false else if (m.awake && d < 86f && m.cooldown <= 0) m.windup = .5f; m.faceLeft = dx < 0; return }
            Beast.EEL -> { eel(m, dt, dx / d, dy / d, d); return }
            Beast.URCHIN -> { urchin(m, dt, dx / d, dy / d, d); return }
            else -> Unit
        }
        val hunting = when (m.beast) {
            Beast.ANGLER -> s.body != Item.CLOAK || lure != null || m.angry > 0
            Beast.PINCHER -> d < (if (s.season == Season.BLOOM) 330f else 210f) || m.angry > 0
            Beast.BOATBACK -> m.angry > 0
            Beast.TOLLER -> d < 460f || m.angry > 0
            Beast.WIDOW -> (d < 520f || m.angry > 0) && hypot(m.homeX - s.x, m.homeY - s.y) < 1100f
            Beast.HOLLOW, Beast.MITE -> true
            else -> false
        }
        if (hunting) hunt(m, dt, dx, dy, d) else wander(m, dt, dx, dy, d)
        if (m.beast == Beast.JELLY && d < 34f && m.cooldown <= 0) { m.cooldown = 1.5f; s.hurt(m.beast.damage) }
    }

    /** A little living ecology: pinchers and eels eat any skitter or bloom mite that strays too close. */
    private fun snap(m: Mob): Boolean {
        if (m.cooldown > 0f) return false
        val prey = world.mobs.firstOrNull { it.hp > 0 && (it.beast == Beast.SKITTER || it.beast == Beast.MITE) && hypot(it.x - m.x, it.y - m.y) < m.beast.radius + it.beast.radius + 32f } ?: return false
        m.cooldown = 1.6f; m.faceLeft = prey.x < m.x
        wound(prey, m.beast.damage, mine = false)
        return true
    }

    private fun hunt(m: Mob, dt: Float, dx: Float, dy: Float, d: Float) {
        if (d < m.beast.radius + 32f) {
            m.vx = 0f; m.vy = 0f; m.faceLeft = dx < 0
            if (m.cooldown <= 0) m.windup = when (m.beast) { Beast.TOLLER -> .95f; Beast.HOLLOW -> .7f; Beast.MITE -> .25f; else -> .45f }
            return
        }
        var vx = dx / d; var vy = dy / d; var speed = m.beast.speed
        if (m.beast == Beast.HOLLOW && s.litAt(m.x, m.y)) speed *= .55f
        // An angler will not cross into the light; it circles, waiting.
        if (m.beast == Beast.ANGLER && s.litAt(m.x + vx * 40, m.y + vy * 40)) {
            val side = if ((m.homeX.toInt() and 1) == 0) 1f else -1f
            vx = -dy / d * side; vy = dx / d * side; speed *= .55f
            if (s.litAt(m.x + vx * 40, m.y + vy * 40)) { vx = -dx / d; vy = -dy / d }
        }
        if (walk(m, vx, vy, speed, dt) || m.cooldown > 0) return
        // Something is in the way. If the player built it, break it.
        val w = world.built.firstOrNull { (it.kind == Kind.WALL || it.kind == Kind.GATE) && hypot(it.x - m.x, it.y - m.y) < it.kind.radius + m.beast.radius + 34f } ?: return
        m.cooldown = 1.2f; w.shake = 1f; s.cues += Cue.CHOP
        w.hp -= if (m.beast.boss) 4 else 1
        if (w.hp <= 0) world.remove(w)
    }

    private fun wander(m: Mob, dt: Float, dx: Float, dy: Float, d: Float) {
        var speed = m.beast.speed
        if (m.beast == Beast.SKITTER && d < 130f) { m.vx = -dx / d; m.vy = -dy / d; m.think = .8f }
        else {
            if (m.think <= 0) {
                m.think = 1.2f + rng.nextFloat() * 2.5f
                val a = rng.nextFloat() * World.TAU
                if (rng.nextFloat() < .45f) { m.vx = 0f; m.vy = 0f } else { m.vx = cos(a); m.vy = sin(a) }
                val hx = m.homeX - m.x; val hy = m.homeY - m.y; val h = hypot(hx, hy)
                if (h > 320f) { m.vx = hx / h; m.vy = hy / h }
            }
            if (m.beast != Beast.JELLY && !(m.beast == Beast.SKITTER && d < 190f)) speed *= .35f
        }
        if ((m.vx != 0f || m.vy != 0f) && !walk(m, m.vx, m.vy, speed, dt)) m.think = min(m.think, .15f)
    }

    /** Coil, lunge, rest. */
    private fun eel(m: Mob, dt: Float, ux: Float, uy: Float, d: Float) {
        m.trick -= dt
        when {
            d > 300f && m.angry <= 0 -> wander(m, dt, ux * d, uy * d, d)
            m.trick > .8f -> m.faceLeft = ux < 0
            m.trick > 0 -> {
                if (m.trick + dt > .8f) { m.vx = ux; m.vy = uy }
                walk(m, m.vx, m.vy, m.beast.speed * 1.35f, dt)
                if (d < 44f && m.cooldown <= 0) { m.cooldown = 1f; s.hurt(m.beast.damage) }
            }
            else -> m.trick = 2.3f
        }
    }

    /** Sits still, then rolls at you in a straight line. */
    private fun urchin(m: Mob, dt: Float, ux: Float, uy: Float, d: Float) {
        m.trick -= dt
        when {
            m.trick > 1.1f -> Unit
            m.trick > 0 -> {
                if (m.trick + dt > 1.1f) { m.vx = ux; m.vy = uy; m.awake = true }
                if (!walk(m, m.vx, m.vy, m.beast.speed, dt)) m.trick = 0f
                if (d < 42f && m.cooldown <= 0) { m.cooldown = 1.2f; s.hurt(m.beast.damage) }
            }
            else -> { m.awake = false; if (d < 230f || m.angry > 0) m.trick = 1.9f else m.trick = 0f }
        }
    }

    /** True while a boss is busy with something other than chasing. */
    private fun boss(m: Mob, dt: Float, d: Float): Boolean {
        if (d < 520f) m.trick -= dt
        if (m.windup > 0 && m.beast == Beast.TOLLER) {
            m.windup -= dt
            if (m.windup <= 0) {
                m.cooldown = 1.9f; s.cues += Cue.BOOM; s.flash = .25f; s.jolt(11f, .045f)
                s.burst(FxKind.CHIP, m.x, m.y, 12, 160f, 18f, 4.5f)
                if (d < 160f) s.hurt(m.beast.damage)
                for (o in world.mobs.toList()) if (o !== m && !o.beast.boss && hypot(o.x - m.x, o.y - m.y) < 160f) wound(o, m.beast.damage * 1.4f, mine = false)
            }
            return true
        }
        if (m.trick > 0 || d > 480f) return false
        m.ring = .01f
        if (m.beast == Beast.TOLLER) { m.trick = 8.5f; s.rung = 2.6f; s.cues += Cue.BELL; s.say("The bell rings through you") }
        else { m.trick = 10f; s.snuffed = 3.2f; s.cues += Cue.ROAR; s.say("She breathes in, and your light goes out") }
        return false
    }

    private fun spikes(m: Mob) {
        if (m.hurt > 0 || m.beast == Beast.JELLY) return
        val t = world.built.firstOrNull { it.kind == Kind.SPIKES && hypot(it.x - m.x, it.y - m.y) < m.beast.radius * .5f + 24f } ?: return
        t.shake = 1f; s.cues += Cue.HIT
        if (--t.hp <= 0) world.remove(t)
        wound(m, 24f)
    }

    private fun walk(m: Mob, vx: Float, vy: Float, speed: Float, dt: Float): Boolean {
        m.vx = vx; m.vy = vy
        if (abs(vx) > .1f) m.faceLeft = vx < 0
        m.walk += speed * dt; m.gait = min(1f, m.gait + dt * 14)
        return shove(m, vx * speed * dt, vy * speed * dt)
    }

    private fun shove(m: Mob, dx: Float, dy: Float): Boolean {
        val swims = m.beast == Beast.ANGLER || m.beast == Beast.JELLY || m.beast == Beast.WIDOW || m.beast == Beast.MITE
        fun ok(px: Float, py: Float): Boolean {
            if (world.biomeAt(px, py) == Biome.TRENCH) return false
            world.near(px, py, 110f) {
                val barrier = it.kind == Kind.WALL || it.kind == Kind.GATE
                if (it.kind.radius > 0 && (!swims || barrier) && !(m.beast == Beast.TOLLER && !barrier)) {
                    val d = hypot(it.x - px, it.y - py)
                    if (d < it.kind.radius + m.beast.radius * .5f && hypot(it.x - m.x, it.y - m.y) >= d) return false
                }
            }
            return true
        }
        if (ok(m.x + dx, m.y + dy)) { m.x += dx; m.y += dy; return true }
        if (abs(dx) > .2f && ok(m.x + dx, m.y)) { m.x += dx; return true }
        if (abs(dy) > .2f && ok(m.x, m.y + dy)) { m.y += dy; return true }
        return false
    }
}
