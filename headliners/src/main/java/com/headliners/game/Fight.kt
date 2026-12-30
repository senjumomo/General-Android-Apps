package com.headliners.game

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sign
import kotlin.random.Random

/** What a player is holding, and the last button they pressed. */
class Pad {
    var x = 0f
    var y = 0f
    var pressed: Button? = null; private set
    /** Whether the KI button is being held down. */
    var charging = false
    /** Every press there has been, for when two beams meet. */
    var presses = 0; private set
    private var age = 99

    fun press(b: Button) { pressed = b; age = 0; presses++ }
    fun take() { pressed = null }
    fun clear() { x = 0f; y = 0f; pressed = null; charging = false }
    internal fun tick() { if (++age > 9) pressed = null }
}

/** KI does something only in Z Mode. */
enum class Button { PUNCH, KICK, SPECIAL, GRAB, SUPER, KI }

enum class Act { STAND, WALK, CROUCH, JUMP, DASH, ATTACK, BLOCK, HURT, FALL, DOWN, RISE, HELD, WIN, LOSE }

enum class Sfx { SWISH, JAB, HEAVY, BLOCK, JUMP, LAND, SPLASH, THUD, BOOM, SUPER, GRAB, ROCKET, FLAME, BEAM, COUNTER, BELL, KO, FLAG, KI, CHARGE, RAY, WARP, AURA, GOLDEN, CLASH }

/** Something the view and the speakers may want to know about. */
class Event(val sfx: Sfx, val x: Float, val y: Float, val power: Float = 0f, val by: Int = 0)

class Shot(val kind: ShotKind, val owner: Int, var x: Float, var y: Float, var vx: Float, var vy: Float, val dir: Int, val dmg: Int, var life: Int, val by: Move, val delay: Int = 0) {
    var age = 0
    var spent = false
    var cool = 0
}

/** Two beams that have met. [push] runs from -1, where the first fighter's is thrown back on him, to 1. */
class Clash(val a: Shot, val b: Shot) {
    var t = 0
    var push = 0f
    var x = 0f
    internal val seen = IntArray(2)
}

class Fighter(val index: Int, val who: Who) {
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var face = if (index == 0) 1 else -1
    var hp = who.hp
    var meter = 0f
    var act = Act.STAND
    var t = 0
    var move: Move? = null
    var landed = false
    var hitsLeft = 0
    var hitCool = 0
    var stun = 0
    var low = false
    var armorLeft = 0
    var rounds = 0
    /** Blows taken without getting away, for the counter on screen and to stop endless juggles. */
    var combo = 0
    var comboDmg = 0
    var juggle = 0
    var countered = false
    var holding: Fighter? = null
    var holdT = 0
    var invulnerable = 0
    /** Ticks of golden hair left: stronger and faster while it lasts. */
    var golden = 0
    private var tapDir = 0
    private var tapAge = 99
    private var lastX = 0
    private var jumpHeld = false
    val pad = Pad()

    val grounded get() = y <= 0f && vy <= 0f
    val free get() = act == Act.STAND || act == Act.WALK || act == Act.CROUCH
    val crouching get() = act == Act.CROUCH || (act == Act.BLOCK && low) || (act == Act.ATTACK && (move?.id == "sweep" || (move?.id == "upper" && t < 5)))
    val height get() = if (crouching) 190f else 285f
    /** Out of sight for a moment, on the way to somewhere else. */
    val gone get() = act == Act.ATTACK && move?.id == "warp" && phase == 1
    val pace get() = who.walk * if (golden > 0) 1.25f else 1f
    val phase get() = move?.let { if (t < it.startup) 0 else if (t < it.startup + it.active) 1 else 2 } ?: 0

    fun set(a: Act) { act = a; t = 0; if (a != Act.ATTACK) move = null }

    internal fun begin(m: Move) { act = Act.ATTACK; t = 0; move = m; landed = false; hitsLeft = m.hits; hitCool = 0; countered = false; armorLeft = if (m.armor) 1 else 0; if (y <= 0f) vx = 0f }

    /** Double taps, read once a tick whatever the fighter is doing. */
    internal fun taps(): Int {
        val now = if (pad.x > .5f) 1 else if (pad.x < -.5f) -1 else 0
        var dash = 0
        tapAge++
        if (now != 0 && now != lastX) { if (now == tapDir && tapAge < 14) { dash = now; tapDir = 0 } else { tapDir = now; tapAge = 0 } }
        lastX = now
        return dash
    }

    internal fun wantsJump(): Boolean { val up = pad.y > .55f; val go = up && !jumpHeld; jumpHeld = up; return go }
}

enum class Stage { INTRO, FIGHT, KO, OVER }

/** One match, best of three. Everything here runs in fixed ticks and never touches the screen. */
class Fight(a: Who, b: Who, val seed: Int = 1, val training: Boolean = false, var zed: Boolean = false) {
    val f = arrayOf(Fighter(0, a), Fighter(1, b))
    val shots = ArrayList<Shot>()
    val events = ArrayList<Event>()
    val rnd = Random(seed)
    var stage = Stage.INTRO
    var round = 1
    var clock = 0
    var time = ROUND
    /** Ticks for which everything stands still so a blow can be felt. */
    var freeze = 0
    /** Who is showing off their super, and for how much longer. */
    var showing = -1
    var showT = 0
    /** 0 or 1, or -1 for a draw. */
    var winner = -1
    var ticks = 0
    var perfect = false
    var clash: Clash? = null; private set

    init { reset() }

    private fun reset() {
        for (p in f) {
            p.x = WIDE / 2 + if (p.index == 0) -210f else 210f; p.y = 0f; p.vx = 0f; p.vy = 0f; p.face = if (p.index == 0) 1 else -1
            p.hp = p.who.hp; p.combo = 0; p.comboDmg = 0; p.juggle = 0; p.holding = null; p.set(Act.STAND); p.invulnerable = 0; p.golden = 0; p.pad.take()
        }
        shots.clear(); clash = null; time = ROUND; clock = 0; freeze = 0; showT = 0; showing = -1; stage = Stage.INTRO; winner = -1
        say(Sfx.BELL, WIDE / 2, 300f)
    }

    private fun say(s: Sfx, x: Float, y: Float, power: Float = 0f, by: Int = 0) { events += Event(s, x, y, power, by) }
    fun other(p: Fighter) = f[1 - p.index]

    fun step() {
        ticks++
        f.forEach { it.pad.tick() }
        if (showT > 0) { if (--showT == 0) showing = -1; return }
        if (freeze > 0) { freeze--; return }
        clock++
        when (stage) {
            Stage.INTRO -> if (clock >= 115) { stage = Stage.FIGHT; clock = 0 }
            Stage.FIGHT -> if (!training && --time <= 0) timeUp()
            Stage.KO -> if (clock == 95) pose() else if (clock >= 230) next()
            Stage.OVER -> {}
        }
        for (p in f) live(p)
        for (p in f) strike(p)
        fly()
        apart()
        for (p in f) if (p.act !in STUNNED) { p.combo = 0; p.comboDmg = 0; p.juggle = 0; if (training) { p.hp = minOf(p.who.hp, p.hp + 12); p.meter = minOf(100f, p.meter + 1f) } }
    }

    // ---- moving about ----

    private fun live(p: Fighter) {
        val foe = other(p)
        p.t++
        if (p.invulnerable > 0) p.invulnerable--
        if (p.golden > 0 && stage == Stage.FIGHT) p.golden--
        val dash = p.taps(); val jump = p.wantsJump()
        val inPlay = stage == Stage.FIGHT
        when (p.act) {
            Act.STAND, Act.WALK, Act.CROUCH -> {
                if (foe.x != p.x) p.face = if (foe.x > p.x) 1 else -1
                p.vx = 0f
                if (inPlay && !attack(p)) when {
                    jump -> { p.set(Act.JUMP); p.vy = 17.5f; p.vx = p.pad.x.let { if (abs(it) > .35f) sign(it) * (p.pace + 2.2f) else 0f }; say(Sfx.JUMP, p.x, 0f) }
                    dash != 0 -> { p.set(Act.DASH); p.vx = dash * (if (dash == p.face) 13.5f else 11.5f) * (.75f + p.pace / 20f); say(Sfx.SWISH, p.x, 100f) }
                    p.pad.y < -.45f -> if (p.act != Act.CROUCH) p.set(Act.CROUCH)
                    abs(p.pad.x) > .35f -> { if (p.act != Act.WALK) p.set(Act.WALK); p.vx = sign(p.pad.x) * p.pace * if (sign(p.pad.x).toInt() == p.face) 1f else .78f }
                    p.act != Act.STAND -> p.set(Act.STAND)
                } else if (!inPlay && p.act != Act.STAND) p.set(Act.STAND)
            }
            Act.DASH -> { p.vx *= .93f; if (p.t > 5 && inPlay) attack(p); if (p.act == Act.DASH && p.t > 15) p.set(Act.STAND) }
            Act.JUMP -> if (inPlay) when (p.pad.pressed) {
                Button.PUNCH -> { p.pad.take(); p.begin(Moves.normal("airpunch")); say(Sfx.SWISH, p.x, p.y + 150) }
                Button.KICK -> { p.pad.take(); p.begin(Moves.normal("airkick")); say(Sfx.SWISH, p.x, p.y + 150) }
                else -> {}
            }
            Act.ATTACK -> attacking(p)
            Act.BLOCK, Act.HURT -> { p.vx *= .86f; if (p.t >= p.stun) p.set(if (p.low) Act.CROUCH else Act.STAND) }
            Act.FALL -> {}
            Act.DOWN -> { p.vx *= .85f; if (p.hp > 0 && p.t > 26) { p.set(Act.RISE); p.invulnerable = 26 } }
            Act.RISE -> { p.vx = 0f; if (p.t > 18) p.set(Act.STAND) }
            Act.HELD, Act.WIN, Act.LOSE -> p.vx = 0f
        }
        if (p.act == Act.HELD) return
        p.x += p.vx
        val was = p.y
        if (p.y > 0f || p.vy > 0f) { p.y += p.vy; p.vy -= if (p.act == Act.FALL) .72f else .86f }
        if (p.y <= 0f && was > 0f) land(p)
        if (p.y < 0f) p.y = 0f
    }

    private fun land(p: Fighter) {
        p.y = 0f; p.vy = 0f
        when {
            p.act == Act.FALL -> { p.set(Act.DOWN); p.vx *= .6f; say(Sfx.THUD, p.x, 0f, 1f) }
            p.act == Act.JUMP || p.move?.air == true -> { p.vx = 0f; p.set(Act.STAND); say(Sfx.LAND, p.x, 0f) }
            else -> say(Sfx.LAND, p.x, 0f)
        }
    }

    private fun ready(p: Fighter): Move? {
        val b = p.pad.pressed ?: return null
        val s = Moves.specials(p.who); val fwd = p.pad.x * p.face > .4f; val down = p.pad.y < -.45f
        return when (b) {
            Button.PUNCH -> Moves.normal(if (down) "upper" else "jab")
            Button.KICK -> Moves.normal(if (down) "sweep" else if (fwd) "axe" else "kick")
            Button.GRAB -> Moves.normal("grab")
            Button.SPECIAL -> if (down) s[2] else if (fwd) s[1] else s[0]
            Button.SUPER -> if (p.meter < 100f) null else if (zed && down) Moves.zed(p.who)[4] else s[3]
            Button.KI -> if (!zed) null else Moves.zed(p.who).let { z -> if (down) z[3] else if (fwd) z[1] else if (p.pad.x * p.face < -.4f) z[2] else z[0] }
        }
    }

    private fun attack(p: Fighter): Boolean { val m = ready(p) ?: return false; start(p, m); return true }

    private fun start(p: Fighter, m: Move) {
        p.pad.take(); p.begin(m)
        if (m.safe > 0) p.invulnerable = m.safe
        if (m.rank == 2) { p.meter = 0f; showing = p.index; showT = 48; say(Sfx.SUPER, p.x, 200f, 1f, p.index) }
        else { if (m.rank == 1) if (m.dmg > 0) p.meter = minOf(100f, p.meter + 3f); say(when (m.id) { "whip" -> Sfx.FLAG; "kame" -> Sfx.CHARGE; "power" -> Sfx.AURA; "warp" -> Sfx.WARP; else -> Sfx.SWISH }, p.x + p.face * 60, 180f, if (m.heavy) 1f else 0f, p.index) }
    }

    private fun attacking(p: Fighter) {
        val m = p.move ?: return p.set(Act.STAND)
        val foe = other(p)
        if (p.hitCool > 0) p.hitCool--
        p.holding?.let { return hold(p, it, m) }
        if (p.y <= 0f) p.vx = 0f
        if (m.lunge > 0 && p.t in m.startup / 2..m.startup + m.active && !(p.landed && m.hits == 1)) p.vx = p.face * m.lunge
        if (m.hop > 0 && p.t == m.startup) { p.vy = m.hop; if (m.id == "pyro") say(Sfx.FLAME, p.x, 150f, 1f) }
        if (clash?.let { it.a.owner == p.index || it.b.owner == p.index } == true) { p.t--; return }
        if (m.id == "warp") { warp(p, foe, m); if (p.t > m.startup + m.active && attack(p)) return }
        if (m.id == "power") power(p, foe, m)
        if (m.shot != null) release(p, foe, m)
        // A blow that connects can run on into the next one.
        if (p.landed && p.t >= m.startup && !m.air && m.rank < 2 && !m.grab && !m.counter && m.hop == 0f) {
            val want = p.pad.pressed
            if (want == Button.PUNCH && m.chain != null && p.pad.y > -.45f) return start(p, Moves.normal(m.chain))
            val n = ready(p)
            if (n != null && (n.rank > m.rank || (m.rank == 0 && n.rank == 0 && !n.grab && m.chain != null && want == Button.KICK || (m.chain != null && n.id == "upper")))) return start(p, n)
        }
        if (p.t >= m.length && (p.y <= 0f || !m.air)) if (p.y > 0f) { p.act = Act.JUMP; p.move = null } else p.set(Act.STAND)
    }

    /** Gone, and there again behind the other one's back. */
    private fun warp(p: Fighter, foe: Fighter, m: Move) {
        if (p.t == m.startup - 2) p.invulnerable = 14
        if (p.t != m.startup + 3) return
        val side = if (foe.x >= p.x) 1f else -1f
        // With a wall behind the other one there is no room, so he turns up where he was going from.
        val to = foe.x + side * 112f; p.x = if (to in EDGE..WIDE - EDGE) to else foe.x - side * 112f
        p.face = if (foe.x > p.x) 1 else -1; say(Sfx.WARP, p.x, 160f, 1f, p.index)
    }

    /** For as long as the button is held the meter climbs; once it is full it is spent on golden hair. */
    private fun power(p: Fighter, foe: Fighter, m: Move) {
        if (p.phase != 1) return
        if (p.golden > 0) { p.golden = minOf(GOLDEN, p.golden + 2) } else p.meter = minOf(100f, p.meter + .85f)
        if (p.meter >= 100f && p.golden == 0) {
            p.golden = GOLDEN; p.meter = 0f; p.t = m.startup + 1; p.invulnerable = 34; freeze = 10; say(Sfx.GOLDEN, p.x, 160f, 1f, p.index)
            if (abs(foe.x - p.x) < 260f && foe.y < 200f) hit(p, foe, m, if (foe.x > p.x) 1 else -1, foe.x, foe.y + 150, dmg = 40, down = true, guard = Guard.NONE)
        }
        if (p.pad.charging && p.t == m.startup + m.active - 1) { p.t = m.startup - 1; say(Sfx.AURA, p.x, 160f, 0f, p.index) }
    }

    private fun hold(p: Fighter, v: Fighter, m: Move) {
        p.vx = 0f; p.holdT++
        val hug = m.id == "hug"; val end = if (hug) 48 else 24
        v.x = p.x + p.face * (if (hug) 52f else 62f + 0f * p.holdT); v.y = if (hug) 14f else minOf(60f, p.holdT * 3f); v.face = -p.face
        if (v.x !in EDGE..WIDE - EDGE) { v.x = v.x.coerceIn(EDGE, WIDE - EDGE); p.x = v.x - p.face * 52f }
        if (hug && p.holdT % 14 == 13 && p.holdT < end - 4) { say(Sfx.HEAVY, v.x, 180f, .5f, p.index); freeze = 4 }
        if (p.holdT >= end) {
            p.holding = null; p.t = m.startup + m.active
            v.set(Act.FALL); v.y = maxOf(v.y, 20f); v.vx = p.face * 9f; v.vy = 10f; v.juggle = 9
            harm(p, v, m.dmg.toFloat(), 1f); say(Sfx.HEAVY, v.x, 170f, 1f, p.index); freeze = 8
        }
    }

    // ---- hitting ----

    private fun release(p: Fighter, foe: Fighter, m: Move) {
        val k = p.t - m.startup
        when (m.shot) {
            ShotKind.SPLASH -> if (k == 0) { shots += Shot(ShotKind.SPLASH, p.index, p.x + p.face * 90, 225f, p.face * 15f, 5.5f, p.face, m.dmg, 90, m); say(Sfx.SPLASH, p.x + p.face * 80, 190f) }
            ShotKind.WAVE -> if (k == 0) { shots += Shot(ShotKind.WAVE, p.index, p.x + p.face * 70, 0f, p.face * 12.5f, 0f, p.face, m.dmg, 62, m); say(Sfx.BOOM, p.x + p.face * 50, 0f, 1f) }
            ShotKind.BEAM -> if (k == 0) { shots += Shot(ShotKind.BEAM, p.index, p.x + p.face * 70, 0f, 0f, 0f, p.face, m.dmg, m.active, m); say(Sfx.BEAM, p.x, 150f, 1f) }
            ShotKind.BUCKET -> if (k == 0) shots += Shot(ShotKind.BUCKET, p.index, foe.x, 720f, 0f, -4f, p.face, m.dmg, 200, m, delay = 12)
            ShotKind.ROCKET -> if (k >= 0 && k % m.every == 0 && k / m.every < m.shots) {
                val n = k / m.every
                shots += Shot(ShotKind.ROCKET, p.index, foe.x + (rnd.nextFloat() - .5f) * 90f - p.face * 60f, 640f, p.face * 2f, -19f, p.face, if (n == m.shots - 1) m.dmg * 2 else m.dmg, 60, m)
                say(Sfx.ROCKET, p.x, 280f)
            }
            ShotKind.KI -> if (k >= 0 && k % m.every == 0 && k / m.every < m.shots) { shots += Shot(ShotKind.KI, p.index, p.x + p.face * 120, 212f + (k / m.every - 1) * 9f, p.face * 19f, 0f, p.face, m.dmg, 80, m); say(Sfx.KI, p.x + p.face * 110, 212f, 0f, p.index) }
            ShotKind.RAY -> if (k == 0) { shots += Shot(ShotKind.RAY, p.index, p.x + p.face * RAY, ray(m), 0f, 0f, p.face, m.dmg, m.active, m); say(Sfx.RAY, p.x + p.face * RAY, ray(m), if (m.rank == 2) 1f else .6f, p.index) }
            ShotKind.BOMB -> if (k == 0) { val far = abs(foe.x - p.x).coerceIn(200f, 900f); shots += Shot(ShotKind.BOMB, p.index, p.x + p.face * 60, 470f, p.face * far / 46f, -8.2f, p.face, m.dmg, 140, m); say(Sfx.ROCKET, p.x, 400f, 1f, p.index) }
            null -> {}
        }
    }
    /** How high a beam leaves the hands. */
    private fun ray(m: Move) = if (m.id == "cannon") 224f else 206f

    private fun touching(v: Fighter, x0: Float, x1: Float, y0: Float, y1: Float): Boolean {
        val half = if (v.act == Act.FALL) 65f else 42f; val top = if (v.act == Act.FALL) 120f else v.height
        return maxOf(x0, x1) > v.x - half && minOf(x0, x1) < v.x + half && y1 > v.y && y0 < v.y + top
    }

    private fun strike(p: Fighter) {
        val m = p.move ?: return
        if (p.act != Act.ATTACK || p.phase != 1 || m.shot != null || m.dmg == 0 || p.holding != null) return
        val v = other(p)
        if (m.counter && !p.countered) return
        if (p.hitsLeft <= 0 || p.hitCool > 0) return
        val r = if (m.rank == 0) p.who.reach else 1f
        val inset = if (m.x0 < 0) m.x0 else 0f
        if (!touching(v, p.x + p.face * inset, p.x + p.face * m.x1 * r, p.y + m.y0, p.y + m.y1)) return
        if (m.grab) {
            if (v.y > 0f || v.invulnerable > 0 || v.act in STUNNED || v.act == Act.RISE || v.act == Act.BLOCK || v.holding != null || stage != Stage.FIGHT) return
            p.hitsLeft = 0; p.landed = true; p.holding = v; p.holdT = 0; v.set(Act.HELD); v.vx = 0f; v.vy = 0f
            return say(Sfx.GRAB, v.x, 180f)
        }
        if (hit(p, v, m, p.face, (p.x + p.face * m.x1 * r * .85f).let { if (p.face > 0) minOf(it, v.x + 10) else maxOf(it, v.x - 10) }, (p.y + m.y0 + (m.y1 - m.y0) * .72f).coerceIn(v.y + 25, v.y + v.height - 25))) {
            p.hitsLeft--; p.hitCool = m.every; p.landed = true
        }
    }

    /** Whether the blow arrived at all, blocked or not. */
    private fun hit(p: Fighter, v: Fighter, m: Move, dir: Int, x: Float, y: Float, dmg: Int = m.dmg, down: Boolean = m.down, pop: Float = m.pop, guard: Guard = m.guard): Boolean {
        if (stage != Stage.FIGHT || v.invulnerable > 0 || v.act == Act.DOWN || v.act == Act.RISE || v.act == Act.HELD || v.act == Act.LOSE) return false
        if (v.act == Act.FALL && v.juggle > (if (m.rank == 2) 9 else 3)) return false
        val shield = v.move
        if (v.act == Act.ATTACK && shield?.counter == true && v.phase == 1 && !v.countered && m.rank < 2) {
            v.countered = true; v.t = shield.startup; v.hitsLeft = 1; freeze = 12; say(Sfx.COUNTER, v.x, 170f, 1f, v.index)
            return true
        }
        val away = v.pad.x * v.face < -.35f
        val low = v.pad.y < -.45f
        if ((v.free || v.act == Act.BLOCK) && v.y <= 0f && away && (guard == Guard.ANY || (guard == Guard.LOW && low) || (guard == Guard.HIGH && !low))) {
            v.low = low; v.set(Act.BLOCK); v.stun = 9 + m.stun / 2; v.vx = dir * m.push * .9f
            if (m.rank > 0) v.hp = maxOf(1, v.hp - (dmg * .14f).toInt())
            v.meter = minOf(100f, v.meter + 2.5f); p.meter = minOf(100f, p.meter + dmg / 40f)
            freeze = 4; say(Sfx.BLOCK, x, y, if (m.heavy) 1f else 0f, p.index)
            return true
        }
        if (v.act == Act.ATTACK && v.armorLeft > 0 && m.rank < 2 && v.phase < 2) {
            v.armorLeft--; v.hp = maxOf(1, v.hp - dmg / 2); freeze = 6; say(Sfx.BLOCK, x, y, 1f, p.index)
            return true
        }
        val airborne = v.y > 0f
        harm(p, v, dmg.toFloat() * (if (m.rank == 0) p.who.power else 1f) * if (p.golden > 0) 1.3f else 1f, .87f.pow(v.combo))
        v.holding?.let { it.set(Act.FALL); it.y = 20f; it.vy = 5f; v.holding = null }
        if (v.hp > 0 && !airborne && !down && pop == 0f) {
            v.low = v.crouching; v.set(Act.HURT); v.stun = m.stun; v.vx = dir * m.push
        } else {
            v.set(Act.FALL); v.juggle++; v.y = maxOf(v.y, 1f)
            v.vy = if (pop > 0) pop else if (down && !airborne) 7.5f else 8.5f
            v.vx = dir * (if (pop > 0) 2.4f else maxOf(4f, m.push * .8f))
        }
        // Blows against a wall push the attacker back instead.
        if (v.x < EDGE + 25 || v.x > WIDE - EDGE - 25) if (p.y <= 0f && m.shot == null && m.lunge == 0f) p.x -= dir * m.push * 2.2f
        freeze = if (dmg >= 100) 12 else if (m.heavy) 8 else 5
        say(if (m.heavy) Sfx.HEAVY else Sfx.JAB, x, y, dmg / 100f, p.index)
        return true
    }

    private fun harm(p: Fighter, v: Fighter, dmg: Float, scale: Float) {
        val d = (dmg * maxOf(.32f, scale)).toInt().coerceAtLeast(1)
        v.combo++; v.comboDmg += d
        v.hp = if (training) maxOf(1, v.hp - d) else maxOf(0, v.hp - d)
        if (p.move?.rank != 2) p.meter = minOf(100f, p.meter + d / 9f)
        v.meter = minOf(100f, v.meter + d / 14f)
        if (v.hp == 0 && stage == Stage.FIGHT) {
            stage = Stage.KO; clock = 0; winner = p.index; perfect = p.hp == p.who.hp
            if (v.act != Act.FALL) { v.set(Act.FALL); v.y = maxOf(v.y, 1f); v.vy = 11f; v.vx = p.face * 6f }
            say(Sfx.KO, v.x, 180f, 1f)
        }
    }

    private fun fly() {
        if (zed) meet()
        for (s in shots) {
            s.age++
            if (clash?.let { it.a === s || it.b === s } == true) continue
            if (s.age <= s.delay) { if (s.kind == ShotKind.BUCKET) s.x = f[1 - s.owner].x; continue }
            s.life--; if (s.cool > 0) s.cool--
            s.x += s.vx; s.y += s.vy
            val p = f[s.owner]; val v = f[1 - s.owner]; val m = s.by
            when (s.kind) {
                ShotKind.SPLASH -> { s.vy -= .42f; if (!s.spent && touching(v, s.x - 38, s.x + 38, s.y - 34, s.y + 34) && hit(p, v, m, s.dir, s.x, s.y)) { s.spent = true; s.life = 0; say(Sfx.SPLASH, s.x, s.y, 1f) }
                    if (s.y < 0) { s.life = 0; say(Sfx.SPLASH, s.x, 0f, .6f) } }
                ShotKind.WAVE -> if (!s.spent && touching(v, s.x - 36, s.x + 36, 0f, 58f) && hit(p, v, m, s.dir, s.x, 40f, down = true, guard = Guard.LOW)) { s.spent = true; s.life = 0 }
                ShotKind.BEAM -> {
                    s.x = p.x + p.face * 70f
                    if (p.move !== m) s.life = 0
                    else if (s.cool == 0) { val last = s.life < 9
                        if (touching(v, s.x, s.x + s.dir * 1100, 30f, 250f) && hit(p, v, m, s.dir, v.x, v.y + 150, dmg = if (last) s.dmg * 2 else s.dmg, down = last)) { if (v.act == Act.FALL && !last) { v.y = maxOf(v.y, 10f); v.vy = 4f }; freeze = 2; s.cool = 9 } }
                }
                ShotKind.KI -> {
                    val met = shots.firstOrNull { it.owner != s.owner && it.life > 0 && ((it.kind == ShotKind.KI && abs(it.x - s.x) < 44f) || (it.kind == ShotKind.RAY && (s.x - it.x) * it.dir > 0)) }
                    if (met != null) { s.life = 0; if (met.kind == ShotKind.KI) met.life = 0; say(Sfx.BOOM, s.x, s.y, .3f, s.owner) }
                    else if (touching(v, s.x - 30, s.x + 30, s.y - 26, s.y + 26) && hit(p, v, m, s.dir, s.x, s.y)) s.life = 0
                }
                ShotKind.RAY -> {
                    s.x = p.x + p.face * RAY; val thin = m.id == "cannon"
                    if (p.move !== m) s.life = 0
                    // Somebody far enough into a beam of his own lets it go at once, and the two meet.
                    else if (v.act == Act.ATTACK && v.move?.shot == ShotKind.RAY && v.phase == 0 && v.t >= 12 && v.face == -s.dir && (v.x - s.x) * s.dir > 60f && !s.spent) v.t = v.move!!.startup - 1
                    else if (s.cool == 0 && !s.spent) { val last = s.life < 9; val half = if (thin) 14f else 52f
                        if (touching(v, s.x - s.dir * 40, s.x + s.dir * 1100, s.y - half, s.y + half) && hit(p, v, m, s.dir, v.x, v.y + 150, dmg = if (last && !thin) s.dmg * 2 else s.dmg, down = last || thin)) {
                            if (thin) s.spent = true else { if (v.act == Act.FALL && !last) { v.y = maxOf(v.y, 10f); v.vy = 4f }; freeze = 2; s.cool = 9 } } }
                }
                ShotKind.BOMB -> { val on = touching(v, s.x - 105, s.x + 105, s.y - 105, s.y + 105)
                    if (on || s.y < 60f) { s.life = 0; if (on || touching(v, s.x - 210, s.x + 210, 0f, 260f)) hit(p, v, m, if (v.x >= s.x) 1 else -1, v.x, v.y + 130); say(Sfx.BOOM, s.x, maxOf(60f, s.y), 1.5f, s.owner); freeze = 14 } }
                ShotKind.BUCKET -> { s.vy -= .9f
                    if (!s.spent && s.y < 260f && touching(v, s.x - 85, s.x + 85, s.y, s.y + 170)) { if (hit(p, v, m, s.dir, v.x, v.y + 200, down = true)) s.spent = true }
                    if (s.y <= 0f) { s.life = 0; say(Sfx.BOOM, s.x, 0f, 1f); say(Sfx.SPLASH, s.x, 60f, 2f) } }
                ShotKind.ROCKET -> if (touching(v, s.x - 60, s.x + 60, s.y - 60, s.y + 60) || s.y < 20f) {
                    s.life = 0; if (touching(v, s.x - 85, s.x + 85, s.y - 85, s.y + 85)) { hit(p, v, m, s.dir, s.x, s.y, dmg = s.dmg, down = s.dmg > m.dmg); freeze = 3 }
                    say(Sfx.BOOM, s.x, maxOf(s.y, 20f), .5f, s.owner)
                }
            }
        }
        shots.removeAll { it.life <= 0 || it.x < -200 || it.x > WIDE + 200 }
    }

    /** Two beams that run into each other stop there, and the faster fingers push theirs through. */
    private fun meet() {
        val c = clash ?: run {
            val (a, b) = (0..1).map { i -> shots.firstOrNull { it.owner == i && it.kind == ShotKind.RAY && it.life > 0 && !it.spent } }
            if (a == null || b == null || a.dir == b.dir || (b.x - a.x) * a.dir < 60f || stage != Stage.FIGHT) return
            clash = Clash(a, b).also { it.x = (a.x + b.x) / 2; for (p in f) it.seen[p.index] = p.pad.presses }; say(Sfx.CLASH, (a.x + b.x) / 2, 210f, 1f); return
        }
        if (stage != Stage.FIGHT || f[0].move !== c.a.by || f[1].move !== c.b.by) { clash = null; return }
        c.t++
        for (p in f) { val n = p.pad.presses - c.seen[p.index]; c.seen[p.index] = p.pad.presses; val s = if (p.index == 0) c.a else c.b
            c.push += (if (p.index == 0) 1 else -1) * n * .085f * (if (p.golden > 0) 1.25f else 1f) * if (s.by.rank == 2) 1.3f else 1f }
        c.x = (c.a.x + c.b.x) / 2 + (c.b.x - c.a.x) / 2 * c.push.coerceIn(-1f, 1f) * .9f
        if (c.t % 20 == 0) say(Sfx.CLASH, c.x, 210f, 0f)
        if (abs(c.push) < 1f && c.t < 200) return
        val won = if (c.push == 0f) rnd.nextInt(2) else if (c.push > 0) 0 else 1; val p = f[won]; val v = f[1 - won]
        clash = null; (if (won == 0) c.b else c.a).life = 0; val s = if (won == 0) c.a else c.b; s.cool = 30; s.life = 14; s.spent = true; v.invulnerable = 0; v.set(Act.STAND)
        hit(p, v, s.by, s.dir, v.x, 170f, dmg = 230, down = true, guard = Guard.NONE); say(Sfx.BOOM, v.x, 150f, 1.5f, won); freeze = 14
    }

    /** Fighters cannot stand inside one another, leave the ground they are on, or get out of each other's sight. */
    private fun apart() {
        val (a, b) = f
        val held = a.act == Act.HELD || b.act == Act.HELD
        val flat = a.act == Act.DOWN || b.act == Act.DOWN || a.act == Act.FALL || b.act == Act.FALL
        if (!held && !flat && abs(a.y - b.y) < 170f) {
            val gap = b.x - a.x; val over = 82f - abs(gap)
            if (over > 0) { val d = if (gap == 0f) a.face.toFloat() else sign(gap); a.x -= d * over / 2; b.x += d * over / 2 }
        }
        for (p in f) p.x = p.x.coerceIn(EDGE, WIDE - EDGE)
        val far = abs(a.x - b.x) - REACH
        if (far > 0) { val d = sign(b.x - a.x); if (d * a.vx < 0) a.x += d * far else if (d * b.vx > 0) b.x -= d * far else { a.x += d * far / 2; b.x -= d * far / 2 } }
        if (!held && !flat && abs(a.y - b.y) < 170f && abs(a.x - b.x) < 81f) { // Someone is against the wall: the other gives way.
            val d = if (b.x >= a.x) 1f else -1f
            if (a.x <= EDGE + 1 || a.x >= WIDE - EDGE - 1) b.x = a.x + d * 82f else a.x = b.x - d * 82f
        }
    }

    // ---- rounds ----

    private fun timeUp() {
        val (a, b) = f; val pa = a.hp.toFloat() / a.who.hp; val pb = b.hp.toFloat() / b.who.hp
        winner = if (pa > pb) 0 else if (pb > pa) 1 else -1
        stage = Stage.KO; clock = 0; perfect = false; say(Sfx.BELL, WIDE / 2, 300f)
    }

    private fun pose() {
        for (p in f) { p.holding = null; if (p.y > 0f) continue; if (winner == p.index) p.set(Act.WIN) else if (p.hp > 0) p.set(Act.LOSE) }
        if (winner >= 0) f[winner].rounds++ else f.forEach { it.rounds++ }
    }

    private fun next() {
        val (a, b) = f
        if (maxOf(a.rounds, b.rounds) >= 2) { stage = Stage.OVER; clock = 0; winner = if (a.rounds > b.rounds) 0 else if (b.rounds > a.rounds) 1 else -1
            f.forEach { if (it.index == winner) it.set(Act.WIN) } }
        else { round++; reset() }
    }

    companion object {
        const val WIDE = 2200f
        const val EDGE = 70f
        const val REACH = 1000f
        const val ROUND = 75 * 60
        /** How long golden hair lasts, and how far in front of him a beam begins. */
        const val GOLDEN = 14 * 60
        const val RAY = 128f
        val STUNNED = setOf(Act.HURT, Act.FALL, Act.DOWN, Act.HELD)
    }
}
