package com.headliners.ui

import com.headliners.game.Act
import com.headliners.game.Fighter
import com.headliners.game.Who
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

/** Where a body's hips, hands and feet are. Forward is +x and up is +y; hands are measured from the chest, feet from the ground.
 *  hipX hipY lean nod | near hand | far hand | near foot | far foot | foot angles | spin */
class Pose(vararg val v: Float) {
    fun copy() = Pose(*v)
    fun towards(o: Pose, k: Float) { for (i in v.indices) v[i] += (o.v[i] - v[i]) * k }

    companion object {
        /** How far apart two poses look: the furthest any part of the body has to travel, in fight units. The sixteenth number is how far the jacket is puffed up. */
        fun gap(a: FloatArray, b: FloatArray): Float {
            fun far(i: Int, extra: Boolean): Float { var x = a[i] - b[i]; var y = a[i + 1] - b[i + 1]; if (extra) { x += a[0] - b[0] + (a[2] - b[2]) * 1.4f; y += a[1] - b[1] }; return hypot(x, y) }
            return maxOf(maxOf(far(0, false), far(4, true), far(6, true)), maxOf(far(8, false), far(10, false)),
                maxOf(abs(a[2] - b[2]) * 1.5f, abs(a[3] - b[3]) * .7f, abs(a[14] - b[14]) * 1.8f), maxOf(abs(a[12] - b[12]) * .35f, abs(a[13] - b[13]) * .35f, if (a.size > 15 && b.size > 15) abs(a[15] - b[15]) * 30f else 0f))
        }
    }
}

private fun p(hx: Float, hy: Float, lean: Float, nod: Float, ax: Float, ay: Float, bx: Float, by: Float, nx: Float, ny: Float, fx: Float, fy: Float, na: Float = 0f, fa: Float = 0f, spin: Float = 0f) =
    Pose(hx, hy, lean, nod, ax, ay, bx, by, nx, ny, fx, fy, na, fa, spin)

object Poses {
    val guard = mapOf(
        Who.FLAG to p(0f, 122f, 7f, 0f, 36f, -2f, 66f, -2f, -44f, 0f, 38f, 0f, 0f, 0f),
        Who.BASS to p(0f, 118f, 5f, 0f, 44f, -26f, 70f, -14f, -52f, 0f, 46f, 0f),
        Who.RED to p(0f, 118f, 12f, -4f, -26f, -58f, 62f, 4f, -48f, 0f, 42f, 0f, 14f, 0f),
    )
    val crouch = p(-6f, 68f, 20f, -10f, 38f, -4f, 58f, -2f, -48f, 0f, 38f, 0f, 24f, 0f)
    private val rise = p(0f, 132f, 4f, 0f, 30f, -20f, 50f, -6f, -22f, 34f, 22f, 52f, 34f, 20f)
    private val drop = p(0f, 130f, 6f, 6f, -20f, 40f, 60f, 24f, -30f, 24f, 24f, 14f, 30f, 10f)
    private val block = p(-12f, 116f, -8f, 10f, 34f, 22f, 44f, 14f, -56f, 0f, 30f, 0f)
    private val blockLow = p(-12f, 66f, 6f, 4f, 36f, 14f, 46f, 8f, -52f, 0f, 32f, 0f, 24f, 0f)
    private val hurt = p(-14f, 118f, -24f, -22f, -30f, -36f, 32f, -48f, -46f, 0f, 40f, 0f)
    private val hurtLow = p(-14f, 70f, -10f, -20f, 6f, -46f, 44f, -30f, -48f, 0f, 36f, 0f, 20f, 0f)
    private val fall = p(0f, 90f, -14f, -18f, 40f, 58f, 66f, 40f, 40f, -28f, 70f, -14f, -20f, -20f, -66f)
    private val flat = p(0f, 24f, 0f, -8f, -44f, 66f, 40f, 72f, -6f, -106f, 26f, -100f, -10f, -10f, -90f)
    private val dashF = p(14f, 104f, 26f, -12f, -40f, -34f, 50f, -20f, -78f, 10f, 48f, 0f, 44f, 0f)
    private val dashB = p(-14f, 106f, -10f, 6f, 30f, -10f, 52f, -6f, -48f, 0f, 58f, 12f, 0f, -24f)
    private val held = p(0f, 128f, 6f, -14f, 34f, -10f, 38f, 0f, -10f, 10f, 14f, 22f, 40f, 40f)
    val win = mapOf(
        Who.FLAG to p(0f, 130f, -4f, -8f, 6f, 98f, -26f, -72f, -26f, 0f, 24f, 0f),
        Who.BASS to p(0f, 128f, -4f, -6f, 58f, 78f, -58f, 78f, -34f, 0f, 34f, 0f),
        Who.RED to p(0f, 130f, 0f, 4f, 14f, -88f, 44f, 6f, -20f, 0f, 24f, 0f),
    )
    private val lose = p(-4f, 112f, 30f, 34f, 20f, -88f, 34f, -84f, -30f, 0f, 28f, 0f)

    /** Every attack is a wind-up and a strike; the drawing eases from one to the next. */
    private val blows: Map<String, Pair<Pose, Pose>> = mapOf(
        "jab" to (p(4f, 120f, 8f, 0f, 34f, 0f, 30f, 4f, -44f, 0f, 40f, 0f) to p(16f, 116f, 16f, -6f, 28f, -8f, 122f, 10f, -46f, 0f, 52f, 0f, 14f)),
        "cross" to (p(0f, 118f, 0f, 0f, 2f, -6f, 50f, 2f, -44f, 0f, 46f, 0f) to p(24f, 112f, 24f, -10f, 128f, 14f, 24f, -10f, -46f, 0f, 58f, 0f, 38f)),
        "hook" to (p(-4f, 112f, -10f, 0f, -52f, 4f, 48f, -6f, -48f, 0f, 48f, 0f) to p(28f, 110f, 26f, -6f, 118f, 34f, 0f, -34f, -44f, 0f, 62f, 0f, 46f)),
        "kick" to (p(-4f, 124f, -8f, 4f, 30f, -8f, 42f, 0f, -8f, 62f, 26f, 0f, 30f) to p(6f, 130f, -30f, 22f, -36f, -30f, 34f, -8f, 142f, 196f, 16f, 0f, -62f, 0f)),
        "axe" to (p(4f, 132f, -14f, 6f, -20f, -20f, 44f, 10f, 66f, 250f, 8f, 0f, -80f, 0f) to p(18f, 122f, 14f, -4f, -46f, -8f, 30f, -30f, 142f, 100f, 14f, 0f, 14f, 0f)),
        "upper" to (p(6f, 72f, 26f, -10f, 6f, -66f, 46f, 0f, -46f, 0f, 42f, 0f, 24f) to p(18f, 138f, -8f, -16f, 58f, 96f, 6f, -34f, -34f, 0f, 38f, 0f, 48f)),
        "sweep" to (p(-8f, 62f, 6f, 0f, -20f, -50f, 40f, -10f, -40f, 6f, 34f, 0f, 20f) to p(-14f, 58f, -26f, 18f, -50f, -62f, 38f, -4f, 128f, 12f, 8f, 0f, -20f)),
        "airpunch" to (p(0f, 130f, 10f, 0f, -30f, 40f, 40f, 0f, -30f, 40f, 24f, 60f, 40f, 20f) to p(0f, 130f, 34f, -20f, 96f, -58f, 10f, -10f, -46f, 52f, 6f, 62f, 60f, 40f)),
        "airkick" to (p(0f, 130f, 0f, 0f, 20f, 0f, 40f, 0f, 0f, 60f, 24f, 60f, 20f, 20f) to p(0f, 130f, -22f, 10f, -46f, 8f, 30f, -20f, 118f, 72f, 14f, 74f, -30f, 40f)),
        "grab" to (p(4f, 118f, 10f, 0f, 24f, 14f, 40f, 14f, -44f, 0f, 42f, 0f) to p(20f, 114f, 20f, -6f, 88f, 8f, 100f, 14f, -44f, 0f, 54f, 0f, 20f)),
        "whip" to (p(-10f, 116f, -18f, 4f, -66f, 58f, 52f, 0f, -50f, 0f, 40f, 0f) to p(26f, 108f, 24f, -8f, 122f, 4f, -34f, -30f, -48f, 0f, 62f, 0f, 40f)),
        "surf" to (p(-4f, 84f, 24f, -10f, -20f, -50f, 30f, -40f, -46f, 0f, 38f, 0f, 24f) to p(0f, 110f, 6f, -34f, 30f, 112f, 12f, 116f, -12f, -22f, 10f, -14f, 60f, 50f, 78f)),
        "pyro" to (p(0f, 78f, 24f, -10f, 0f, -64f, 44f, 0f, -40f, 0f, 38f, 0f, 20f) to p(6f, 140f, -6f, -18f, 40f, 118f, -26f, -40f, -30f, 24f, 34f, 78f, 50f, 24f)),
        "finale" to (p(0f, 116f, 0f, 0f, 10f, -40f, 20f, -40f, -44f, 0f, 40f, 0f) to p(0f, 130f, -10f, -22f, 40f, 106f, -44f, 98f, -40f, 0f, 38f, 0f)),
        "drop" to (p(0f, 134f, -10f, -10f, 26f, 104f, 40f, 104f, -44f, 0f, 40f, 0f, 20f) to p(12f, 76f, 44f, -20f, 62f, -92f, 78f, -88f, -56f, 0f, 48f, 0f, 24f)),
        "charge" to (p(-10f, 96f, 14f, -6f, -10f, -30f, 34f, -20f, -56f, 0f, 30f, 0f, 20f) to p(20f, 96f, 40f, -20f, 24f, -24f, 40f, -4f, -84f, 12f, 50f, 0f, 50f, 0f)),
        "hug" to (p(0f, 120f, -6f, -4f, 40f, 60f, -10f, 64f, -48f, 0f, 46f, 0f) to p(20f, 116f, 12f, -8f, 88f, 10f, 92f, -14f, -46f, 0f, 54f, 0f, 14f)),
        "wall" to (p(-4f, 114f, -10f, 0f, -20f, 40f, 30f, 30f, -52f, 0f, 44f, 0f) to p(0f, 116f, 10f, -14f, 98f, 24f, 96f, -8f, -54f, 0f, 50f, 0f, 14f)),
        "toss" to (p(-10f, 112f, -20f, 4f, -74f, -34f, 50f, 0f, -50f, 0f, 36f, 0f) to p(24f, 112f, 22f, -6f, 104f, 28f, -30f, -20f, -46f, 0f, 60f, 0f, 36f)),
        "swing" to (p(-8f, 108f, -14f, 0f, -80f, 10f, 40f, 0f, -50f, 0f, 40f, 0f) to p(14f, 106f, 14f, -6f, 100f, 0f, -40f, 10f, -46f, 0f, 52f, 0f, 24f)),
        "puff" to (p(0f, 112f, 2f, 4f, 20f, -30f, 30f, -30f, -46f, 0f, 44f, 0f) to p(0f, 112f, -4f, 0f, 58f, 30f, -58f, 26f, -52f, 0f, 50f, 0f)),
        "ice" to (p(0f, 112f, 4f, -6f, 20f, -40f, 40f, -30f, -46f, 0f, 42f, 0f) to p(0f, 128f, -8f, -24f, 54f, 92f, -30f, -30f, -40f, 0f, 38f, 0f)),
    )

    private val scratch = p(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)

    /** The pose a fighter is heading for, and how fast to get there. */
    fun target(f: Fighter, clock: Float): Pair<Pose, Float> {
        val g = guard.getValue(f.who); val o = scratch; g.v.copyInto(o.v)
        val m = f.move
        when (f.act) {
            Act.STAND -> { val b = sin(clock * 5.2f + f.index * 1.7f); o.v[1] += b * 3f; o.v[5] += b * 3f; o.v[7] += b * 2f - 1f; o.v[2] += b; return o to .28f }
            Act.WALK -> {
                val dir = if (f.vx * f.face >= 0) 1f else -1f; val a = f.t * .034f * f.who.walk * dir
                fun foot(i: Int, ph: Float, at: Float) { val s = sin(a + ph); val l = sin(a + ph + PI.toFloat() / 2); o.v[i] = at - s * -34f; o.v[i + 1] = maxOf(0f, l) * 20f; o.v[if (i == 8) 12 else 13] = maxOf(0f, -s * dir) * 22f }
                foot(8, 0f, -10f); foot(10, PI.toFloat(), 10f)
                o.v[1] += sin(a * 2) * 3f; o.v[2] += dir * 4f
                return o to .45f
            }
            Act.CROUCH -> { if (f.who == Who.RED) { crouch.v.copyInto(o.v); o.v[4] = -34f; o.v[5] = -34f; return o to .4f }; return crouch to .4f }
            Act.JUMP -> return (if (f.vy > 0) rise else drop) to .3f
            Act.DASH -> return (if (f.vx * f.face >= 0) dashF else dashB) to .45f
            Act.BLOCK -> return (if (f.low) blockLow else block) to .6f
            Act.HURT -> return (if (f.low) hurtLow else hurt) to .55f
            Act.FALL -> return fall to .35f
            Act.DOWN -> return flat to .4f
            Act.RISE -> return crouch to .2f
            Act.HELD -> return held to .5f
            Act.WIN -> { win.getValue(f.who).v.copyInto(o.v); val b = sin(clock * 7f); o.v[1] += b * 3f; if (f.who != Who.RED) { o.v[5] += b * 7f; if (f.who == Who.BASS) o.v[7] -= b * 7f }; return o to .16f }
            Act.LOSE -> return lose to .1f
            Act.ATTACK -> if (m != null) {
                if (f.holding != null) {
                    if (m.id == "hug") { blows.getValue("hug").second.v.copyInto(o.v); o.v[4] = 62f; o.v[6] = 66f; o.v[5] = 14f + sin(f.holdT * .45f) * 5f; o.v[2] = 2f + sin(f.holdT * .45f) * 9f; return o to .5f }
                    blows.getValue("grab").second.v.copyInto(o.v); val k = minOf(1f, f.holdT / 18f); o.v[2] = 20f - k * 32f; o.v[4] = 70f; o.v[6] = 74f; o.v[5] = k * 52f; o.v[7] = k * 56f; return o to .4f
                }
                val (wind, hit) = blows.getValue(m.id)
                if (f.phase == 0) return (if (f.t >= m.startup - 2) hit else wind) to maxOf(.42f, minOf(.85f, 3.2f / m.startup))
                if (f.phase == 1) {
                    if (m.id == "swing") { hit.v.copyInto(o.v); val s = sin((f.t - m.startup) / 24f * 6 * PI.toFloat() + 1.2f); o.v[4] = 100f * s; o.v[5] = 12f; o.v[2] = 14f * s; return o to .75f }
                    if (m.id == "puff" && f.countered) { hit.v.copyInto(o.v); o.v[1] = 122f; o.v[5] = 54f; o.v[7] = 54f; return o to .8f }
                    return hit to .7f
                }
                val k = (f.t - m.startup - m.active).toFloat() / m.recovery
                return if (k < .35f) hit to .3f else (if (f.y > 0) drop else if (m.id == "sweep") crouch else g) to .24f
            }
        }
        return o to .3f
    }
}
