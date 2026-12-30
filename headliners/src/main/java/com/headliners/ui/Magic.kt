package com.headliners.ui

import android.graphics.Canvas
import android.graphics.Paint
import com.headliners.game.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val GOLD = 0xFFFFC23D.toInt()
private const val HOT = 0xFFFF6A2B.toInt()
private const val ICE = 0xFF8FDCFF.toInt()
private const val PALE = 0xFFFFFFFF.toInt()

/** Sparks, rings, water, fire and flying words. Works in fight units with y going up. */
class Magic(private val pen: Pen, private val glow: Glow) {
    private enum class K { SPARK, GLOW, RING, DROP, DUST, PAPER, STAR }
    private class Bit(val k: K, var x: Float, var y: Float, var vx: Float, var vy: Float, val g: Float, val life: Float, val size: Float, val col: Int) { var t = 0f }
    private val bits = ArrayList<Bit>()
    private val rnd = Random(3)
    var shake = 0f
    var flash = 0f
    private fun r(a: Float) = (rnd.nextFloat() - .5f) * 2 * a

    fun clear() { bits.clear(); shake = 0f; flash = 0f }
    private fun add(b: Bit) { if (bits.size < 260) bits += b }

    private fun burst(x: Float, y: Float, n: Int, speed: Float, col: Int, size: Float, g: Float = .3f) = repeat(n) { val a = rnd.nextFloat() * 2 * PI.toFloat(); val v = speed * (.35f + rnd.nextFloat()); add(Bit(K.SPARK, x, y, cos(a) * v, sin(a) * v, g, 12f + rnd.nextFloat() * 12, size, col)) }
    private fun glow(x: Float, y: Float, size: Float, col: Int, life: Float = 10f) = add(Bit(K.GLOW, x, y, 0f, 0f, 0f, life, size, col))
    private fun ring(x: Float, y: Float, size: Float, col: Int, life: Float = 16f) = add(Bit(K.RING, x, y, 0f, 0f, 0f, life, size, col))
    private fun star(x: Float, y: Float, size: Float, col: Int) = add(Bit(K.STAR, x, y, 0f, 0f, 0f, 9f, size, col))
    private fun dust(x: Float, n: Int, v: Float) = repeat(n) { add(Bit(K.DUST, x + r(24f), 6f, r(v), rnd.nextFloat() * 2.4f, 0f, 20f + rnd.nextFloat() * 12, 12f + rnd.nextFloat() * 14, 0xFFD8D3E2.toInt())) }
    private fun splash(x: Float, y: Float, n: Int, v: Float) = repeat(n) { add(Bit(K.DROP, x + r(16f), y + r(16f), r(v), rnd.nextFloat() * v * 1.3f, .55f, 30f, 4f + rnd.nextFloat() * 7, ICE)) }
    fun paper(x: Float, y: Float) = add(Bit(K.PAPER, x, y, r(2f), -1.5f - rnd.nextFloat() * 2, 0f, 170f, 8f + rnd.nextFloat() * 6, (CLOTH + intArrayOf(0xFFD3222F.toInt(), ICE))[rnd.nextInt(6)]))

    fun on(e: Event) {
        when (e.sfx) {
            Sfx.JAB -> { star(e.x, e.y, 62f, PALE); burst(e.x, e.y, 9, 9f, GOLD, 5f); glow(e.x, e.y, 90f, GOLD); shake = maxOf(shake, 3f) }
            Sfx.HEAVY -> { star(e.x, e.y, 112f, PALE); burst(e.x, e.y, 20, 15f, HOT, 7f); burst(e.x, e.y, 10, 10f, PALE, 5f); glow(e.x, e.y, 210f, HOT, 14f); ring(e.x, e.y, 130f, PALE); shake = maxOf(shake, 9f) }
            Sfx.BLOCK -> { ring(e.x, e.y, 74f, ICE, 12f); burst(e.x, e.y, 7, 8f, ICE, 4f); glow(e.x, e.y, 90f, ICE) }
            Sfx.COUNTER -> { ring(e.x, e.y, 260f, PALE, 22f); ring(e.x, e.y, 170f, HOT, 18f); glow(e.x, e.y, 330f, HOT, 18f); shake = 10f }
            Sfx.LAND, Sfx.JUMP -> dust(e.x, 5, 2.6f)
            Sfx.THUD -> { dust(e.x, 14, 5.5f); shake = maxOf(shake, 7f) }
            Sfx.SPLASH -> { splash(e.x, e.y, (14 + e.power * 22).toInt(), 6f + e.power * 4); glow(e.x, e.y, 120f + e.power * 60, ICE) }
            Sfx.BOOM -> { if (e.power > .8f) { dust(e.x, 12, 7f); ring(e.x, 10f, 200f, PALE, 18f); shake = 13f } else { val col = listOf(GOLD, 0xFF4BD98A.toInt(), 0xFF6B9BFF.toInt(), HOT)[rnd.nextInt(4)]; burst(e.x, e.y, 26, 15f, col, 6f, .18f); burst(e.x, e.y, 8, 7f, PALE, 5f); glow(e.x, e.y, 260f, col, 16f); shake = maxOf(shake, 8f) } }
            Sfx.SUPER -> { ring(e.x, 170f, 420f, GOLD, 30f); ring(e.x, 170f, 280f, PALE, 24f); glow(e.x, 170f, 460f, GOLD, 30f) }
            Sfx.KO -> { flash = .55f; shake = 20f; ring(e.x, e.y, 520f, PALE, 34f); burst(e.x, e.y, 36, 20f, GOLD, 8f) }
            Sfx.GRAB -> star(e.x, e.y, 70f, ICE)
            else -> {}
        }
    }

    /** Things that pour out of a fighter for as long as a move lasts. */
    fun trail(f: Fighter) {
        val m = f.move ?: return
        if (f.phase == 0 && m.rank == 2) { val a = rnd.nextFloat() * 6.28f; add(Bit(K.SPARK, f.x + cos(a) * 170, 150 + sin(a) * 170, -cos(a) * 9, -sin(a) * 9, 0f, 16f, 5f, GOLD)) }
        if (f.phase != 1) return
        when (m.id) {
            "pyro" -> repeat(3) { val c = if (rnd.nextFloat() < .4f) GOLD else HOT; add(Bit(K.GLOW, f.x + r(46f) + f.face * 26, f.y + rnd.nextFloat() * 240, r(2f), 3f, 0f, 15f, 70f, c)) }
            "charge" -> { add(Bit(K.GLOW, f.x + f.face * 40, 150f + r(70f), -f.face * 6f, 0f, 0f, 12f, 80f, 0xFF7A8BFF.toInt())); dust(f.x - f.face * 40, 1, 2f) }
            "surf" -> add(Bit(K.GLOW, f.x - f.face * 60, f.y + 100 + r(40f), 0f, 0f, 0f, 14f, 60f, 0xFF4BD98A.toInt()))
            "swing" -> splash(f.x + f.face * 60 + r(70f), 170f, 2, 6f)
            "puff" -> if (f.countered) glow(f.x, f.y + 150, 230f, HOT, 5f)
        }
    }

    fun step() {
        shake *= .86f; flash *= .9f
        for (b in bits) { b.t++; b.x += b.vx; b.y += b.vy; b.vy -= b.g
            when (b.k) { K.SPARK -> { b.vx *= .93f; b.vy *= .95f }; K.DUST -> { b.vx *= .92f; b.vy *= .95f }; K.PAPER -> b.x += sin(b.t * .09f + b.size) * 1.4f; K.DROP -> if (b.y < 0) b.t = b.life; else -> {} } }
        bits.removeAll { it.t >= it.life }
    }

    fun draw(c: Canvas, clock: Float) {
        for (b in bits) { val k = 1 - b.t / b.life; val x = b.x; val y = -b.y
            when (b.k) {
                K.SPARK -> { pen.stroke(c, x, y, x - b.vx * 1.9f, y + b.vy * 1.9f, fade(b.col, minOf(1f, k * 2)), b.size * k + 1) }
                K.GLOW -> glow.draw(c, x, y, b.size * (.6f + .4f * (1 - k)), b.size * (.6f + .4f * (1 - k)), b.col, k * .85f)
                K.RING -> { val q = 1 - k * k; pen.line.color = fade(b.col, k * .9f); pen.line.strokeWidth = 2 + 13 * k; c.drawCircle(x, y, b.size * q, pen.line) }
                K.DROP -> { pen.stroke(c, x, y, x - b.vx, y + b.vy, fade(b.col, .85f), b.size); pen.dot(c, x - b.size * .2f, y - b.size * .2f, b.size * .22f, PALE) }
                K.DUST -> pen.dot(c, x, y, b.size * (1.3f - k * .5f), fade(b.col, k * .34f))
                K.PAPER -> { c.save(); c.translate(x, y); c.rotate(b.t * 5 + b.size * 40); c.scale(1f, cos(b.t * .16f + b.size)); pen.rect(c, -b.size / 2, -b.size / 2, b.size / 2, b.size / 2, fade(b.col, minOf(1f, k * 4))); c.restore() }
                K.STAR -> { c.save(); c.translate(x, y); c.rotate(b.size * 7 % 360); c.scale(b.size / 50 * (.7f + .5f * (1 - k)), b.size / 50 * (.7f + .5f * (1 - k))); pen.both(c, spiky, fade(b.col, minOf(1f, k * 3)), 7f, fade(HOT, minOf(1f, k * 3))); c.restore() }
            } }
    }

    private val spiky = android.graphics.Path().apply { for (i in 0 until 18) { val a = i * PI.toFloat() / 9; val q = if (i % 2 == 0) (if (i % 4 == 0) 50f else 38f) else 17f; if (i == 0) moveTo(cos(a) * q, sin(a) * q) else lineTo(cos(a) * q, sin(a) * q) }; close() }

    /** Flying things and stage machinery that belong to the fight itself. */
    fun shot(c: Canvas, s: Shot, rig: Rig, col: Int, clock: Float) {
        if (s.age <= s.delay && s.kind != ShotKind.BUCKET) return
        when (s.kind) {
            ShotKind.SPLASH -> { glow.draw(c, s.x, -s.y, 90f, 90f, ICE, .6f); for (i in 5 downTo 0) { val x = s.x - s.vx * i * .9f; val y = -s.y + s.vy * i * .9f + sin(clock * 20 + i) * 4; pen.dot(c, x, y, 34f - i * 4.6f, 0xFF2D7FB8.toInt()) }
                for (i in 4 downTo 0) { val x = s.x - s.vx * i * .9f; val y = -s.y + s.vy * i * .9f + sin(clock * 20 + i) * 4; pen.dot(c, x, y, 28f - i * 4.6f, ICE) }; pen.oval(c, s.x + s.dir * 6, -s.y - 10, 11f, 6f, PALE); splash(s.x, s.y, 1, 3f) }
            ShotKind.WAVE -> { glow.draw(c, s.x, -30f, 150f, 90f, 0xFF7A8BFF.toInt(), .8f); for (i in 0..3) { val h = 74f - i * 15; val x = s.x - s.dir * i * 32; pen.line.color = fade(if (i == 0) PALE else 0xFF9DB0FF.toInt(), 1 - i * .22f); pen.line.strokeWidth = 12f - i * 2; c.drawArc(x - 30, -h, x + 30, h, if (s.dir > 0) -88f else 92f, 86f, false, pen.line) }; if (s.age % 3 == 0) dust(s.x, 1, 2f) }
            ShotKind.BEAM -> beam(c, s, clock)
            ShotKind.BUCKET -> { pen.oval(c, s.x, 0f, 120f * (1 - s.y / 1200).coerceIn(.3f, 1f), 16f, fade(INK, .5f)); if (s.age > s.delay) { rig.bucket(c, s.x, -s.y - 340, 5.4f, col, 0f); if (s.y < 420) splash(s.x + r(90f), s.y + 230, 2, 8f) } }
            ShotKind.ROCKET -> { for (i in 0..5) glow.draw(c, s.x - s.vx * i, -s.y + s.vy * i * .8f, 44f - i * 6, 44f - i * 6, if (i < 2) GOLD else HOT, .9f - i * .14f); pen.stroke(c, s.x, -s.y, s.x - s.vx * 2, -s.y + s.vy * 2, GOLD, 9f); pen.dot(c, s.x, -s.y, 7f, PALE) }
        }
    }

    private fun beam(c: Canvas, s: Shot, clock: Float) {
        val open = minOf(1f, s.age / 6f) * minOf(1f, s.life / 6f); val far = s.x + s.dir * 1250
        for (i in 0..2) { val x = s.x - s.dir * 172; val y = -96f - i * 92 + 92 * (1 - open) // The stack he calls up.
            pen.rect(c, x - 47, y - 4, x + 47, y + 96, INK); pen.rect(c, x - 41, y + 2, x + 41, y + 90, 0xFF2A2E44.toInt()); val k = 27f + 5 * sin(clock * 42 + i); pen.dot(c, x, y + 46, k + 5, 0xFF555C7E.toInt()); pen.dot(c, x, y + 46, k, 0xFF11131C.toInt()); pen.dot(c, x, y + 46, 9f, 0xFF9DB0FF.toInt()) }
        val x0 = s.x + s.dir * 14; val l = minOf(x0, far); val rr = maxOf(x0, far)
        for ((h, col, a) in listOf(Triple(118f, 0xFF4B5BFF.toInt(), .35f), Triple(84f, 0xFF8FA4FF.toInt(), .55f), Triple(44f, PALE, .85f))) pen.rect(c, l, -145 - h * open, rr, -145 + h * open, fade(col, a))
        for (i in 0..8) { val t = (clock * 2.4f + i / 9f) % 1f; val x = x0 + s.dir * t * 1230; pen.line.color = fade(PALE, .8f * (1 - t * .5f)); pen.line.strokeWidth = 8f; c.drawOval(x - 24, -145 - 122 * open, x + 24, -145 + 122 * open, pen.line) }
        shake = maxOf(shake, 6f)
    }
}
