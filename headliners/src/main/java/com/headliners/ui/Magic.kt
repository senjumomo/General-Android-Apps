package com.headliners.ui

import android.graphics.Canvas
import com.headliners.game.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val GOLD = 0xFFFFC05A.toInt()
private const val HOT = 0xFFFF6420.toInt()
private const val ICE = 0xFF9CDCFF.toInt()
private const val BLUE = 0xFF5B78FF.toInt()
private const val PALE = 0xFFFFFFFF.toInt()
private const val DUST = 0xFFB9B4C2.toInt()

/** Sparks, shock waves, water, fire and smoke. Works in fight units with y going up. */
class Magic(private val pen: Pen, private val glow: Glow) {
    private enum class K { SPARK, GLOW, RING, DROP, SMOKE, PAPER, HIT, FLAME }
    private class Bit(val k: K, var x: Float, var y: Float, var vx: Float, var vy: Float, val g: Float, val life: Float, val size: Float, val col: Int, val turn: Float) { var t = 0f }
    private val bits = ArrayList<Bit>()
    private val rnd = Random(3)
    var shake = 0f
    var flash = 0f
    private fun r(a: Float) = (rnd.nextFloat() - .5f) * 2 * a

    fun clear() { bits.clear(); shake = 0f; flash = 0f }
    private fun add(k: K, x: Float, y: Float, vx: Float, vy: Float, g: Float, life: Float, size: Float, col: Int, turn: Float = rnd.nextFloat() * 360) { if (bits.size < 280) bits += Bit(k, x, y, vx, vy, g, life, size, col, turn) }

    private fun burst(x: Float, y: Float, n: Int, speed: Float, col: Int, size: Float, g: Float = .3f) = repeat(n) { val a = rnd.nextFloat() * 2 * PI.toFloat(); val v = speed * (.3f + rnd.nextFloat() * 1.1f); add(K.SPARK, x, y, cos(a) * v, sin(a) * v, g, 12f + rnd.nextFloat() * 14, size * (.6f + rnd.nextFloat() * .8f), col) }
    private fun light(x: Float, y: Float, size: Float, col: Int, life: Float = 10f) = add(K.GLOW, x, y, 0f, 0f, 0f, life, size, col)
    private fun ring(x: Float, y: Float, size: Float, col: Int, life: Float = 16f) = add(K.RING, x, y, 0f, 0f, 0f, life, size, col)
    private fun hit(x: Float, y: Float, size: Float, col: Int) = add(K.HIT, x, y, 0f, 0f, 0f, 10f, size, col)
    private fun smoke(x: Float, y: Float, n: Int, v: Float, size: Float, col: Int = DUST, rise: Float = 1.6f) = repeat(n) { add(K.SMOKE, x + r(24f), y + r(8f), r(v), rnd.nextFloat() * rise, -.01f, 26f + rnd.nextFloat() * 22, size * (.7f + rnd.nextFloat() * .7f), col) }
    private fun splash(x: Float, y: Float, n: Int, v: Float) = repeat(n) { add(K.DROP, x + r(16f), y + r(16f), r(v), rnd.nextFloat() * v * 1.3f, .55f, 32f, 2.4f + rnd.nextFloat() * rnd.nextFloat() * 8, ICE) }
    fun paper(x: Float, y: Float) = add(K.PAPER, x, y, r(2f), -1.5f - rnd.nextFloat() * 2, 0f, 170f, 7f + rnd.nextFloat() * 6, SCRAPS[rnd.nextInt(SCRAPS.size)])

    fun on(e: Event) {
        when (e.sfx) {
            Sfx.JAB -> { hit(e.x, e.y, 105f, 0xFFFFE2B0.toInt()); burst(e.x, e.y, 12, 10f, GOLD, 4f); light(e.x, e.y, 110f, 0xFFB8420F.toInt()); shake = maxOf(shake, 3f) }
            Sfx.HEAVY -> { hit(e.x, e.y, 200f, 0xFFFFDDA6.toInt()); burst(e.x, e.y, 30, 17f, GOLD, 5f); burst(e.x, e.y, 10, 9f, PALE, 4f); light(e.x, e.y, 230f, 0xFFB8420F.toInt(), 14f); ring(e.x, e.y, 150f, 0xFFFFD9A0.toInt()); smoke(e.x, e.y, 4, 2f, 44f, 0xFF8A7F86.toInt()); shake = maxOf(shake, 9f) }
            Sfx.BLOCK -> { hit(e.x, e.y, 90f, ICE); ring(e.x, e.y, 84f, ICE, 13f); burst(e.x, e.y, 8, 8f, ICE, 3f); light(e.x, e.y, 110f, BLUE) }
            Sfx.COUNTER -> { ring(e.x, e.y, 300f, PALE, 24f); ring(e.x, e.y, 200f, HOT, 20f); hit(e.x, e.y, 260f, PALE); light(e.x, e.y, 380f, HOT, 20f); shake = 10f }
            Sfx.LAND, Sfx.JUMP -> smoke(e.x, 6f, 5, 2.8f, 30f)
            Sfx.THUD -> { smoke(e.x, 6f, 13, 5.5f, 48f); shake = maxOf(shake, 7f) }
            Sfx.SPLASH -> { splash(e.x, e.y, (20 + e.power * 34).toInt(), 6f + e.power * 4); light(e.x, e.y, 120f + e.power * 60, 0xFF3F8FC8.toInt()); smoke(e.x, e.y, 5, 3f, 50f, 0xFFCDE8F6.toInt()) }
            Sfx.BOOM -> { if (e.power > .8f) { smoke(e.x, 10f, 14, 7f, 62f); ring(e.x, 10f, 240f, PALE, 20f); shake = 13f } else { val col = listOf(GOLD, 0xFF4BE098.toInt(), 0xFF6B9BFF.toInt(), HOT)[rnd.nextInt(4)]; hit(e.x, e.y, 220f, col); burst(e.x, e.y, 34, 16f, col, 5f, .18f); burst(e.x, e.y, 10, 8f, PALE, 4f); light(e.x, e.y, 320f, col, 18f); smoke(e.x, e.y, 5, 2.4f, 70f, 0xFF6A6470.toInt()); shake = maxOf(shake, 8f) } }
            Sfx.SUPER -> { ring(e.x, 170f, 460f, GOLD, 32f); ring(e.x, 170f, 300f, PALE, 26f); hit(e.x, 170f, 330f, GOLD); light(e.x, 170f, 520f, GOLD, 32f) }
            Sfx.KO -> { flash = .6f; shake = 20f; hit(e.x, e.y, 520f, PALE); ring(e.x, e.y, 560f, PALE, 36f); burst(e.x, e.y, 46, 22f, GOLD, 7f); light(e.x, e.y, 620f, HOT, 34f) }
            Sfx.GRAB -> { hit(e.x, e.y, 90f, ICE); smoke(e.x, e.y, 3, 2f, 34f) }
            else -> {}
        }
    }

    /** Things that pour out of a fighter for as long as a move lasts. */
    fun trail(f: Fighter) {
        val m = f.move ?: return
        if (f.phase == 0 && m.rank == 2) repeat(2) { val a = rnd.nextFloat() * 6.28f; add(K.SPARK, f.x + cos(a) * 180, 150 + sin(a) * 180, -cos(a) * 9, -sin(a) * 9, 0f, 17f, 4f, GOLD) }
        if (f.phase != 1) return
        when (m.id) {
            "pyro" -> { repeat(4) { add(K.FLAME, f.x + r(44f) + f.face * 26, f.y + rnd.nextFloat() * 210, r(1.4f), 4f, 0f, 13f + rnd.nextFloat() * 8, 42f + rnd.nextFloat() * 34, if (rnd.nextFloat() < .35f) GOLD else HOT, r(14f)) }; light(f.x + f.face * 26, f.y + 130, 210f, HOT, 7f); smoke(f.x, f.y + 230, 1, 1.4f, 46f, 0xFF4A4148.toInt(), 4f) }
            "charge" -> { add(K.GLOW, f.x + f.face * 40, 150f + r(70f), -f.face * 6f, 0f, 0f, 12f, 90f, BLUE); smoke(f.x - f.face * 40, 8f, 1, 2f, 40f) }
            "surf" -> add(K.GLOW, f.x - f.face * 60, f.y + 100 + r(40f), 0f, 0f, 0f, 14f, 70f, 0xFF2FAE70.toInt())
            "swing" -> splash(f.x + f.face * 60 + r(70f), 170f, 4, 6f)
            "puff" -> if (f.countered) light(f.x, f.y + 150, 260f, HOT, 5f)
        }
    }

    fun step() {
        shake *= .86f; flash *= .9f
        for (b in bits) { b.t++; b.x += b.vx; b.y += b.vy; b.vy -= b.g
            when (b.k) { K.SPARK -> { b.vx *= .93f; b.vy *= .95f }; K.SMOKE -> { b.vx *= .93f; b.vy *= .97f }; K.PAPER -> b.x += sin(b.t * .09f + b.size) * 1.4f; K.DROP -> if (b.y < 0) b.t = b.life; else -> {} } }
        bits.removeAll { it.t >= it.life }
    }

    fun draw(c: Canvas, clock: Float) {
        for (b in bits) if (b.k == K.SMOKE) { val k = 1 - b.t / b.life; val s = b.size * (1.7f - k * .9f); glow.pic(c, "smoke", b.x, -b.y, s, s, b.col, k * minOf(1f, b.t / 4) * .42f, b.turn + b.t * .5f, false) }
        for (b in bits) { val k = 1 - b.t / b.life; val x = b.x; val y = -b.y
            when (b.k) {
                K.SPARK -> { val a = minOf(1f, k * 2.2f); glow.streak(c, x, y, -b.vx * 3.2f, b.vy * 3.2f, b.size * (.5f + k), b.col, a); glow.draw(c, x, y, b.size * 1.5f, b.size * 1.5f, PALE, a * .8f) }
                K.GLOW -> { val s = b.size * (.7f + .4f * (1 - k)); glow.draw(c, x, y, s, s, b.col, k * .9f) }
                K.RING -> { val q = b.size * 1.2f * (1 - k * k); glow.pic(c, "ring", x, y, q, q, b.col, k * .9f, b.turn) }
                K.DROP -> { val turn = (kotlin.math.atan2(-b.vy, b.vx) * 180 / PI).toFloat(); val fast = 1 + minOf(1.5f, kotlin.math.hypot(b.vx, b.vy) * .1f); c.save(); c.translate(x, y); c.rotate(turn); c.scale(fast, 1f); glow.pic(c, "drop", 0f, 0f, b.size, b.size, ICE, .62f, 0f, false); glow.draw(c, -b.size * .2f, -b.size * .3f, b.size * .6f, b.size * .5f, PALE, .9f); c.restore() }
                K.PAPER -> { val z = cos(b.t * .16f + b.size); c.save(); c.translate(x, y); c.rotate(b.t * 5 + b.size * 40); c.scale(1f, z); pen.rect(c, -b.size / 2, -b.size / 3, b.size / 2, b.size / 3, fade(mix(b.col, if (z > 0) PALE else INK, .28f * kotlin.math.abs(z)), minOf(1f, k * 4))); c.restore() }
                K.HIT -> { val q = b.size * (.75f + .45f * (1 - k)); val a = minOf(1f, k * 1.6f); glow.pic(c, "hit", x, y, q, q, b.col, a, b.turn); glow.pic(c, "flare", x, y, q * 1.5f, q * .8f, b.col, a * .8f) }
                K.FLAME -> { val s = b.size * (.7f + .5f * (1 - k)); glow.pic(c, "flame", x, y - s, s * .8f, s * 1.7f, b.col, minOf(1f, k * 2) * .62f, b.turn); glow.pic(c, "flame", x, y - s * .7f, s * .4f, s, 0xFFFFE6A8.toInt(), k * .7f, -b.turn) }
                K.SMOKE -> {}
            } }
    }

    /** Flying things and stage machinery that belong to the fight itself. */
    fun shot(c: Canvas, s: Shot, rig: Rig, dress: Int, clock: Float) {
        if (s.age <= s.delay && s.kind != ShotKind.BUCKET) return
        when (s.kind) {
            ShotKind.SPLASH -> { glow.draw(c, s.x, -s.y, 120f, 90f, 0xFF3F8FC8.toInt(), .5f); rig.prop(c, "water", s.x - s.dir * 16, -s.y, 138f + 8 * sin(clock * 17), (kotlin.math.atan2(-s.vy, kotlin.math.abs(s.vx)) * 40).coerceIn(-26f, 26f) * s.dir + 4 * sin(clock * 23), s.dir < 0); splash(s.x - s.dir * 40, s.y, 1, 3f) }
            ShotKind.WAVE -> { glow.draw(c, s.x, -34f, 190f, 120f, BLUE, .75f); c.save(); c.clipRect(s.x - 260, -190f, s.x + 260, 3f); for (i in 0..3) { val h = 104f - i * 20; val x = s.x - s.dir * i * 34; glow.pic(c, "ring", x, 0f, h * .36f, h * 1.15f, if (i == 0) PALE else 0xFF9DB0FF.toInt(), .95f - i * .2f) }; c.restore(); if (s.age % 2 == 0) smoke(s.x, 8f, 1, 2f, 42f); if (s.age % 2 == 0) burst(s.x, 8f, 1, 7f, ICE, 3f) }
            ShotKind.BEAM -> beam(c, s, rig, clock)
            ShotKind.BUCKET -> { val k = (1 - s.y / 1200).coerceIn(.3f, 1f); glow.dark(c, s.x, 0f, 170f * k, 26f * k, .9f); if (s.age > s.delay) { rig.bucket(c, s.x, -s.y - 340, 5f, dress, 0f); if (s.y < 420) splash(s.x + r(100f), s.y + 230, 4, 9f) } }
            ShotKind.ROCKET -> { glow.streak(c, s.x, -s.y, -s.vx * 9, s.vy * 9, 15f, HOT, 1f); glow.streak(c, s.x, -s.y, -s.vx * 5, s.vy * 5, 8f, 0xFFFFE6A8.toInt(), 1f); glow.draw(c, s.x, -s.y, 70f, 70f, HOT, .9f); glow.pic(c, "flare", s.x, -s.y, 90f, 50f, GOLD, .9f); if (s.age % 2 == 0) smoke(s.x - s.vx, s.y - s.vy, 1, .8f, 22f, 0xFF7A7480.toInt()) }
        }
    }

    private fun beam(c: Canvas, s: Shot, rig: Rig, clock: Float) {
        val open = minOf(1f, s.age / 6f) * minOf(1f, s.life / 6f); val far = s.x + s.dir * 1250
        glow.dark(c, s.x - s.dir * 172, 2f, 110f, 20f, .8f)
        for (i in 0..2) { val x = s.x - s.dir * 172; val y = -48f - i * 92 + 92 * (1 - open); rig.prop(c, "speaker", x, y, 118f + 2.4f * sin(clock * 42 + i) * open, 0f, s.dir < 0); glow.draw(c, x + s.dir * 14, y, 46f, 46f, BLUE, .5f * open) } // The stack he calls up.
        val x0 = s.x + s.dir * 14; val q = open * (1 + .06f * sin(clock * 50))
        for ((h, col, a) in listOf(Triple(190f, 0xFF2030E0.toInt(), .42f), Triple(104f, 0xFF4B66FF.toInt(), .42f), Triple(34f, 0xFFDCE6FF.toInt(), .62f))) glow.pour(c, x0 - s.dir * 60, far, -145f, h * q, col, a)
        glow.draw(c, x0, -145f, 110f * q, 190f * q, 0xFF6F88FF.toInt(), .7f)
        for (i in 0..8) { val t = (clock * 2.4f + i / 9f) % 1f; val x = x0 + s.dir * t * 1230; glow.pic(c, "ring", x, -145f, 46f, 172f * open, 0xFFC9D4FF.toInt(), .75f * (1 - t * .5f)) }
        for (i in 0..11) { val t = (clock * 3.1f + i * .37f) % 1f; val y = -145 + sin(i * 2.4f) * 96 * open; glow.streak(c, x0 + s.dir * t * 1230, y, -s.dir * 190f, 0f, 5f, PALE, .7f * open) }
        shake = maxOf(shake, 6f)
    }

    private companion object { val SCRAPS = intArrayOf(0xFFE0A21C.toInt(), 0xFF12703E.toInt(), 0xFFE9E4D8.toInt(), 0xFF1A3782.toInt(), 0xFFB31F2B.toInt(), 0xFF8FC9E8.toInt()) }
}
