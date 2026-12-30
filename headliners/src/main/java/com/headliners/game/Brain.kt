package com.headliners.game

import kotlin.math.abs
import kotlin.random.Random

/** The computer's hands. It only ever uses a pad, the same as a person. [level] runs 0 to 5. */
class Brain(val me: Int, val level: Int, seed: Int = 7) {
    private val rnd = Random(seed * 31 + me)
    private var think = 0
    private var guardFor = 0
    private var guardLow = false
    private var seen: Any? = null
    private val sharp = (.12f + level * .16f)

    private fun chance(p: Float) = rnd.nextFloat() < p

    fun step(g: Fight) {
        val p = g.f[me]; val v = g.other(p); val pad = p.pad
        if (g.stage != Stage.FIGHT) return pad.clear()
        val gap = abs(v.x - p.x); val fwd = p.face.toFloat()
        if (g.clash != null) { if (chance(.055f + level * .016f)) pad.press(Button.KI); return }
        if (g.zed) { // Powers up for as long as he is left alone, and answers a beam with a beam.
            pad.charging = p.move?.id == "power" && gap > 330f && v.act != Act.ATTACK
            if (p.free && gap > 260f && v.move?.shot == ShotKind.RAY && v.phase == 0 && v.t in 8..24 && chance(.015f + level * .012f)) { pad.x = fwd; pad.y = 0f; pad.press(Button.KI); think = 20; return }
        }

        // React once to each new threat.
        val shot = g.shots.firstOrNull { it.owner != me && (it.kind == ShotKind.BEAM || it.kind == ShotKind.RAY || abs(it.x - p.x) < 230f) }
        val threat: Any? = shot ?: v.move?.takeIf { v.act == Act.ATTACK && v.phase < 2 && gap < 300f && !it.counter }
        if (threat != null && threat !== seen && p.free) {
            seen = threat
            if (chance(sharp)) {
                val m = v.move
                if (shot?.kind == ShotKind.WAVE && chance(.6f)) { pad.y = 1f; pad.x = fwd; think = 12; return }
                if (m?.grab == true && chance(.5f)) { pad.y = 1f; pad.x = -fwd; think = 14; return }
                if (v.y > 60f && gap < 190f && chance(sharp * .7f)) { pad.x = 0f; pad.y = -1f; pad.press(Button.PUNCH); think = 16; return }
                guardFor = if (shot != null) 45 else 24
                guardLow = shot?.kind == ShotKind.WAVE || (m != null && m.guard == Guard.LOW && chance(sharp + .15f))
            }
        }
        if (threat == null) seen = null
        if (guardFor > 0) { guardFor--; pad.x = -fwd; pad.y = if (guardLow) -1f else 0f; return }

        // Carry a combo on when one lands.
        if (p.act == Act.ATTACK && p.landed && think <= 0) {
            think = 3
            if (chance(sharp + .1f)) {
                pad.y = 0f
                if (p.meter >= 100f && chance(.5f)) pad.press(Button.SUPER)
                else if (p.move?.chain != null && chance(.75f)) pad.press(Button.PUNCH)
                else { pad.x = if (chance(.6f)) fwd else 0f; pad.press(Button.SPECIAL) }
            }
            return
        }
        if (p.act == Act.JUMP && p.vy < 6f && gap < 200f && chance(.1f + level * .03f)) pad.press(if (chance(.5f)) Button.KICK else Button.PUNCH)
        if (--think > 0) return
        if (!p.free) return
        think = 8 + rnd.nextInt(26 - level * 4)
        pad.x = 0f; pad.y = 0f
        val eager = .42f + level * .1f
        if (v.act == Act.DOWN || v.act == Act.RISE) { pad.x = if (gap > 210) fwd else if (chance(.4f)) -fwd else 0f; return }
        if (p.meter >= 100f && gap in 120f..620f && chance(.15f + level * .08f)) { if (g.zed && chance(.5f)) pad.y = -1f; pad.press(Button.SUPER); return }
        if (g.zed && gap > 185f && chance(.34f)) {
            val r = rnd.nextFloat()
            when { r < .36f -> {}; r < .62f && gap > 330f -> pad.x = fwd; r < .84f && gap > 330f && p.golden == 0 -> { pad.y = -1f; pad.charging = true }; r < .94f -> pad.x = -fwd }
            pad.press(Button.KI); return
        }
        when {
            gap > 420f -> when {
                chance(.24f * eager * 2) && p.who != Who.FLAG -> pad.press(Button.SPECIAL)
                chance(.16f) -> { pad.x = fwd; pad.y = 1f }
                else -> { pad.x = if (chance(.86f)) fwd else -fwd; think += 10 }
            }
            gap > 185f -> when {
                chance(.26f * eager * 2) -> { pad.x = if (chance(.55f)) fwd else 0f; pad.press(Button.SPECIAL) }
                chance(.15f) -> { pad.x = fwd; pad.y = 1f; }
                chance(.14f) -> { pad.x = -fwd }
                else -> pad.x = fwd
            }
            else -> {
                if (!chance(eager)) { pad.x = if (chance(.5f)) -fwd else 0f; pad.y = if (chance(.3f)) -1f else 0f; return }
                val blocking = v.act == Act.BLOCK || v.pad.x * v.face < -.35f
                val r = rnd.nextFloat()
                when {
                    blocking && r < .3f -> pad.press(Button.GRAB)
                    r < .42f -> pad.press(Button.PUNCH)
                    r < .56f -> pad.press(Button.KICK)
                    r < .68f -> { pad.y = -1f; pad.press(Button.KICK) }
                    r < .76f -> { pad.x = fwd; pad.press(Button.KICK) }
                    r < .84f -> { pad.y = -1f; pad.press(Button.PUNCH) }
                    r < .9f -> pad.press(Button.GRAB)
                    else -> { pad.y = if (chance(.5f)) -1f else 0f; pad.press(Button.SPECIAL) }
                }
                think = 9 + rnd.nextInt(18 - level * 2)
            }
        }
    }
}
