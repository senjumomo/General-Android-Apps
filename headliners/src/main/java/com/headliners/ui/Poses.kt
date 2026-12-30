package com.headliners.ui

import com.headliners.game.Act
import com.headliners.game.Fighter
import com.headliners.game.Who
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** Where a body's hips, hands and feet are. Forward is +x and up is +y; hands are measured from the chest, feet from the ground.
 *  hipX hipY lean nod | near hand | far hand | near foot | far foot | foot angles | spin | jacket puffed up | chest turn
 *  Legs are straight with the hips at about 150. The chest turns from 0, side on with the far shoulder leading, to past 90, near shoulder leading. */
class Pose(vararg val v: Float) {
    fun copy() = Pose(*v)
    fun towards(o: Pose, k: Float) { for (i in v.indices) if (i != PUFF) v[i] += (o.v[i] - v[i]) * k }

    companion object {
        const val SIZE = 17
        const val PUFF = 15
        const val TURN = 16
        /** How far apart two poses look: the furthest any part of the body has to travel, in fight units. */
        fun gap(a: FloatArray, b: FloatArray): Float {
            fun far(i: Int, extra: Boolean): Float { var x = a[i] - b[i]; var y = a[i + 1] - b[i + 1]; if (extra) { x += a[0] - b[0] + (a[2] - b[2]) * 1.4f; y += a[1] - b[1] }; return hypot(x, y) }
            return maxOf(maxOf(far(0, false), far(4, true), far(6, true)), maxOf(far(8, false), far(10, false), abs(a[TURN] - b[TURN]) * .55f),
                maxOf(abs(a[2] - b[2]) * 1.5f, abs(a[3] - b[3]) * .3f, abs(a[14] - b[14]) * 1.8f), maxOf(abs(a[12] - b[12]) * .35f, abs(a[13] - b[13]) * .35f, abs(a[PUFF] - b[PUFF]) * 30f))
        }
    }
}

/** A foot tipped on its toes or heel stands that much higher. */
private fun tip(a: Float) = if (a > 0) 28f * sin(a * PI.toFloat() / 180) else -13f * sin(a * PI.toFloat() / 180)

private fun p(hx: Float, hy: Float, lean: Float, nod: Float, ax: Float, ay: Float, bx: Float, by: Float, nx: Float, ny: Float, fx: Float, fy: Float, na: Float = 0f, fa: Float = 0f, spin: Float = 0f, turn: Float = 40f) =
    Pose(hx, hy, lean, nod, ax, ay, bx, by, nx, if (ny < 0f) ny else maxOf(ny, tip(na)), fx, if (fy < 0f) fy else maxOf(fy, tip(fa)), na, fa, spin, 0f, turn)

/** Every attack is a wind-up and a strike, and big ones carry on past it; the drawing eases from one to the next. */
private class Blow(val wind: Pose, val hit: Pose, val after: Pose = hit)

/** How one fighter carries himself. */
private class Style(
    val guard: Pose, val crouch: Pose, val rise: Pose, val drop: Pose, val block: Pose, val blockLow: Pose, val hurt: Pose, val hurtLow: Pose,
    val dashF: Pose, val dashB: Pose, val win: Pose, val blows: Map<String, Blow>,
    /** Walking: how far each foot swings, how high it lifts, and how far apart the feet stay. */
    val stride: Float, val lift: Float, val apart: Float,
)

object Poses {
    /** Kickboxer: tall, side on, hands by the chin, up on his toes. Knees, shins and high kicks. */
    private val flag = Style(
        guard = p(0f, 152f, 1f, 0f, 34f, 4f, 60f, 20f, -30f, 0f, 28f, 0f, 15f, 0f, turn = 24f),
        crouch = p(-4f, 88f, 10f, -6f, 30f, 14f, 58f, 16f, -46f, 0f, 38f, 0f, 34f, 0f, turn = 28f),
        rise = p(0f, 148f, 2f, 0f, 26f, 14f, 52f, 18f, -20f, 40f, 26f, 74f, 40f, 24f, turn = 30f),
        drop = p(0f, 146f, 4f, 6f, -14f, 34f, 62f, 34f, -34f, 30f, 28f, 22f, 40f, 24f, turn = 30f),
        block = p(-12f, 150f, -5f, 6f, 40f, 24f, 46f, 34f, -18f, 0f, 34f, 66f, 0f, 22f, turn = 44f),
        blockLow = p(-10f, 88f, 2f, 4f, 30f, 22f, 44f, 6f, -46f, 0f, 34f, 0f, 34f, 0f, turn = 44f),
        hurt = p(-16f, 142f, -20f, -22f, -14f, -22f, 40f, -16f, -48f, 0f, 30f, 0f, 0f, -14f, turn = 62f),
        hurtLow = p(-16f, 86f, -12f, -18f, 6f, -20f, 48f, -10f, -46f, 0f, 36f, 0f, 24f, 0f, turn = 56f),
        dashF = p(16f, 134f, 20f, -10f, 10f, 10f, 54f, 10f, -72f, 14f, 54f, 0f, 52f, 0f, turn = 30f),
        dashB = p(-16f, 142f, -8f, 4f, 24f, 18f, 56f, 20f, -44f, 0f, 48f, 16f, 26f, 10f, turn = 24f),
        win = p(0f, 150f, -4f, -8f, 6f, 100f, -8f, -74f, -24f, 0f, 24f, 0f, turn = 48f),
        stride = 21f, lift = 9f, apart = 28f,
        blows = mapOf(
            "jab" to Blow(p(2f, 150f, 2f, 0f, 32f, 6f, 40f, 10f, -32f, 0f, 32f, 0f, 18f, 0f, turn = 34f), p(16f, 147f, 7f, -4f, 28f, 8f, 132f, 34f, -38f, 0f, 46f, 0f, 30f, 0f, turn = 2f)),
            "cross" to Blow(p(4f, 146f, 1f, 0f, 6f, 14f, 58f, 24f, -38f, 0f, 44f, 0f, 24f, 0f, turn = 8f), p(26f, 141f, 14f, -8f, 132f, 34f, 22f, 26f, -34f, 0f, 58f, 0f, 48f, 0f, turn = 104f)),
            // A knee.
            "hook" to Blow(p(0f, 146f, 8f, -4f, 58f, 34f, 76f, 38f, -50f, 0f, 40f, 0f, 40f, 0f, turn = 36f), p(34f, 153f, -14f, 6f, 22f, -14f, 52f, -8f, 46f, 74f, 34f, 0f, 52f, 26f, turn = 92f), p(34f, 150f, -4f, 2f, 34f, 4f, 56f, 8f, 44f, 48f, 38f, 0f, 36f, 10f, turn = 74f)),
            "kick" to Blow(p(4f, 149f, -12f, 6f, 10f, 8f, 46f, 18f, 18f, 84f, 22f, 0f, 50f, 12f, turn = 66f), p(6f, 152f, -40f, 30f, -60f, -18f, 28f, 22f, 106f, 226f, 12f, 0f, -34f, 20f, turn = 108f), p(8f, 149f, -16f, 10f, -24f, -8f, 44f, 18f, 80f, 70f, 20f, 0f, 26f, 10f, turn = 86f)),
            "axe" to Blow(p(6f, 152f, -20f, 14f, -44f, -6f, 40f, 20f, 58f, 250f, 14f, 0f, -80f, 22f, turn = 82f), p(20f, 146f, 8f, -2f, -40f, 0f, 36f, 14f, 126f, 70f, 14f, 0f, 6f, 0f, turn = 88f)),
            "upper" to Blow(p(4f, 94f, 22f, -10f, 4f, -52f, 50f, 14f, -44f, 0f, 40f, 0f, 36f, 0f, turn = 14f), p(20f, 156f, -8f, -14f, 56f, 98f, 14f, -6f, -24f, 0f, 34f, 0f, 58f, 24f, turn = 104f)),
            "sweep" to Blow(p(-8f, 78f, 10f, 0f, -16f, -40f, 46f, 0f, -44f, 8f, 26f, 0f, 30f, 30f, turn = 20f), p(-14f, 72f, -24f, 16f, -56f, -54f, 38f, 8f, 122f, 6f, 2f, 0f, -24f, 34f, turn = 96f)),
            "airpunch" to Blow(p(0f, 148f, -4f, 0f, -44f, 34f, 56f, 20f, -10f, 60f, 26f, 60f, 40f, 30f, turn = 10f), p(0f, 146f, 32f, -20f, 118f, -22f, -4f, -6f, -84f, 44f, 10f, 66f, 70f, 40f, turn = 104f)),
            "airkick" to Blow(p(0f, 146f, -8f, 4f, 10f, 10f, 46f, 20f, 30f, 92f, 14f, 66f, 30f, 40f, turn = 60f), p(0f, 142f, -38f, 26f, -50f, 14f, 22f, 18f, 128f, 92f, 24f, 82f, -34f, 50f, turn = 96f)),
            "grab" to Blow(p(4f, 146f, 6f, 0f, 30f, 20f, 60f, 26f, -38f, 0f, 38f, 0f, 24f, 0f, turn = 30f), p(22f, 143f, 14f, -4f, 92f, 34f, 100f, 40f, -40f, 0f, 52f, 0f, 36f, 0f, turn = 56f)),
            "whip" to Blow(p(-10f, 144f, -14f, 4f, -66f, 58f, 56f, 14f, -46f, 0f, 38f, 0f, turn = 4f), p(28f, 138f, 20f, -8f, 122f, 10f, -30f, -30f, -44f, 0f, 62f, 0f, 48f, 0f, turn = 106f)),
            "surf" to Blow(p(-4f, 98f, 24f, -10f, -20f, -50f, 30f, -40f, -46f, 0f, 38f, 0f, 34f, 0f, turn = 30f), p(0f, 112f, 6f, -34f, 30f, 112f, 12f, 116f, -12f, -22f, 10f, -14f, 60f, 50f, 78f, turn = 40f)),
            "pyro" to Blow(p(0f, 88f, 22f, -10f, 0f, -60f, 46f, 8f, -42f, 0f, 38f, 0f, 34f, 0f, turn = 14f), p(6f, 152f, -8f, -18f, 40f, 118f, -26f, -40f, -34f, 26f, 34f, 88f, 56f, 24f, turn = 100f)),
            "finale" to Blow(p(0f, 142f, 6f, 6f, 10f, -40f, 20f, -40f, -40f, 0f, 36f, 0f, turn = 40f), p(0f, 150f, -10f, -22f, 40f, 106f, -44f, 98f, -36f, 0f, 34f, 0f, turn = 50f)),
        ))

    /** Heavyweight: square on, feet planted wide, chest out, slow heavy arms. Everything he throws has his whole weight in it. */
    private val bass = Style(
        guard = p(0f, 146f, -5f, 3f, 10f, -52f, 84f, 14f, -56f, 0f, 52f, 0f, turn = 38f),
        crouch = p(-2f, 92f, 6f, -4f, 14f, -50f, 80f, 4f, -72f, 0f, 62f, 0f, turn = 42f),
        rise = p(0f, 142f, 6f, 0f, -30f, 30f, 60f, 40f, -40f, 40f, 36f, 44f, 20f, 10f, turn = 56f),
        drop = p(0f, 140f, 10f, 6f, -46f, 44f, 66f, 54f, -50f, 24f, 46f, 20f, 10f, 0f, turn = 56f),
        block = p(-14f, 138f, 2f, 6f, 40f, 20f, 48f, 2f, -72f, 0f, 44f, 0f, turn = 66f),
        blockLow = p(-14f, 88f, 12f, 2f, 44f, 2f, 50f, -16f, -74f, 0f, 48f, 0f, turn = 62f),
        hurt = p(-14f, 138f, -14f, -18f, -44f, -40f, 58f, -46f, -66f, 0f, 46f, 0f, turn = 70f),
        hurtLow = p(-14f, 88f, -8f, -16f, -20f, -40f, 60f, -34f, -72f, 0f, 52f, 0f, turn = 66f),
        dashF = p(18f, 126f, 24f, -10f, -30f, -34f, 58f, -28f, -84f, 8f, 60f, 0f, 38f, 0f, turn = 84f),
        dashB = p(-14f, 134f, -6f, 4f, 24f, -30f, 70f, -10f, -66f, 0f, 60f, 12f, 0f, -20f, turn = 60f),
        win = p(0f, 146f, -5f, -6f, 58f, 78f, -58f, 78f, -40f, 0f, 38f, 0f, turn = 44f),
        stride = 40f, lift = 24f, apart = 16f,
        blows = mapOf(
            // A stiff arm from the shoulder.
            "jab" to Blow(p(0f, 140f, -4f, 0f, 26f, -36f, 34f, 6f, -58f, 0f, 54f, 0f, turn = 74f), p(16f, 136f, 7f, -4f, 10f, -40f, 134f, 18f, -62f, 0f, 62f, 0f, turn = 24f)),
            // Over the top.
            "cross" to Blow(p(-2f, 141f, -8f, 0f, -46f, 52f, 70f, 6f, -58f, 0f, 56f, 0f, turn = 26f), p(28f, 130f, 20f, -10f, 124f, 8f, 16f, -24f, -58f, 0f, 70f, 0f, 30f, 0f, turn = 108f)),
            // The haymaker, thrown from well behind him.
            "hook" to Blow(p(-10f, 136f, -12f, 2f, -96f, 4f, 66f, 12f, -60f, 0f, 50f, 0f, turn = 4f), p(32f, 130f, 20f, -6f, 122f, 30f, -40f, -22f, -50f, 0f, 74f, 0f, 44f, 0f, turn = 116f), p(34f, 126f, 28f, -8f, 84f, 2f, -50f, -20f, -46f, 0f, 76f, 0f, 50f, 0f, turn = 136f)),
            // The big boot.
            "kick" to Blow(p(-2f, 143f, -6f, 2f, -20f, -20f, 60f, 4f, 40f, 96f, 14f, 0f, -20f, 0f, turn = 70f), p(16f, 143f, -18f, 10f, -56f, -30f, 50f, -20f, 138f, 126f, 12f, 0f, -72f, 0f, turn = 84f), p(16f, 142f, -8f, 4f, -30f, -28f, 60f, -8f, 88f, 66f, 14f, 0f, -30f, 0f, turn = 74f)),
            // Both fists, from overhead.
            "axe" to Blow(p(-4f, 144f, -16f, -10f, -4f, 98f, 14f, 100f, -56f, 0f, 48f, 0f, turn = 56f), p(28f, 118f, 34f, -14f, 88f, -44f, 98f, -40f, -58f, 0f, 70f, 0f, 30f, 0f, turn = 64f)),
            "upper" to Blow(p(2f, 96f, 24f, -10f, -6f, -66f, 60f, -4f, -66f, 0f, 56f, 0f, turn = 22f), p(22f, 144f, -12f, -16f, 62f, 92f, -10f, -40f, -48f, 0f, 48f, 0f, 36f, 0f, turn = 110f)),
            // A stamp at the shins.
            "sweep" to Blow(p(-6f, 112f, 2f, 0f, -10f, -40f, 66f, -8f, 10f, 48f, 18f, 0f, -20f, 0f, turn = 62f), p(-6f, 104f, -16f, 8f, -50f, -40f, 56f, -20f, 122f, 14f, 4f, 0f, -44f, 0f, turn = 82f)),
            "airpunch" to Blow(p(0f, 142f, -12f, -6f, 4f, 94f, 22f, 98f, -44f, 46f, 30f, 50f, 40f, 30f, turn = 56f), p(0f, 136f, 38f, -20f, 74f, -58f, 88f, -52f, -56f, 48f, 0f, 62f, 60f, 40f, turn = 62f)),
            // The belly flop.
            "airkick" to Blow(p(0f, 140f, 16f, -8f, 20f, 60f, 60f, 70f, -50f, 40f, -10f, 52f, 50f, 40f, turn = 54f), p(0f, 122f, 58f, -34f, 34f, 74f, 78f, 62f, -104f, 74f, -92f, 98f, 88f, 88f, turn = 50f)),
            "grab" to Blow(p(0f, 140f, 2f, 0f, 30f, 30f, 84f, 40f, -58f, 0f, 54f, 0f, turn = 62f), p(22f, 134f, 14f, -4f, 92f, 16f, 104f, 26f, -58f, 0f, 66f, 0f, 20f, 0f, turn = 66f)),
            "drop" to Blow(p(0f, 146f, -10f, -10f, 26f, 104f, 40f, 104f, -52f, 0f, 48f, 0f, 20f, 0f, turn = 56f), p(12f, 90f, 44f, -20f, 62f, -92f, 78f, -88f, -68f, 0f, 58f, 0f, 24f, 0f, turn = 58f)),
            "charge" to Blow(p(-10f, 122f, 10f, -4f, -20f, -34f, 50f, -20f, -70f, 0f, 36f, 0f, 20f, 0f, turn = 60f), p(20f, 116f, 38f, -20f, 24f, -24f, 40f, -10f, -92f, 12f, 54f, 0f, 54f, 0f, turn = 116f)),
            "hug" to Blow(p(0f, 142f, -8f, -4f, 20f, 60f, 84f, 58f, -58f, 0f, 54f, 0f, turn = 62f), p(20f, 136f, 12f, -8f, 90f, 10f, 94f, -14f, -56f, 0f, 62f, 0f, 20f, 0f, turn = 62f)),
            "wall" to Blow(p(-4f, 138f, -10f, 0f, -20f, 40f, 40f, 34f, -62f, 0f, 52f, 0f, turn = 62f), p(0f, 138f, 8f, -14f, 98f, 24f, 96f, -8f, -66f, 0f, 58f, 0f, turn = 64f)),
        ))

    /** Showman: leaning back, hands down, daring them to try it. Snaps things out from the hip and never puts the bucket down. */
    private val red = Style(
        guard = p(-6f, 153f, -9f, 6f, -44f, -86f, 48f, -56f, -30f, 0f, 24f, 0f, 0f, -10f, turn = 18f),
        crouch = p(-14f, 84f, -14f, 10f, -58f, -62f, 50f, -20f, -40f, 0f, 60f, 0f, 38f, -12f, turn = 18f),
        rise = p(0f, 148f, -10f, 6f, -50f, -10f, 50f, 20f, -34f, 50f, 40f, 62f, 50f, -10f, turn = 20f),
        drop = p(0f, 146f, -4f, 8f, -60f, 10f, 60f, 40f, -44f, 34f, 38f, 18f, 40f, 10f, turn = 20f),
        block = p(-22f, 140f, -20f, 12f, 34f, 6f, 30f, 28f, -52f, 0f, 34f, 0f, 0f, -18f, turn = 84f),
        blockLow = p(-20f, 82f, -10f, 10f, 40f, 0f, 36f, 16f, -46f, 0f, 46f, 0f, 36f, 0f, turn = 80f),
        hurt = p(-18f, 140f, -26f, -20f, -60f, -30f, 20f, 40f, -44f, 0f, 38f, 20f, 0f, -30f, turn = 50f),
        hurtLow = p(-18f, 82f, -20f, -14f, -50f, -26f, 40f, 10f, -46f, 0f, 50f, 0f, 34f, -10f, turn = 44f),
        dashF = p(10f, 140f, 10f, -4f, -76f, -56f, 56f, -20f, -66f, 20f, 60f, 0f, 58f, -16f, turn = 12f),
        dashB = p(-20f, 144f, -18f, 12f, -66f, -64f, 58f, -10f, -40f, 0f, 52f, 26f, 20f, -20f, turn = 8f),
        win = p(-4f, 149f, -8f, 6f, -26f, -74f, 34f, 84f, -28f, 0f, 24f, 0f, 0f, -12f, turn = 30f),
        stride = 39f, lift = 15f, apart = 5f,
        blows = mapOf(
            // Flicked up from the hip, head well out of the way.
            "jab" to Blow(p(-4f, 149f, -8f, 4f, -48f, -82f, 34f, -56f, -34f, 0f, 38f, 0f, turn = 18f), p(8f, 147f, -2f, 2f, -56f, -76f, 134f, 34f, -40f, 0f, 48f, 0f, 16f, 0f, turn = -8f)),
            // The bucket, straight ahead.
            "cross" to Blow(p(0f, 145f, -10f, 4f, -78f, -26f, 56f, 6f, -40f, 0f, 44f, 0f, turn = 2f), p(26f, 141f, 10f, -4f, 128f, 22f, -34f, -24f, -36f, 0f, 60f, 0f, 48f, 0f, turn = 106f)),
            // A backhand out of a turn.
            "hook" to Blow(p(8f, 145f, 6f, 0f, 30f, -30f, -8f, 14f, -22f, 0f, 44f, 0f, 30f, 0f, turn = 128f), p(24f, 145f, -6f, 6f, -92f, -44f, 132f, 40f, -40f, 0f, 58f, 0f, 20f, 0f, turn = -14f), p(20f, 144f, -14f, 8f, -104f, -28f, 104f, 58f, -40f, 0f, 54f, 0f, 10f, 0f, turn = -20f)),
            // Side kick off the front leg.
            "kick" to Blow(p(-8f, 150f, -20f, 12f, -64f, -66f, 44f, 0f, -14f, 0f, 38f, 98f, 0f, 20f, turn = 14f), p(6f, 150f, -42f, 30f, -78f, -48f, 26f, -10f, -8f, 0f, 136f, 172f, 24f, -34f, turn = -4f), p(0f, 149f, -26f, 16f, -68f, -62f, 40f, -10f, -14f, 0f, 74f, 84f, 10f, 0f, turn = 8f)),
            // Front leg over the top.
            "axe" to Blow(p(0f, 152f, -26f, 18f, -70f, 0f, 20f, 40f, -10f, 0f, 74f, 244f, 24f, -84f, turn = 0f), p(16f, 146f, 0f, 2f, -70f, 14f, 50f, 40f, -18f, 0f, 132f, 74f, 30f, 0f, turn = 4f)),
            "upper" to Blow(p(2f, 92f, 14f, -4f, -30f, -58f, 50f, -20f, -44f, 0f, 46f, 0f, 34f, 0f, turn = 10f), p(18f, 154f, -14f, -10f, 58f, 96f, -40f, -30f, -28f, 0f, 38f, 0f, 58f, 20f, turn = 102f)),
            // A slide.
            "sweep" to Blow(p(-10f, 80f, -16f, 12f, -50f, -30f, 40f, -10f, -36f, 0f, 60f, 6f, 40f, -20f, turn = 16f), p(-24f, 38f, -48f, 36f, -30f, -24f, 26f, 32f, 24f, 0f, 116f, 2f, 0f, -52f, turn = 14f)),
            "airpunch" to Blow(p(0f, 148f, -10f, 4f, -50f, 60f, 50f, 20f, -30f, 58f, 30f, 60f, 50f, 20f, turn = 10f), p(0f, 146f, 26f, -14f, 98f, -54f, -40f, 10f, -56f, 40f, 26f, 74f, 60f, 20f, turn = 104f)),
            // Both feet.
            "airkick" to Blow(p(0f, 138f, -16f, 10f, -50f, 0f, 40f, 20f, 26f, 76f, 36f, 84f, 20f, 20f, turn = 30f), p(-6f, 124f, -62f, 44f, -56f, 0f, -10f, 44f, 126f, 100f, 128f, 118f, -66f, -60f, turn = 30f)),
            "grab" to Blow(p(0f, 148f, 0f, 0f, -40f, -78f, 56f, 10f, -36f, 0f, 40f, 0f, turn = 16f), p(22f, 143f, 12f, -4f, 84f, 0f, 104f, 34f, -40f, 0f, 54f, 0f, 34f, 0f, turn = 50f)),
            "toss" to Blow(p(-10f, 143f, -20f, 4f, -84f, -24f, 54f, 10f, -46f, 0f, 38f, 0f, turn = 2f), p(26f, 141f, 16f, -6f, 108f, 26f, -34f, -20f, -42f, 0f, 60f, 0f, 46f, 0f, turn = 102f)),
            "swing" to Blow(p(-8f, 142f, -14f, 0f, -86f, 10f, 44f, 0f, -48f, 0f, 40f, 0f, turn = 6f), p(14f, 140f, 10f, -6f, 100f, 0f, -40f, 10f, -44f, 0f, 54f, 0f, 24f, 0f, turn = 60f)),
            "puff" to Blow(p(0f, 138f, 4f, 4f, 20f, -30f, 30f, -30f, -46f, 0f, 44f, 0f, turn = 44f), p(0f, 140f, -5f, 0f, 58f, 30f, -58f, 26f, -54f, 0f, 50f, 0f, turn = 44f)),
            "ice" to Blow(p(0f, 138f, 4f, -6f, 20f, -40f, 40f, -30f, -44f, 0f, 40f, 0f, turn = 30f), p(0f, 149f, -10f, -24f, 54f, 92f, -40f, -20f, -38f, 0f, 36f, 0f, 16f, 0f, turn = 90f)),
        ))

    private val styles = mapOf(Who.FLAG to flag, Who.BASS to bass, Who.RED to red)
    val guard = styles.mapValues { it.value.guard }

    private val fall = p(0f, 90f, -14f, -18f, 40f, 58f, 66f, 40f, 40f, -28f, 70f, -14f, -20f, -20f, -66f)
    private val flat = p(0f, 24f, 0f, -8f, -44f, 66f, 40f, 72f, -6f, -106f, 26f, -100f, -10f, -10f, -90f)
    private val held = p(0f, 146f, 4f, -14f, 34f, -10f, 38f, 0f, -12f, 10f, 14f, 22f, 40f, 40f)
    private val lose = p(-4f, 134f, 26f, 34f, 20f, -88f, 34f, -84f, -30f, 0f, 28f, 0f)

    private val scratch = guard.getValue(Who.FLAG).copy()
    private const val PIF = PI.toFloat()

    /** Nobody stands still, and nobody stands the same way. */
    private fun idle(f: Fighter, clock: Float, o: FloatArray) {
        val c = clock + f.index * .37f
        when (f.who) {
            // Springs from foot to foot, twice a second, the front knee coming up now and then.
            Who.FLAG -> {
                val b = abs(sin(c * 6.2f)); val s = sin(c * 6.2f)
                o[1] += b * 6f - 3f; o[0] += s * 3f; o[5] += b * 3f - s * 2f; o[7] += b * 2f + s * 3f; o[6] += s * 3f
                o[9] += b * 3f; o[12] += b * 10f; o[11] += maxOf(0f, s) * 9f; o[13] += maxOf(0f, s) * 14f
            }
            // Breathes like a bull, weight rolling from one leg to the other.
            Who.BASS -> {
                val s = sin(c * 2.1f); val b = sin(c * 4.2f + 1)
                o[0] += s * 5f; o[1] += b * 1.6f; o[2] += b * 1.4f; o[Pose.TURN] += s * 6f
                o[4] += s * 6f; o[5] += b * 3f + s * 5f; o[6] -= s * 4f; o[7] += b * 3f - s * 6f
            }
            // Sways, then shuffles his feet just because he can.
            Who.RED -> {
                val s = sin(c * 3.1f); val beat = (c + 1.4f) % (4 * PIF / 3.1f)
                o[0] += s * 7f; o[2] -= s * 4f; o[3] += s * 5f; o[1] -= s * s * 2f; o[4] -= s * 6f; o[6] += s * 5f; o[7] += sin(c * 6.2f) * 6f
                if (beat < .72f) {
                    val a = beat / .72f * 2 * PIF; val k = (1 - cos(a)) / 2
                    o[8] += k * 60f; o[10] -= k * 60f; o[9] += abs(sin(a)) * 13f; o[11] += abs(sin(a)) * 9f; o[1] += abs(sin(a)) * 3f; o[13] += k * 10f
                } else { val t = maxOf(0f, sin(c * 6.2f)); o[13] -= t * 12f; o[11] += t * 2.5f }
            }
        }
    }

    /** Boots march, toes skip, and one of them struts. */
    private fun walk(f: Fighter, s: Style, o: FloatArray) {
        val dir = if (f.vx * f.face >= 0) 1f else -1f; val a = f.t * f.who.walk * PIF / (2 * s.stride) * dir * .93f
        fun foot(i: Int, ph: Float, at: Float) { val w = sin(a + ph); val l = maxOf(0f, sin(a + ph + PIF / 2)); val toe = if (i == 8) 12 else 13
            o[i] = at + w * s.stride; val push = maxOf(0f, -w * dir) * (if (f.who == Who.BASS) 20f else 30f); val base = if (f.who == Who.FLAG) 14f else 0f
            o[toe] = base + push * (if (f.who == Who.FLAG) .4f else 1f); o[i + 1] = l * s.lift + tip(o[toe]) }
        foot(8, 0f, -s.apart); foot(10, PIF, s.apart)
        // The hips ride over whichever leg is planted, so a step rises and falls the way real ones do.
        fun over(i: Int, side: Float): Float { val d = o[i] - o[0] - side; return o[i + 1] + 18f + sqrt(maxOf(0f, 135.5f * 135.5f - d * d)) }
        o[1] = minOf(over(8, -10f), over(10, 9f)) - (if (f.who == Who.FLAG) 3f else 0f)
        val w = sin(a)
        when (f.who) {
            Who.FLAG -> { o[2] += dir * 3f; o[5] += abs(w) * 3f }
            Who.BASS -> { o[2] += dir * 2f; o[Pose.TURN] -= w * 14f; o[4] -= w * 16f; o[6] += w * 10f; o[5] += w * 5f; o[7] -= w * 5f }
            Who.RED -> { o[2] += dir * 2f - w * 3f; o[Pose.TURN] += 14f - w * 16f; o[4] -= w * 22f; o[6] += w * 18f; o[5] += abs(w) * 8f; o[7] += abs(w) * 6f }
        }
    }

    /** The pose a fighter is heading for, and how fast to get there. */
    fun target(f: Fighter, clock: Float): Pair<Pose, Float> {
        val s = styles.getValue(f.who); val o = scratch; s.guard.v.copyInto(o.v)
        val m = f.move
        when (f.act) {
            Act.STAND -> { idle(f, clock, o.v); return o to .28f }
            Act.WALK -> { walk(f, s, o.v); return o to .45f }
            Act.CROUCH -> { s.crouch.v.copyInto(o.v); val b = sin(clock * 4f + f.index); o.v[1] += b * 1.5f; o.v[5] += b * 2f; o.v[7] += b * 2f; return o to .4f }
            Act.JUMP -> return (if (f.vy > 0) s.rise else s.drop) to .3f
            Act.DASH -> return (if (f.vx * f.face >= 0) s.dashF else s.dashB) to .45f
            Act.BLOCK -> return (if (f.low) s.blockLow else s.block) to .6f
            Act.HURT -> return (if (f.low) s.hurtLow else s.hurt) to .55f
            Act.FALL -> return fall to .35f
            Act.DOWN -> return flat to .4f
            Act.RISE -> return s.crouch to .2f
            Act.HELD -> return held to .5f
            Act.WIN -> { s.win.v.copyInto(o.v); val b = sin(clock * 7f); o.v[1] += b * 2f
                when (f.who) { Who.FLAG -> { o.v[5] += b * 7f; o.v[4] += b * 5f }; Who.BASS -> { o.v[5] += b * 7f; o.v[7] -= b * 7f; o.v[Pose.TURN] += b * 8f }; Who.RED -> { o.v[6] += b * 14f; o.v[2] += b * 3f } }
                return o to .16f }
            Act.LOSE -> return lose to .1f
            Act.ATTACK -> if (m != null) {
                if (f.holding != null) {
                    if (m.id == "hug") { s.blows.getValue("hug").hit.v.copyInto(o.v); val b = sin(f.holdT * .45f); o.v[4] = 62f; o.v[6] = 66f; o.v[5] = 14f + b * 5f; o.v[2] = 2f + b * 9f; return o to .5f }
                    s.blows.getValue("grab").hit.v.copyInto(o.v); val k = minOf(1f, f.holdT / 18f); o.v[2] = 16f - k * 28f; o.v[4] = 70f; o.v[6] = 74f; o.v[5] = k * 52f; o.v[7] = k * 56f; return o to .4f
                }
                val b = s.blows.getValue(m.id)
                if (f.phase == 0) return (if (f.t >= m.startup - 2) b.hit else b.wind) to maxOf(.42f, minOf(.85f, 3.2f / m.startup))
                if (f.phase == 1) {
                    if (m.id == "swing") { b.hit.v.copyInto(o.v); val w = sin((f.t - m.startup) / 24f * 6 * PIF + 1.2f); o.v[4] = 100f * w; o.v[5] = 12f; o.v[2] = 12f * w; o.v[Pose.TURN] = 54f + 46f * w; return o to .75f }
                    if (m.id == "puff" && f.countered) { b.hit.v.copyInto(o.v); o.v[1] = 146f; o.v[5] = 54f; o.v[7] = 54f; return o to .8f }
                    return b.hit to .7f
                }
                val k = (f.t - m.startup - m.active).toFloat() / m.recovery
                return if (k < .35f) b.after to .34f else (if (f.y > 0) s.drop else if (m.id == "sweep") s.crouch else s.guard) to .24f
            }
        }
        return o to .3f
    }
}
