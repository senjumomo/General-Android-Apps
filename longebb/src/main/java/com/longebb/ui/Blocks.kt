package com.longebb.ui

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.longebb.game.Beast
import com.longebb.game.Biome
import com.longebb.game.Hero
import com.longebb.game.Item
import com.longebb.game.Kind
import com.longebb.game.Thing
import com.longebb.game.World
import java.io.IOException
import kotlin.math.sin

internal fun Pen.razor(x: Float, y: Float, a: Float) {
    c.save(); c.translate(x, y); c.rotate(a)
    blob(Ink.BONE, -7f, 5f, -8f, -12f, -2f, -26f, 4f, -22f, 8f, -10f, 6f, 5f, shade = .5f, out = 1.8f)
    for (i in -1..1) scratch(0f, 3f, i * 4f, -16f, .8f, Ink.SEPIA)
    c.restore()
}

internal fun Pen.cog(x: Float, y: Float, r: Float) {
    val n = 16
    slab(Ink.BRASS, *FloatArray(n * 2) { i ->
        val a = (i / 2) * 6.2832f / n; val q = if ((i / 2) % 2 == 0) r * 1.12f else r * .84f
        if (i % 2 == 0) x + kotlin.math.cos(a) * q else y + sin(a) * q
    }, out = 1.7f)
    dot(Ink.LINE, x, y, r * .34f)
}

internal fun Pen.pot() {
    limb(Ink.WOOD, 4f, -30f, 12f, -18f, -20f, -17f, -30f); limb(Ink.WOOD, 4f, 31f, 12f, 19f, -20f, 17f, -30f)
    blob(Ink.PLUM, -26f, -38f, -35f, -16f, -18f, 4f, 16f, 5f, 35f, -14f, 27f, -38f, shade = .7f)
    oval(Ink.WOOD, 0f, -37f, 26f, 6f, 0f, 2f)
    dot(Ink.LICHEN, -9f, -38f, 3f); dot(Ink.FLESH, 7f, -36f, 3f)
    limb(Ink.WOOD, 4f, 12f, -37f, 18f, -56f, 28f, -68f, 3f)
}

/** Every drawing in the game. Units are world units; (0,0) is where the thing touches the ground. */
class Blocks(private val scale: Float, private val res: Resources) {
    private val book = Sketchbook(scale)

    fun thing(t: Thing): Sprite? = when (t.kind) {
        Kind.MAST_KELP -> if (t.regrow > 0) stump() else kelp(t.variant)
        Kind.EELGRASS -> grass(t.regrow > 0, t.variant)
        Kind.GRAPES -> grapes(t.regrow > 0)
        Kind.DRIFTWOOD -> book.get("driftwood${t.variant}", -42f, -36f, 44f, 14f) {
            val s = if (t.variant == 1) -1f else 1f
            limb(Ink.WOOD, 9f, -30f * s, 3f, 0f, -13f, 32f * s, -4f, 3f)
            limb(Ink.WOOD, 5f, 0f, -6f, 6f * s, -18f, 18f * s, -27f, 1.4f)
            limb(Ink.WOOD, 4f, -14f * s, -4f, -16f * s, -13f, -25f * s, -18f, 1.2f)
        }
        Kind.SHELLS -> book.get("shells", -28f, -28f, 30f, 12f) { razor(-9f, 2f, -31f); razor(11f, 4f, 22f) }
        Kind.SCRAP_HEAP -> book.get("scrap", -36f, -42f, 38f, 14f) {
            slab(Ink.SLATE, -28f, 6f, -25f, -13f, -14f, -9f, -9f, -19f, 5f, -15f, 9f, 6f)
            cog(13f, -8f, 13f)
            limb(Ink.RUST, 5f, -19f, 7f, -7f, -8f, -4f, -34f, 3.4f)
        }
        Kind.BOULDER -> book.get("boulder${t.variant}", -54f, -98f, 58f, 18f) {
            val k = t.variant * 7f
            slab(Ink.SLATE, -40f, 8f, -46f, -14f, -34f + k, -40f, -30f + k, -66f, -14f, -84f + k, 0f, -70f, 12f, -76f + k, 24f, -44f, 38f, -30f + k, 44f, 5f, 8f, 12f, shade = .7f)
            slab(Ink.PAPER, -30f + k, -66f, -14f, -84f + k, 0f, -70f, 12f, -76f + k, 18f, -58f, 4f, -52f, -4f, -61f, -16f, -50f, shade = .25f, out = 1.5f)
            scratch(-5f, -58f, -16f, -6f, 1.4f); scratch(-12f, -34f, -27f, -20f, 1f); scratch(16f, -52f, 22f, -8f, 1.4f)
            slab(Ink.SLATE, 28f, 10f, 34f, -10f, 42f, -4f, 50f, 11f, out = 1.7f)
        }
        Kind.WRECK -> wreck(t.variant)
        Kind.CLAM -> book.get("clam", -50f, -64f, 52f, 18f) {
            blob(Ink.PLUM, -40f, 4f, -44f, -18f, -16f, -27f, 16f, -27f, 44f, -16f, 38f, 6f, 0f, 13f)
            blob(Ink.LINE, -40f, -20f, -14f, -33f, 14f, -33f, 41f, -20f, 14f, -17f, -14f, -17f, shade = 0f)
            oval(Ink.BONE, 1f, -23f, 5f, 5f, .3f, 1.4f)
            slab(Ink.FLESH, -45f, -24f, -38f, -42f, -24f, -47f, -12f, -57f, 0f, -52f, 14f, -58f, 26f, -47f, 40f, -41f, 45f, -22f, 34f, -33f, 26f, -25f, 15f, -36f, 4f, -28f, -8f, -37f, -18f, -27f, -29f, -34f)
            for (i in -3..3) scratch(i * 4f, -51f, i * 11f, -34f, 1f)
            for (i in -3..3) scratch(i * 5f, 9f, i * 12f, -12f, 1f)
        }
        Kind.FIRE -> book.get("firebed", -40f, -28f, 42f, 18f) {
            for (i in 0..5) slab(Ink.SLATE, -34f + i * 11, 10f + (i % 2) * 3, -33f + i * 11, 1f, -26f + i * 11, -3f + (i % 2) * 3, -22f + i * 11, 9f, out = 1.7f)
            limb(Ink.WOOD, 7f, -23f, 2f, -4f, -6f, 17f, -20f, 3f); limb(Ink.WOOD, 7f, 23f, 2f, 4f, -8f, -15f, -22f, 3f)
        }
        Kind.POT -> book.get("pot", -40f, -76f, 42f, 16f) { pot() }
        Kind.TENT -> book.get("tent", -80f, -150f, 82f, 22f) {
            limb(Ink.WOOD, 5f, 4f, -96f, 8f, -120f, 18f, -142f, 2f)
            slab(Ink.MOSS, -66f, 10f, -52f, -30f, -36f, -58f, -20f, -96f, 2f, -118f, 16f, -92f, 34f, -66f, 46f, -26f, 68f, 8f, 44f, 14f, 30f, 6f, 8f, 13f, -16f, 7f, -40f, 14f, shade = .6f)
            slab(Ink.LINE, -14f, 9f, -12f, -30f, 0f, -62f, 14f, -26f, 20f, 10f, shade = 0f)
            slab(Ink.WOOD, 24f, -46f, 40f, -40f, 36f, -20f, 20f, -26f, shade = .3f, out = 1.4f)
            for (i in 0..3) { scratch(23f + i * 5, -49f + i * 2, 24f + i * 5, -42f + i * 2, .8f); scratch(-3f - i * 3, -104f + i * 5, -14f - i * 13, -50f + i * 8, .9f) }
            scratch(-2f, -110f, -40f, -20f, 1.1f); scratch(4f, -110f, 32f, -52f, 1.1f)
        }
        Kind.LIGHTHOUSE, Kind.DROP -> null
        else -> prop(t.kind, stateOf(t), if (t.kind in VARIED) t.variant else 0)
    }

    private fun prop(k: Kind, state: Int, v: Int): Sprite {
        val b = Props.bounds(k)
        return book.get("$k$state$v", b[0], b[1], b[2], b[3], stained = k != Kind.CAVE_ROPE) { prop(k, state, v) }
    }

    /** Which picture of itself a thing shows: 0 plain, 1 spent or empty, 2 and up part way through something. */
    private fun stateOf(t: Thing) = when (t.kind) {
        Kind.RACK -> if (t.count == 0) 1 else if (t.regrow > 0) 2 else 3
        Kind.BARREL -> if (t.count == 0) 1 else 2
        Kind.KELP_BED -> if (t.count == 0) 1 else if (t.regrow > 0) 2 else 3
        Kind.TRAP -> if (t.regrow > 0) 1 else 2
        else -> if (t.regrow > 0 && !t.kind.built) 1 else 0
    }

    private fun stump() = book.get("stump", -36f, -48f, 38f, 16f) {
        slab(Ink.MOSS, -30f, 10f, -14f, -4f, -12f, -26f, -8f, -40f, -3f, -28f, 3f, -37f, 7f, -26f, 12f, -30f, 12f, -6f, 30f, 9f, 10f, 5f, -2f, 11f, -14f, 5f, shade = .6f)
    }

    /** Mast kelp: dead a long while, and still standing. */
    private fun kelp(v: Int) = book.get("kelp$v", -98f, -300f, 100f, 20f) {
        val s = if (v == 1) -1f else 1f
        val tall = 226f + v * 16f
        fun bend(y: Float) = s * (15f * sin(y / 37f + v) + y * -.05f)
        fun hang(x: Float, y: Float, i: Int) {
            rag(if (i % 3 == 0) Ink.LICHEN else Ink.MOSS, x, y, 32f + (i * 13 + v * 7) % 17, 90f + s * 12 - (i % 4) * 9, 7f)
        }
        for (i in 0..5) { // bare hooked arms, with what is left of the fronds hanging off them
            val y = -76f - i * (tall - 92f) / 5.4f; val d = if ((i + v) % 2 == 0) 1f else -1f
            val reach = 66f - i * 7f; val x = bend(y)
            limb(Ink.MOSS, 8f - i * .7f, x, y, x + d * reach * .6f, y - 4f, x + d * reach, y - 28f, 1.6f)
            limb(Ink.MOSS, 3.4f, x + d * reach * .5f, y - 9f, x + d * reach * .7f, y + 2f, x + d * reach * .95f, y - 4f, 1.2f)
            hang(x + d * reach * .52f, y - 7f, i); hang(x + d * reach * .84f, y - 17f, i + 1); if (i % 2 == 0) hang(x + d * reach * .3f, y - 2f, i + 2)
        }
        val left = ArrayList<Float>(); val right = ArrayList<Float>()
        for (k in 0..8) {
            val y = -k * tall / 8; val r = 11f * (1 - k / 9.5f) + if (k == 0) 5f else 0f
            left += bend(y) - r - (k % 2) * 2; left += y; right.add(0, y); right.add(0, bend(y) + r + (k % 3))
        }
        slab(Ink.MOSS, *(floatArrayOf(-34f, 12f) + left.toFloatArray() + floatArrayOf(bend(-tall) + s * 9, -tall - 25) + right.toFloatArray() + floatArrayOf(33f, 11f, 12f, 6f, 2f, 13f, -12f, 6f)), shade = .8f)
        oval(Ink.LINE, bend(-104f), -104f, 4f, 7f, 0f, 1f)
        for (i in 0..2) { val y = -118f - i * 44f; val x = bend(y) + (if (i % 2 == 0) 21 else -21); scratch(bend(y), y, x, y + 3, 1f); oval(Ink.BRASS, x, y + 9, 5f, 7f, .5f, 1.5f) }
        hang(bend(-tall) + s * 8, -tall - 14, 1); hang(bend(-tall), -tall + 2, 3)
    }

    private fun grass(cut: Boolean, v: Int) = book.get("grass$cut$v", -46f, -82f, 48f, 12f) {
        for (i in 0 until 13) {
            val k = i - 6; val h = if (cut) 9f + i % 3 * 3 else 40f + (i * 29 + v * 17) % 32
            limb(when (i % 3) { 0 -> Ink.LICHEN; 1 -> Ink.PAPER; else -> Ink.MOSS }, 3.8f, k * 2.2f, 5f, k * 2.6f, -h * .7f, k * (if (cut) 2.8f else 6f) + j(4f), -h + kotlin.math.abs(k) * (if (cut) 0f else 3f), .6f, out = 1.1f)
        }
    }

    private fun grapes(bare: Boolean) = book.get("grapes$bare", -52f, -74f, 54f, 14f) {
        for (i in 0..7) { val k = i - 3.5f; limb(Ink.WOOD, 4f, k * 5, 3f, k * 9, -34f, k * 13 + j(4f), -50f + kotlin.math.abs(k) * 8 + j(6f), 1f) }
        slab(Ink.MOSS, -37f, 7f, -46f, -8f, -35f, -15f, -41f, -30f, -25f, -31f, -23f, -49f, -10f, -43f, 0f, -60f, 9f, -44f, 23f, -51f, 24f, -34f, 40f, -31f, 35f, -16f, 45f, -6f, 36f, 7f, 14f, 3f, 0f, 9f, -18f, 3f, shade = .7f)
        for (i in 0..13) { val x = -30f + (i * 23) % 62; val y = -6f - (i * 17) % 36; scratch(x, y, x + 7, y - 9, 1f, if (i % 2 == 0) Ink.LICHEN else Ink.LINE) }
        if (!bare) for ((x, y) in listOf(-22f to -15f, -11f to -32f, 5f to -42f, 5f to -19f, 21f to -31f, 25f to -11f, -6f to -6f, -28f to -26f)) {
            oval(Ink.RUST, x, y, 5.6f, 6.2f, .4f, 1.7f); dot(Ink.PAPER, x - 1.8f, y - 2f, 1.1f)
        }
    }

    private fun wreck(v: Int) = book.get("wreck$v", -108f, -146f, 110f, 26f) {
        c.scale(if (v == 1) -1f else 1f, 1f)
        val tops = floatArrayOf(-92f, -124f, -66f, -134f, -98f)
        for (i in 0..4) limb(Ink.WOOD, 9f, -58f + i * 28f, 6f, -84f + i * 30f, tops[i] * .6f, -46f + i * 30f, tops[i], 2.4f)
        slab(Ink.WOOD, -86f, 14f, -97f, -33f, -76f, -20f, -52f, -24f, -46f, -12f, -28f, -17f, 0f, -14f, 10f, -24f, 40f, -21f, 58f, -33f, 90f, -56f, 80f, -2f, 60f, 18f, 20f, 12f, -20f, 17f, shade = .7f)
        slab(Ink.LINE, 6f, 8f, 9f, -9f, 18f, -5f, 30f, -12f, 34f, 5f, 20f, 3f, shade = 0f, out = 1f)
        scratch(-82f, -9f, 0f, -5f, 1.4f); scratch(38f, -10f, 78f, -22f, 1.4f); scratch(-80f, 4f, 4f, 7f, 1.4f); scratch(38f, 4f, 68f, -4f, 1.2f)
        for (x in listOf(-70f, -48f, -20f, 50f)) dot(Ink.LINE, x, -3f, 1.4f)
    }

    /** Eight states of repair, from a leaning ruin to a working lamp. */
    fun lighthouse(stage: Int) = book.get("light$stage", -124f, -420f, 128f, 38f) {
        fun lean(y: Float) = y * y * .00026f // it has been slowly giving up
        fun half(y: Float) = 52f + y * .085f
        slab(Ink.SLATE, -108f, 18f, -96f, -6f, -74f, -14f, -60f, -34f, -30f, -30f, 0f, -40f, 44f, -32f, 66f, -36f, 84f, -12f, 108f, 0f, 112f, 20f, 60f, 30f, 10f, 24f, -44f, 33f, shade = .6f)
        val l = ArrayList<Float>(); val r = ArrayList<Float>()
        for (k in 0..6) { val y = -k * 45f; l += lean(y) - half(y); l += y; r.add(0, y); r.add(0, lean(y) + half(y)) }
        slab(Ink.PAPER, *(l.toFloatArray() + r.toFloatArray()), shade = .75f, out = 2.8f)
        for (i in 0..2) {
            val y = -46f - i * 82f; val z = y - 36
            slab(Ink.RUST, lean(y) - half(y), y, lean(z) - half(z), z + 3, lean(z) + half(z), z - 2, lean(y) + half(y), y + 3, shade = .8f, out = 1.7f)
        }
        for (i in 0..15) { val y = -14f - (i * 61) % 240; val x = lean(y) - 32 + (i * 37) % 60; scratch(x, y, x + 9, y + 1, .8f); scratch(x + 9, y, x + 9, y + 6, .7f) } // bricks
        slab(Ink.LINE, -17f, 7f, -16f, -34f, -5f, -52f, 9f, -46f, 15f, -30f, 16f, 7f, shade = 0f)
        slab(if (stage > 1) Ink.FLAME else Ink.LINE, 0f, -104f, 3f, -124f, 13f, -122f, 13f, -103f, shade = 0f); slab(if (stage > 3) Ink.FLAME else Ink.LINE, -2f, -184f, 0f, -202f, 10f, -200f, 10f, -184f, shade = 0f)
        if (stage > 0) for (i in 0..5) slab(Ink.SLATE, -70f + i * 24, 12f, -68f + i * 24, -8f - i % 2 * 5, -50f + i * 24, -9f - i % 2 * 4, -47f + i * 24, 12f, shade = .5f, out = 1.7f)
        if (stage < 3) { // the wound in its side
            slab(Ink.LINE, 20f, -146f, 33f, -160f, 30f, -172f, 46f, -186f, 44f, -214f, 30f, -206f, 28f, -188f, 14f, -174f, shade = 0f)
            if (stage > 0) { limb(Ink.WOOD, 7f, 4f, -150f, 26f, -168f, 54f, -178f, 6f); limb(Ink.WOOD, 7f, 10f, -196f, 28f, -192f, 56f, -200f, 6f) }
        } else { slab(Ink.FLESH, 16f, -144f, 36f, -150f, 48f, -186f, 44f, -216f, 26f, -210f, 14f, -174f, shade = .5f, out = 1.4f); for (i in 0..4) scratch(20f, -156f - i * 12, 44f, -158f - i * 12, 1f) }
        if (stage > 3) { cog(-40f, -128f, 15f); cog(-25f, -148f, 10f) }
        c.save(); c.translate(lean(-270f), 0f); c.rotate(5f, 0f, -268f)
        slab(Ink.WOOD, -46f, -260f, -50f, -274f, 48f, -278f, 46f, -260f, shade = .5f)
        for (i in -3..3) limb(Ink.LINE, 2f, i * 14f, -274f, i * 14.4f, -284f, i * 15f, -294f, 1.4f, out = .8f)
        slab(when (stage) { 7 -> Ink.FLAME; 6 -> Ink.GHOST; else -> Ink.LINE }, -26f, -276f, -23f, -328f, 24f, -330f, 26f, -278f, shade = if (stage == 6) .3f else 0f)
        for (x in listOf(-10f, 9f)) limb(Ink.LINE, 2.4f, x, -277f, x - 1, -300f, x, -329f, 2f, out = 1f)
        if (stage == 7) { oval(Ink.BONE, 0f, -303f, 11f, 13f, 0f, 1.4f) }
        if (stage == 6) oval(Ink.BRASS, 0f, -302f, 15f, 17f, .5f, 1.8f).also { oval(Ink.GHOST, 0f, -302f, 10f, 12f, .3f, 1.4f) }
        if (stage < 3) slab(Ink.MOSS, -38f, -324f, -24f, -344f, -10f, -340f, -4f, -362f, 8f, -346f, 12f, -330f, 22f, -328f, shade = .7f)
        else { slab(Ink.MOSS, -42f, -325f, -26f, -346f, -8f, -372f, 0f, -392f, 8f, -372f, 28f, -346f, 42f, -327f, shade = .7f); oval(Ink.BRASS, 0f, -396f, 5f, 5f, .4f, 1.6f) }
        if (stage > 4) { limb(Ink.WOOD, 5f, 40f, -270f, 58f, -278f, 74f, -280f, 3f); bell(66f, -250f, 13f) }
        c.restore()
    }

    // ---- the lamplighter: a thin, worried person under a heavy brass bell ----

    val leg = book.get("leg", -10f, -5f, 15f, 38f) {
        limb(Ink.PLUM, 6f, 0f, -1f, 2.5f, 13f, 0f, 28f, 4f)
        slab(Ink.LINE, -4f, 25f, 4f, 24f, 6f, 29f, 12f, 31f, 12f, 35f, -5f, 35f, shade = 0f, out = 1.4f)
    }
    private val coatPim = book.get("coat", -28f, -46f, 30f, 16f) {
        slab(Ink.PAPER, -15f, 5f, -14f, -12f, -9f, -36f, 9f, -36f, 14f, -12f, 17f, 4f, 11f, 1f, 8f, 9f, 2f, 3f, -4f, 9f, -9f, 3f, shade = .7f)
        for (y in listOf(-24f, -16f, -8f, 0f)) scratch(-15f, y + j(1f), 16f, y + j(1f), 1.9f, Ink.PLUM)
        blob(Ink.RUST, -13f, -30f, -13f, -39f, 12f, -40f, 14f, -31f, 2f, -26f, out = 1.7f)
        slab(Ink.RUST, 3f, -30f, 10f, -31f, 14f, -14f, 17f, -4f, 12f, -7f, 10f, -1f, 7f, -8f, out = 1.7f)
    }
    private val oilskin = book.get("oilskin", -32f, -46f, 34f, 20f) {
        slab(Ink.PLUM, -21f, 11f, -18f, -12f, -10f, -38f, 10f, -38f, 18f, -12f, 23f, 10f, 15f, 6f, 9f, 14f, 1f, 8f, -7f, 15f, -13f, 7f, shade = .7f)
        scratch(-1f, -34f, 0f, 9f, 1.2f); for (y in listOf(-24f, -12f, 0f)) dot(Ink.BRASS, 4f, y, 1.7f)
    }
    val arm = book.get("arm", -10f, -6f, 12f, 34f) {
        limb(Ink.PAPER, 5.5f, 0f, 0f, 3.5f, 12f, 0f, 23f, 3.6f)
        slab(Ink.WOOD, -3f, 21f, 3f, 21f, 5f, 27f, 3f, 31f, 0f, 27f, -2f, 31f, -5f, 27f, shade = 0f, out = 1.3f)
    }
    fun coat(h: Hero) = if (h == Hero.PIM) coatPim else book.get("coat$h", -28f, -46f, 30f, 16f) { coat(h) }
    fun helmet(h: Hero) = if (h == Hero.PIM) helmetPim else if (h == Hero.SUNNY) book.get("helmet$h", -62f, -112f, 72f, 22f, stained = false) { sunny(cutOut) } else book.get("helmet$h", -44f, -84f, 46f, 10f) { helmet(h) }
    /**
     * Sunny's face can be a photograph, snipped out and pasted in. It is kept out of the repository, so without it the
     * face is drawn. Halved until it is near the size it's drawn at, so it stays crisp.
     */
    private val cutOut: Bitmap? by lazy {
        var b = if (!photographs) null else try { res.assets.open(PHOTO).use { BitmapFactory.decodeStream(it) } } catch (_: IOException) { null }
        while (b != null && b.width > CUT_WIDE * scale * 2) b = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
        b
    }
    /** A whole diver standing up, for throwing a shadow. Nobody sees its face. */
    fun figure(h: Hero) = book.get("figure$h", -56f, -164f, 66f, 10f, stained = false) {
        c.scale(.9f, .9f)
        fun lay(s: Sprite, x: Float, y: Float) = c.drawBitmap(s.bmp, null, android.graphics.RectF(x + s.left, y + s.top, x + s.left + s.w, y + s.top + s.h), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        for (q in listOf(-6f, 6f)) lay(leg, q, -34f)
        lay(arm, -11f, -65f); lay(this@Blocks.coat(h), 0f, -32f); lay(arm, 11f, -65f); lay(this@Blocks.helmet(h), 0f, -66f)
    }
    /** What a worn thing looks like on, drawn over the coat. */
    fun worn(i: Item) = when (i) {
        Item.OILSKIN -> oilskin
        Item.SHELL_ARMOUR, Item.CLOAK, Item.SHIELD, Item.BOOTS -> book.get("worn$i", -34f, -48f, 36f, 22f) { worn(i) }
        else -> null
    }
    private val helmetPim = book.get("helmet", -44f, -78f, 46f, 10f) {
        limb(Ink.WOOD, 4f, -4f, -56f, -7f, -64f, -3f, -72f, 3f); slab(Ink.WOOD, -9f, -70f, 3f, -74f, 4f, -70f, -8f, -66f, shade = 0f, out = 1.4f)
        blob(Ink.BRASS, -29f, 3f, -35f, -20f, -28f, -48f, -6f, -61f, 18f, -56f, 33f, -34f, 32f, -10f, 30f, 3f, 0f, 6f, shade = .75f, out = 2.8f)
        slab(Ink.WOOD, -33f, -4f, 0f, -1f, 33f, -5f, 35f, 3f, 1f, 7f, -35f, 4f, shade = .5f, out = 1.9f)
        for (x in -2..2) dot(Ink.LINE, x * 12.5f, 1.4f, 1.3f)
        oval(Ink.WOOD, 7f, -28f, 20f, 19f, .5f, 2.2f); oval(Ink.LINE, 7f, -28f, 15.5f, 14.5f, 0f, 0f)
        for (i in 0..5) { val a = i * 1.047f + .3f; dot(Ink.LINE, 7f + kotlin.math.cos(a) * 18.4f, -28f + sin(a) * 17.4f, 1.1f) }
        scratch(-24f, -40f, -17f, -33f, 1.2f); scratch(-17f, -33f, -21f, -27f, 1f) // a dent it does not talk about
    }

    // ---- beasts ----

    fun beast(b: Beast, awake: Boolean): Sprite { val o = edges(b); return book.get(nameOf(b, awake), o[0], o[1], o[2], o[3]) { creature(b, awake) } }

    /** The same creature in pieces, so its legs can walk and its jaws can open. */
    fun rig(b: Beast, awake: Boolean): Rig { val o = edges(b); return book.rig(nameOf(b, awake), o[0], o[1], o[2], o[3]) { creature(b, awake) } }

    private fun nameOf(b: Beast, awake: Boolean) = if (b in OLDEST) "$b" else "$b$awake"
    private fun edges(b: Beast) = when (b) {
        Beast.SKITTER -> floatArrayOf(-40f, -48f, 42f, 14f)
        Beast.PINCHER -> floatArrayOf(-80f, -86f, 82f, 18f)
        Beast.BOATBACK -> floatArrayOf(-104f, -148f, 112f, 22f)
        Beast.JELLY -> floatArrayOf(-38f, -92f, 40f, 6f)
        Beast.ANGLER -> floatArrayOf(-98f, -112f, 82f, 14f)
        else -> Props.bounds(b)
    }
    private fun Pen.creature(b: Beast, awake: Boolean) = when (b) {
        Beast.SKITTER -> skitter(); Beast.PINCHER -> pincher(); Beast.BOATBACK -> boatback(); Beast.JELLY -> moonJelly(); Beast.ANGLER -> angler()
        else -> beast(b, awake)
    }
    private fun Pen.skitter() {
        for (s in listOf(-1f, 1f)) for (i in 0..2) joint(s * 8f, -11f, Move.STEP, 17f, i * 2.1f + s) { limb(Ink.RUST, 3f, s * 8f, -11f, s * (20f + i * 3), -27f + i * 7, s * (25f + i * 4), -10f + i * 5, 2f, out = 1.2f); limb(Ink.RUST, 2f, s * (25f + i * 4), -10f + i * 5, s * (25f + i * 4), 0f + i * 3, s * (21f + i * 4), 6f + i * 2, .8f, out = 1.1f) }
        slab(Ink.RUST, -15f, -9f, -18f, -18f, -9f, -26f, 0f, -24f, 9f, -27f, 18f, -18f, 14f, -8f, 0f, -3f, shade = .7f, out = 2f)
        for (s in listOf(-6f, 7f)) joint(s, -23f, Move.TRAIL, 8f, s) { limb(Ink.RUST, 2f, s, -23f, s * 1.5f, -31f, s * 1.1f, -38f, 1.2f, out = 1f); oval(Ink.BONE, s * 1.1f, -40f, 4f, 4.4f, 0f, 1.4f); dot(Ink.LINE, s * 1.1f + .8f, -39.6f, 1.3f) }
    }
    private fun Pen.pincher() {
        for (s in listOf(-1f, 1f)) for (i in 0..2) joint(s * 15f, -18f, Move.STEP, 11f, i * 2.1f + s) { limb(Ink.PLUM, 6f, s * 15f, -18f, s * (34f + i * 5), -48f + i * 11, s * (45f + i * 6), -20f + i * 6, 3.4f); limb(Ink.PLUM, 3.6f, s * (45f + i * 6), -20f + i * 6, s * (46f + i * 7), -4f + i * 3, s * (39f + i * 7), 8f + i * 2, 1f) }
        slab(Ink.PLUM, -28f, -6f, -37f, -24f, -29f, -37f, -26f, -57f, -17f, -43f, -9f, -68f, 0f, -47f, 11f, -66f, 17f, -44f, 28f, -55f, 30f, -35f, 38f, -23f, 28f, -5f, 0f, 3f, shade = .85f, out = 2.6f)
        oval(Ink.BONE, 6f, -25f, 6f, 4.6f, 0f, 1.6f); oval(Ink.BONE, 22f, -25f, 5.4f, 4.4f, 0f, 1.6f); dot(Ink.LINE, 8f, -24f, 1.5f); dot(Ink.LINE, 23f, -24f, 1.5f)
        scratch(-3f, -34f, 13f, -28f, 2.2f); scratch(30f, -34f, 16f, -28f, 2.2f)
        for (i in 0..4) slab(Ink.BONE, 1f + i * 5.6f, -13f, 4f + i * 5.6f, -4f, 6f + i * 5.6f, -13f, shade = 0f, out = 1f)
        joint(34f, -20f, Move.BITE, -34f, front = true) { slab(Ink.RUST, 32f, -18f, 38f, -44f, 53f, -66f, 53f, -46f, 60f, -42f, 71f, -56f, 68f, -30f, 52f, -16f, shade = .7f) }
        joint(-30f, -22f, Move.BITE, 26f, 1.4f, true) { slab(Ink.RUST, -30f, -18f, -44f, -26f, -58f, -51f, -48f, -42f, -44f, -56f, -36f, -34f, -28f, -28f, shade = .7f) }
    }
    private fun Pen.boatback() {
        for (i in 0..3) joint(-42f + i * 24f, -28f, Move.STEP, 14f, i * 1.7f) { limb(Ink.FLESH, 8f, -42f + i * 24f, -26f, -54f + i * 30f, -36f, -56f + i * 32f, -13f, 5f); limb(Ink.FLESH, 5f, -56f + i * 32f, -13f, -52f + i * 32f, 0f, -60f + i * 32f, 13f, 1.4f) }
        joint(36f, -34f, Move.BITE, -13f) {
            blob(Ink.FLESH, 26f, -20f, 38f, -48f, 66f, -56f, 90f, -38f, 86f, -14f, 66f, -5f, 42f, -9f, shade = .6f)
            for (i in 0..4) limb(Ink.FLESH, 3.4f, 60f + i * 6, -11f, 64f + i * 6, 0f, 59f + i * 7, 7f + (i % 2) * 4, 1f, out = 1.2f) // whiskers
            oval(Ink.BONE, 74f, -37f, 6f, 6.6f, 0f, 1.6f); dot(Ink.LINE, 76f, -35f, 1.6f); scratch(64f, -46f, 82f, -41f, 2.2f); scratch(68f, -29f, 80f, -28f, 1f)
            limb(Ink.FLESH, 3f, 64f, -52f, 74f, -80f, 98f, -84f, .8f, out = 1.2f); limb(Ink.FLESH, 3f, 54f, -52f, 60f, -88f, 80f, -102f, .8f, out = 1.2f)
        }
        slab(Ink.WOOD, -93f, -28f, -84f, -58f, -60f, -92f, -28f, -112f, 6f, -106f, 34f, -84f, 52f, -52f, 63f, -26f, 20f, -20f, -40f, -22f, shade = .8f, out = 2.8f)
        scratch(-82f, -54f, 48f, -50f, 1.6f); scratch(-64f, -80f, 34f, -76f, 1.4f); scratch(-40f, -99f, 14f, -96f, 1.2f)
        slab(Ink.LINE, -22f, -88f, -10f, -91f, -4f, -78f, -18f, -76f, shade = 0f, out = 1f); limb(Ink.WOOD, 6f, -32f, -88f, -14f, -85f, 6f, -82f, 5f)
        limb(Ink.WOOD, 5f, -40f, -106f, -50f, -124f, -47f, -142f, 2f); limb(Ink.WOOD, 3f, -49f, -124f, -58f, -128f, -64f, -138f, 1f)
    }
    private fun Pen.moonJelly() {
        for (i in 0..6) joint(-16f + i * 5.4f, -48f, Move.TRAIL, 13f, i * .9f) { limb(Ink.FLESH, 2.4f, -16f + i * 5.4f, -48f, -26f + i * 9f + (i % 2) * 9, -30f, -21f + i * 7f + j(4f), -4f - (i % 3) * 8, .6f, out = .9f) }
        slab(Ink.GHOST, -27f, -44f, -25f, -62f, -13f, -77f, 0f, -82f, 14f, -77f, 25f, -62f, 28f, -43f, 20f, -50f, 14f, -40f, 7f, -49f, 0f, -39f, -8f, -49f, -15f, -40f, -20f, -50f, shade = .6f)
        for (s in listOf(-9f, 0f, 9f)) oval(Ink.PLUM, s, -63f, 2.6f, 4f, 0f, 1f)
    }
    private fun Pen.angler() {
        joint(-50f, -44f, Move.TRAIL, 15f) { slab(Ink.LINE, -48f, -50f, -70f, -78f, -92f, -90f, -80f, -66f, -90f, -52f, -76f, -44f, -88f, -20f, -64f, -30f, -48f, -36f, shade = 0f) }
        slab(Ink.MOSS, -56f, -44f, -40f, -68f, -30f, -92f, -18f, -78f, -8f, -102f, 6f, -84f, 20f, -98f, 28f, -78f, 50f, -68f, 66f, -46f, 58f, -30f, 40f, -6f, 6f, -3f, -26f, -12f, -48f, -30f, shade = .9f, out = 2.6f)
        slab(Ink.LINE, 0f, -42f, 26f, -52f, 66f, -47f, 60f, -28f, 44f, -9f, 18f, -9f, shade = 0f)
        for (i in 0..6) slab(Ink.BONE, 6f + i * 8.4f, -47f, 10f + i * 8f, -25f + (i % 2) * 6, 11f + i * 8.4f, -48f, shade = 0f, out = .8f)
        joint(12f, -20f, Move.BITE, 6f, front = true) { for (i in 0..5) slab(Ink.BONE, 15f + i * 7f, -9f, 20f + i * 7.4f, -27f - (i % 2) * 5, 20f + i * 7f, -10f, shade = 0f, out = .8f) }
        joint(-13f, -31f, Move.TRAIL, 14f, 1.2f, true) { slab(Ink.PLUM, -18f, -34f, -46f, -8f, -34f, -10f, -36f, 2f, -20f, -9f, -14f, -2f, -6f, -28f, shade = .4f, out = 1.7f) }
        for (i in 0..3) scratch(-36f + i * 10, -58f, -30f + i * 10, -34f, 1f)
    }

    /** Flames, drawn three ways and flicked between. */
    fun flame(i: Int) = book.get("flame$i", -32f, -92f, 34f, 10f, stained = false) {
        val k = i * 7f - 7f
        slab(Ink.EMBER, -17f, 2f, -22f, -14f, -16f, -30f + k, -20f - k * .5f, -46f, -8f, -34f, -3f + k, -76f, 4f, -42f, 14f - k * .5f, -60f, 13f, -32f, 23f, -36f - k, 19f, -12f, 14f, 3f, shade = 0f, out = 1.8f)
        slab(Ink.FLAME, -9f, 1f, -12f, -15f, -5f, -24f, k * .5f, -50f, 4f, -24f, 11f, -28f, 11f, -8f, 7f, 1f, shade = 0f, out = 0f)
        slab(Ink.BONE, -4f, 0f, -5f, -9f, k * .3f, -24f, 5f, -8f, 4f, 0f, shade = 0f, out = 0f)
        for (n in 0..3) scratch(-13f + n * 8, 0f, -11f + n * 8 + k * .4f, -24f - (n % 2) * 9, .9f)
    }

    /** What is left of the fish that used to live here. */
    val bones = book.get("bones", -46f, -22f, 46f, 22f, stained = false) {
        key = Ink.GHOST
        scratch(-34f, 0f, 24f, 0f, 1.6f, key)
        for (i in 0..6) { val x = -24f + i * 6.4f; val r = 6f + 7f * sin(i * .5f); scratch(x + 3, 0f, x - 3, -r, .9f, key); scratch(x + 3, 0f, x - 3, r, .9f, key) }
        for (s in listOf(-1f, 1f)) { scratch(-32f, 0f, -44f, s * 13f, 1.2f, key); scratch(-32f, 0f, -41f, s * 6f, 1f, key) }
        scratch(20f, -11f, 43f, 1f, 1.4f, key); scratch(20f, 11f, 43f, 2f, 1.4f, key); scratch(20f, -12f, 19f, 12f, 1.2f, key); dot(key, 28f, -2f, 2f)
    }

    /** Scribbles on the ground itself: ripples, tufts, dead coral, nails, cracks. */
    fun litter(b: Biome, v: Int) = book.get("litter$b$v", -50f, -34f, 50f, 34f, stained = false) {
        val dark = 0x8A1D1510.toInt(); val pale = 0x46E6D6AE
        fun x() = j(40f)
        fun y() = j(24f)
        when (b) {
            Biome.SAND -> repeat(5) { val x = x(); val y = y(); scratch(x - 13, y, x, y - 3.5f, .9f, dark); scratch(x, y - 3.5f, x + 14, y + 1, .8f, dark); scratch(x - 8, y + 4, x + 7, y + 2, .8f, pale) }
            Biome.KELP -> repeat(7) { val x = x(); val y = y(); for (k in -2..2) scratch(x + k * 1.5f, y, x + k * 4f, y - 11 + kotlin.math.abs(k) * 2, .9f, dark) }
            Biome.CORAL -> { repeat(3) { val x = x(); val y = y(); scratch(x, y, x + 2, y - 16, 1.4f, dark); scratch(x + 1, y - 7, x + 9, y - 14, 1.1f, dark); scratch(x + 1, y - 5, x - 7, y - 11, 1.1f, dark) }; repeat(9) { dot(dark, x(), y(), .8f + rndDot(it)) } }
            Biome.WRECKS -> { repeat(4) { val x = x(); val y = y(); scratch(x - 16, y + 3, x + 16, y - 3, 1.1f, dark); scratch(x - 11, y + 7, x + 13, y + 2, .8f, dark) }; repeat(4) { val x = x(); val y = y(); scratch(x, y, x + 6, y - 7, 1.2f, dark) } }
            Biome.SALT -> repeat(3) { val x = x() * .7f; val y = y() * .7f; scratch(x, y, x + 19, y + 7, 1.1f, dark); scratch(x, y, x - 13, y + 9, 1f, dark); scratch(x, y, x - 3, y - 15, 1f, dark); scratch(x + 19, y + 7, x + 25, y - 1, .8f, dark); scratch(x + 2, y + 3, x + 18, y + 10, .8f, pale) }
            Biome.CAVE -> { repeat(4) { val x = x(); val y = y(); scratch(x - 14, y + 4, x + 3, y - 3, 1.4f, dark); scratch(x + 3, y - 3, x + 15, y + 5, 1f, dark) }; repeat(6) { dot(dark, x(), y(), 1f + rndDot(it)) } }
            Biome.GLOWBED -> repeat(6) { val x = x(); val y = y(); scratch(x, y, x + 2, y - 8, .9f, dark); dot(0x5AC9CDB0, x + 2, y - 9, 1.6f); dot(0x3CC9CDB0, x + 9, y - 2, 1f) }
            Biome.TRENCH -> repeat(4) { val x = x(); val y = y(); scratch(x - 18, y, x + 18, y + 2, 1.2f, 0x663F352A) }
        }
        repeat(6) { scratch(x(), y(), x() * .2f + j(30f), y(), .35f, 0x331D1510) }
    }

    /** A shadow is only ever a scribble. */
    val scribble = book.get("scribble", -56f, -22f, 56f, 22f, stained = false) {
        repeat(26) { val y = -14f + it * 1.15f; val w = 48f * kotlin.math.sqrt(1 - (y / 16f) * (y / 16f)); scratch(-w + j(7f), y + 2, w + j(7f), y - 2, 1.1f, 0x780F0B08) }
    }

    /**
     * One torn-edged clump of ground, as a mask to be tinted; [fringe] is the scratchy rim round it.
     * [thin] ink is thinned in the mask itself, since a warped picture ignores how see-through its paint is.
     */
    fun clump(v: Int, fringe: Boolean, thin: Boolean = false): android.graphics.Bitmap = clumps.getOrPut(v * 4 + (if (fringe) 1 else 0) + if (thin) 2 else 0) {
        book.get("clump$v$fringe$thin", -CLUMP_W, -CLUMP_H, CLUMP_W, CLUMP_H, stained = false) {
            val n = 46
            fun r(i: Int) = 78f + 13f * (World.noise((i % n) * .45f, v * 9f, 5) - .5f) + 7f * (World.hash(i % n, v, 9) - .5f)
            fun px(i: Int, q: Float) = kotlin.math.cos(i * World.TAU / n) * q
            fun py(i: Int, q: Float) = sin(i * World.TAU / n) * q * Scene.TILT
            if (!fringe) c.drawPath(android.graphics.Path().apply { moveTo(px(0, r(0)), py(0, r(0))); for (i in 1 until n) lineTo(px(i, r(i)), py(i, r(i))); close() }, android.graphics.Paint(1))
            else for (i in 0 until n * 3) { val k = i / 3; val a = i * World.TAU / (n * 3); val q = r(k) - 6
                val out = q + 9 + World.hash(i, v, 13) * 11
                val turn = a + (World.hash(i, v, 14) - .3f) * .11f
                scratch(kotlin.math.cos(a) * q, sin(a) * q * Scene.TILT, kotlin.math.cos(turn) * out, sin(turn) * out * Scene.TILT, 1.5f, if (thin) 0xB8000000.toInt() else Ink.LINE)
            }
        }.bmp.extractAlpha()
    }
    private val clumps = java.util.concurrent.ConcurrentHashMap<Int, android.graphics.Bitmap>()

    private fun rndDot(i: Int) = (i % 4) * .5f

    /** Draws everything ahead of time, so nothing stutters when it first comes into view. */
    fun warm() {
        for (v in 0..4) { clump(v, true); clump(v, true, true); clump(v, false) }
        for (b in Biome.entries) for (v in 0..3) litter(b, v)
        for (v in 0..2) {
            flame(v)
            for (k in Kind.entries) if (v == 0 || k in VARIED || !k.built) { val t = Thing(k, 0f, 0f, v); thing(t)?.ready(); t.regrow = 1f; thing(t)?.ready(); t.count = 1; thing(t)?.ready(); t.regrow = 0f; thing(t)?.ready() }
        }
        for (i in Item.entries) item(i)
        for (b in Beast.entries) for (a in listOf(false, true)) { beast(b, a).ready(); rig(b, a).let { g -> g.body.relief; g.parts.forEach { it.relief } } }
        for (h in Hero.entries) { helmet(h).ready(); coat(h).ready(); figure(h).cast }
        for (w in Item.entries) worn(w)
    }

    // ---- item pictures, drawn in a 48-unit square around (0,0) ----

    fun item(i: Item) = book.get("item$i", -26f, -26f, 26f, 26f) {
        when (i) {
            Item.TIMBER -> { limb(Ink.WOOD, 10f, -18f, 14f, -4f, 0f, 17f, -9f, 5f); limb(Ink.WOOD, 6f, 0f, 2f, 0f, -10f, 7f, -20f, 2f) }
            Item.FIBRE -> { for (k in -3..3) limb(when (k and 1) { 0 -> Ink.LICHEN; else -> Ink.PAPER }, 4.4f, k * 1.6f, 20f, k * 2f, -4f, k * 6f, -19f + kotlin.math.abs(k) * 3, .8f, out = 1.3f); limb(Ink.WOOD, 4f, -8f, 8f, 0f, 12f, 8f, 7f, 4f, out = 1.3f) }
            Item.SHELL -> { c.scale(1.35f, 1.35f); razor(0f, 9f, 16f) }
            Item.STONE -> { slab(Ink.SLATE, -18f, 13f, -19f, -4f, -8f, -11f, -4f, -20f, 9f, -14f, 12f, -3f, 20f, 5f, 15f, 15f, 0f, 18f, shade = .7f); scratch(-3f, -14f, -7f, 8f, 1.2f) }
            Item.SCRAP -> { limb(Ink.SLATE, 6f, -17f, 17f, -15f, -4f, -9f, -20f, 4f); cog(4f, 4f, 14f) }
            Item.JELLY -> { for (k in -2..2) limb(Ink.FLESH, 2.6f, k * 5f, 2f, k * 8f, 10f, k * 5f + j(3f), 20f, .8f, out = 1f); slab(Ink.GHOST, -17f, 4f, -15f, -9f, -5f, -19f, 6f, -19f, 15f, -9f, 17f, 4f, 9f, 0f, 3f, 7f, -4f, 0f, -10f, 6f, shade = .6f); for (k in -1..1) dot(Ink.PLUM, k * 6f, -8f, 2f) }
            Item.HIDE -> { slab(Ink.PLUM, -20f, -18f, -10f, -13f, 0f, -16f, 10f, -13f, 19f, -19f, 14f, -4f, 20f, 16f, 8f, 13f, 0f, 19f, -9f, 13f, -19f, 18f, -13f, 0f, shade = .7f); scratch(-8f, -6f, 6f, 6f, 1.1f, Ink.FLESH) }
            Item.PEARL -> { oval(Ink.BONE, 0f, 0f, 13f, 13f, .7f); scratch(-7f, 0f, -2f, -8f, 1.4f, Ink.FLESH) }
            Item.LENS -> { oval(Ink.BRASS, 0f, 0f, 19f, 19f, .7f); oval(Ink.GHOST, 0f, 0f, 13f, 13f, .3f, 1.7f); scratch(-7f, 2f, 1f, -8f, 1.7f, Ink.BONE) }
            Item.GRAPES, Item.TOASTED -> { limb(Ink.MOSS, 3f, 0f, -8f, 0f, -16f, 8f, -22f, 1.2f); for ((x, y) in listOf(-9f to -5f, 1f to -7f, 10f to -3f, -5f to 5f, 6f to 6f, 0f to 15f)) { oval(if (i == Item.GRAPES) Ink.RUST else Ink.WOOD, x, y, 6f, 6.6f, .5f, 1.8f); dot(Ink.PAPER, x - 2, y - 2, 1.1f) } }
            Item.MEAT, Item.ROAST -> { slab(if (i == Item.MEAT) Ink.FLESH else Ink.WOOD, -19f, 7f, -16f, -9f, -5f, -18f, 5f, -14f, 6f, -5f, 14f, -7f, 20f, -16f, 20f, 3f, 8f, 14f, -8f, 17f, shade = .6f); scratch(-10f, 2f, 3f, -4f, 1.3f, Ink.BONE); if (i == Item.ROAST) for (k in 0..2) scratch(-12f + k * 7, 10f, -5f + k * 7, -6f, 1.5f) }
            Item.CHOWDER -> { blob(Ink.WOOD, -21f, -2f, -16f, 17f, 16f, 17f, 21f, -2f, 0f, 2f, shade = .7f); oval(Ink.PAPER, 0f, -3f, 19f, 5.4f, .3f, 1.7f); dot(Ink.RUST, -6f, -4f, 2.4f); dot(Ink.LICHEN, 5f, -2f, 2f); scratch(4f, -10f, 8f, -23f, 1.1f); scratch(-4f, -11f, -7f, -22f, 1.1f) }
            Item.HATCHET -> { limb(Ink.WOOD, 6f, -14f, 20f, -4f, 4f, 7f, -17f, 4f); slab(Ink.BONE, 0f, -14f, 7f, -23f, 20f, -17f, 21f, 0f, 12f, 3f, 8f, -5f, shade = .6f); scratch(0f, -10f, 9f, -6f, 1.5f, Ink.RUST) }
            Item.PICK -> { limb(Ink.WOOD, 6f, -13f, 20f, -3f, 4f, 5f, -14f, 4f); slab(Ink.BONE, -21f, -6f, -10f, -19f, 5f, -20f, 17f, -11f, 21f, 8f, 11f, -5f, 2f, -10f, -8f, -11f, shade = .6f); scratch(-1f, -18f, 7f, -10f, 1.5f, Ink.RUST) }
            Item.HARPOON -> { limb(Ink.WOOD, 5f, -20f, 21f, -2f, 0f, 9f, -9f, 3.4f); slab(Ink.BONE, 3f, -8f, 6f, -17f, 21f, -22f, 15f, -6f, 8f, -2f, 9f, -8f, shade = .5f, out = 1.8f); for (k in 0..2) scratch(1f + k * 2, -7f + -k * 2, 6f + k * 2, -1f - k * 2, 1.2f, Ink.RUST) }
            Item.LANTERN -> { limb(Ink.LINE, 2f, -9f, -9f, 0f, -30f, 9f, -9f, 2f, out = 1f); slab(Ink.GHOST, -10f, -8f, 9f, -10f, 13f, 13f, -13f, 13f, shade = .3f); oval(Ink.FLAME, 0f, 3f, 4.6f, 6.4f, 0f, 1.2f); slab(Ink.BRASS, -14f, 12f, 15f, 11f, 13f, 20f, -13f, 20f); slab(Ink.BRASS, -12f, -8f, 11f, -10f, 7f, -15f, -8f, -14f, out = 1.7f) }
            Item.OILSKIN -> { slab(Ink.PLUM, -8f, -19f, 9f, -19f, 22f, 2f, 14f, 7f, 14f, 20f, 7f, 16f, 0f, 21f, -7f, 16f, -14f, 20f, -13f, 5f, -22f, 1f, shade = .7f); for (k in 0..2) dot(Ink.BRASS, 1f, -8f + k * 9, 1.7f) }
            Item.DRIFTFIRE -> { slab(Ink.EMBER, -10f, 9f, -13f, -5f, -7f, -9f, -2f, -24f, 4f, -9f, 11f, -13f, 11f, 8f, shade = 0f, out = 1.7f); slab(Ink.FLAME, -4f, 7f, -5f, -2f, 0f, -11f, 5f, 0f, 4f, 7f, shade = 0f, out = 0f); limb(Ink.WOOD, 7f, -19f, 19f, 0f, 13f, 17f, 6f, 4f); limb(Ink.WOOD, 7f, 19f, 19f, 0f, 14f, -17f, 7f, 4f) }
            Item.POT -> { c.scale(.56f, .56f); c.translate(0f, 30f); pot() }
            Item.TENT -> { limb(Ink.WOOD, 3f, 0f, -14f, 1f, -20f, 5f, -25f, 1.6f, out = 1.2f); slab(Ink.MOSS, -21f, 17f, -13f, -2f, -8f, -14f, 0f, -21f, 8f, -12f, 14f, 0f, 21f, 16f, 10f, 14f, 0f, 19f, -10f, 14f, shade = .7f); slab(Ink.LINE, -5f, 16f, -4f, 3f, 0f, -6f, 5f, 4f, 7f, 16f, shade = 0f) }
            else -> gear(i)
        }
    }

    companion object {
        const val PHOTO = "sunny.webp"
        /** Off while pictures are taken for the repository. */
        internal var photographs = true
        /** Kinds drawn three different ways. */
        private val VARIED = setOf(Kind.BONES, Kind.CORAL_TREE, Kind.SEA_KALE, Kind.SALT_CRUST, Kind.SEA_GLASS, Kind.GLOWCAP, Kind.CLAY_BED)
        /** Beasts that look the same awake or not. */
        private val OLDEST = setOf(Beast.SKITTER, Beast.PINCHER, Beast.BOATBACK, Beast.JELLY, Beast.ANGLER)
        const val CLUMP_W = 106f
        const val CLUMP_H = 80f
    }
}
