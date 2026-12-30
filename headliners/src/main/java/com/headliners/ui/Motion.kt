package com.headliners.ui

import com.headliners.game.Act
import com.headliners.game.Fighter
import kotlin.math.abs

/** One stretch of recorded movement. [at] gives the frame for every tick, sixty a second: a frame is held for as long as nothing moves.
 *  @param cycle for a walk, how far one round of it carries him in fight units; otherwise how many ticks at the end repeat, or 1 for the whole clip */
class Clip(val name: String, val at: ShortArray, val cycle: Float, val frames: List<Frame>) {
    val size get() = at.size
    fun frame(t: Int) = frames[at[t.coerceIn(0, size - 1)].toInt()]
}

/** Everything one fighter can be seen doing. */
class Reel(private val clips: Map<String, Clip>) {
    operator fun get(name: String) = clips.getValue(name)
    val names get() = clips.keys
}

/** Follows one fighter and says which instant of which recording shows what he is doing. */
class Actor(private val reel: () -> Reel) {
    private var clip = ""
    private var tick = 0
    private var act = Act.STAND
    private var idle = 0
    private var gone = 0f
    /** Ticks left of straightening up out of a crouch. */
    private var rising = 0
    /** What he was doing until a moment ago, and how much of it still shows. */
    var before: Frame? = null; private set
    var fading = 0; private set

    fun reset() { clip = ""; tick = 0; act = Act.STAND; idle = 0; gone = 0f; rising = 0; before = null; fading = 0 }

    private fun looped(c: Clip, t: Int): Int { val back = if (c.cycle <= 1f) c.size else c.cycle.toInt(); return if (t < c.size) t else c.size - back + (t - c.size) % back }

    /** Lets the last picture go, also while a blow holds everything still. */
    fun settle() { if (fading > 0) fading--; if (fading == 0) before = null }

    /** Moves on by one tick. */
    fun follow(f: Fighter) {
        val r = reel(); val was = if (clip.isEmpty()) null else r[clip].frame(tick); val old = clip; val low = old == "crouch" || old == "blockLow" || old == "hurtLow" || old == "sweep"; val fresh = f.act != act
        fun show(name: String, t: Int) { clip = name; tick = t.coerceIn(0, r[name].size - 1) }
        when (f.act) {
            Act.STAND -> {
                if (fresh) { idle = 0; rising = if (low) 9 else if (old == "jump" || old.startsWith("air")) 5 else 0 }
                if (rising > 0) show("crouch", --rising) else show("idle", looped(r["idle"], idle++))
            }
            Act.WALK -> { val name = if (f.vx * f.face >= 0) "walk" else "back"; val c = r[name]; if (fresh) gone = 0f; gone = (gone + abs(f.vx)) % c.cycle; show(name, (gone / c.cycle * c.size).toInt()) }
            Act.CROUCH -> show("crouch", if (low && old != "crouch") 9 else if (old == "crouch") tick + 1 else f.t)
            Act.JUMP -> show("jump", ((17.5f - f.vy) / .86f).toInt())
            Act.DASH -> show(if (f.vx * f.face >= 0) "dash" else "hop", f.t)
            Act.BLOCK -> { val name = if (f.low) "blockLow" else "block"; show(name, if (old == name) tick + 1 else f.t) }
            Act.HURT -> { val name = if (f.low) "hurtLow" else "hurt"; show(name, f.t * r[name].size / maxOf(12, f.stun)) }
            // Tips over on the way up and comes down flat, however high he was sent.
            Act.FALL -> show("fall", maxOf(if (old == "fall" && f.t > 0) tick else 0, if (f.vy > 0) minOf(f.t, 14) else 14 + (13 * (1 - f.y / 130).coerceIn(0f, 1f)).toInt()))
            Act.DOWN -> show("down", f.t)
            Act.RISE -> show("rise", f.t)
            Act.HELD -> show("held", looped(r["held"], f.t))
            Act.WIN -> show("win", looped(r["win"], f.t))
            Act.LOSE -> show("lose", f.t)
            Act.ATTACK -> { val m = f.move; if (m != null) when { f.holding == null -> show(m.id, f.t); m.id == "hug" -> show("hugging", looped(r["hugging"], f.holdT)); else -> show("throw", f.holdT) } }
        }
        act = f.act
        settle()
        // One recording flows into the next where they were cut to meet; elsewhere the last picture trails behind for a blink.
        if (clip != old && was != null) { before = was; fading = 2 }
    }

    fun frame(): Frame = if (clip.isEmpty()) reel()["idle"].frame(0) else reel()[clip].frame(tick)
    /** The frames that come next if nothing gets in the way. */
    fun next(n: Int): Frame = reel()[clip].let { c -> c.frame(if (clip == "idle" || clip == "walk" || clip == "back") (tick + n) % c.size else tick + n) }
}
