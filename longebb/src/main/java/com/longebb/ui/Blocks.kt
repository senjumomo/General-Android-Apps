package com.longebb.ui

import com.longebb.game.Item
import com.longebb.game.Kind
import com.longebb.game.Thing

/** Every printed block. Units are world units; (0,0) is where the thing touches the ground. */
class Blocks(scale: Float) {
    private val shop = PrintShop(scale)

    fun thing(t: Thing): Sprite? = when (t.kind) {
        Kind.MAST_KELP -> if (t.regrow > 0) stump() else kelp(t.variant)
        Kind.EELGRASS -> grass(t.regrow > 0, t.variant)
        Kind.GRAPES -> grapes(t.regrow > 0)
        Kind.DRIFTWOOD -> shop.get("driftwood${t.variant}", -36f, -26f, 38f, 12f) {
            val s = if (t.variant == 1) -1f else 1f
            limb(Ink.WOOD, 8f, -26f * s, 0f, 0f, -12f, 26f * s, -6f)
            limb(Ink.WOOD, 5f, 4f * s, -8f, 10f * s, -16f, 17f * s, -19f)
            gouge(-18f * s, -3f, 14f * s, -8f, 1.6f, Ink.PAPER)
        }
        Kind.SHELLS -> shop.get("shells", -28f, -24f, 30f, 12f) { razor(-8f, 0f, -24f); razor(12f, 2f, 30f) }
        Kind.SCRAP_HEAP -> shop.get("scrap", -34f, -34f, 36f, 14f) {
            slab(Ink.SLATE, -26f, 4f, -22f, -14f, 4f, -18f, 8f, 4f)
            oval(Ink.MUSTARD, 12f, -8f, 13f, 13f); dot(Ink.LINE, 12f, -8f, 5f)
            limb(Ink.CORAL, 5f, -20f, 6f, -4f, -2f, 0f, -28f)
        }
        Kind.BOULDER -> shop.get("boulder${t.variant}", -50f, -76f, 52f, 18f) {
            val k = t.variant * 5f
            slab(Ink.SLATE, -40f, 6f, -44f, -20f, -26f + k, -48f, -6f, -62f + k, 18f, -52f, 36f, -30f - k, 42f, 4f, 10f, 12f)
            slab(Ink.PAPER, -26f + k, -48f, -6f, -62f + k, 18f, -52f, 2f, -40f, shade = 0f, out = 2.2f)
            gouge(-6f, -40f, -12f, -6f, 2.4f, Ink.LINE); gouge(18f, -48f, 24f, -10f, 2.4f, Ink.LINE)
            slab(Ink.PAPER, 30f, 8f, 34f, -8f, 44f, -2f, 46f, 10f, shade = .2f, out = 2.6f)
        }
        Kind.WRECK -> wreck(t.variant)
        Kind.CLAM -> shop.get("clam", -46f, -54f, 48f, 16f) {
            blob(Ink.PLUM, -38f, 2f, -40f, -22f, -14f, -30f, 16f, -30f, 40f, -20f, 38f, 4f, 0f, 12f)
            oval(Ink.PAPER, 0f, -24f, 7f, 7f, out = 2.4f)
            slab(Ink.ROSE, -42f, -22f, -36f, -40f, -20f, -46f, -4f, -50f, 14f, -47f, 30f, -42f, 42f, -22f, 28f, -30f, 16f, -24f, 2f, -32f, -12f, -25f, -26f, -31f)
            for (i in -2..2) gouge(i * 5f, -46f, i * 14f, -30f, 1.8f, Ink.LINE)
            for (i in -2..2) gouge(i * 6f, 8f, i * 15f, -14f, 1.8f, Ink.LINE)
        }
        Kind.FIRE -> shop.get("firebed", -36f, -22f, 38f, 18f) {
            for (i in 0..5) oval(Ink.SLATE, -26f + i * 10.5f, 5f + (i % 2) * 5f, 8f, 6f, .3f, 2.6f)
            limb(Ink.WOOD, 7f, -20f, 0f, 0f, -8f, 18f, -12f); limb(Ink.WOOD, 7f, 20f, 0f, 0f, -6f, -16f, -13f)
        }
        Kind.POT -> shop.get("pot", -38f, -66f, 40f, 16f) { pot() }
        Kind.TENT -> shop.get("tent", -74f, -122f, 76f, 20f) {
            blob(Ink.TEAL, -62f, 8f, -56f, -40f, -34f, -92f, 0f, -108f, 34f, -92f, 56f, -40f, 62f, 8f, 0f, 14f)
            blob(Ink.LINE, -16f, 10f, -18f, -30f, 0f, -52f, 18f, -30f, 18f, 10f, shade = 0f)
            for (s in listOf(-1f, 1f)) { gouge(s * 8f, -98f, s * 40f, -10f, 3f, Ink.MINT); gouge(s * 4f, -96f, s * 26f, -46f, 2.4f, Ink.PAPER) }
            slab(Ink.MUSTARD, -62f, -4f, 62f, -4f, 64f, 8f, -64f, 8f, shade = .2f)
            oval(Ink.CORAL, 0f, -108f, 9f, 9f)
        }
        Kind.LIGHTHOUSE, Kind.DROP -> null
    }

    private fun Lino.razor(x: Float, y: Float, a: Float) {
        c.save(); c.translate(x, y); c.rotate(a)
        blob(Ink.PAPER, -8f, 5f, -9f, -14f, 0f, -22f, 9f, -14f, 8f, 5f, shade = .4f, out = 2.8f)
        for (i in -1..1) gouge(0f, 3f, i * 5f, -13f, 1.3f, Ink.CORAL)
        c.restore()
    }

    private fun Lino.pot() {
        slab(Ink.WOOD, -26f, 12f, -20f, -4f, -12f, -4f, -16f, 12f, shade = 0f); slab(Ink.WOOD, 26f, 12f, 20f, -4f, 12f, -4f, 16f, 12f, shade = 0f)
        blob(Ink.SLATE, -28f, -34f, -34f, -14f, -16f, 4f, 16f, 4f, 34f, -14f, 28f, -34f)
        oval(Ink.MUSTARD, 0f, -34f, 28f, 8f, 0f)
        dot(Ink.CORAL, -9f, -35f, 4f); dot(Ink.TEAL, 8f, -33f, 4f)
        limb(Ink.WOOD, 4f, 14f, -34f, 20f, -50f, 24f, -58f)
    }

    private fun stump() = shop.get("stump", -28f, -34f, 30f, 14f) {
        blob(Ink.TEAL, -20f, 8f, -12f, -10f, -13f, -26f, 13f, -26f, 12f, -10f, 22f, 8f, 0f, 4f)
        oval(Ink.MINT, 0f, -24f, 12f, 5f, 0f)
        dot(Ink.LINE, 0f, -24f, 2f)
    }

    private fun kelp(v: Int) = shop.get("kelp$v", -84f, -300f, 86f, 18f) {
        val s = if (v == 1) -1f else 1f
        val tall = 206f + v * 12f
        for (i in 0..6) {
            val y = -46f - i * (tall - 52f) / 6.6f
            val side = if (i % 2 == 0) 1f else -1f
            val lean = s * 14f * kotlin.math.sin(y / 48f)
            frond(if (i % 3 == 0) Ink.MINT else Ink.TEAL, lean, y, 64f - i * 4.5f, if (side > 0) -22f + i * 3 else 202f - i * 3, 13f)
        }
        val p = floatArrayOf(-24f, 10f, -9f, -10f, -8f + s * 12, -58f, -7f - s * 12, -120f, -4f + s * 10, -tall, 5f + s * 10, -tall - 6, 6f - s * 10, -120f, 9f + s * 13, -58f, 10f, -10f, 26f, 10f, 4f, 3f)
        blob(Ink.TEAL, *p, shade = .5f)
        for (i in 0..4) {
            val y = -40f - i * 36f; val side = if (i % 2 == 0) -1f else 1f
            oval(Ink.MUSTARD, s * 14f * kotlin.math.sin(y / 48f) + side * 13f, y, 7.5f, 8.5f, .3f, 2.8f)
        }
        frond(Ink.MINT, s * 9f, -tall, 38f, -70f, 9f); frond(Ink.TEAL, s * 9f, -tall, 34f, -122f, 9f)
    }

    private fun grass(cut: Boolean, v: Int) = shop.get("grass$cut$v", -38f, -74f, 40f, 12f) {
        val n = 7
        for (i in 0 until n) {
            val a = (i - 3) * 9f + j(3f)
            val h = if (cut) 13f else 42f + ((i * 37 + v * 13) % 20)
            c.save(); c.translate((i - 3) * 4.4f, 2f); c.rotate(a)
            blob(if (i % 2 == 0) Ink.MINT else Ink.TEAL, -4f, 0f, -5f, -h * .5f, 2f, -h * 1.15f, 5f, -h * .5f, 4f, 0f, shade = 0f, out = 2.6f)
            c.restore()
        }
    }

    private fun grapes(bare: Boolean) = shop.get("grapes$bare", -44f, -66f, 46f, 14f) {
        blob(Ink.TEAL, -34f, 6f, -38f, -22f, -20f, -48f, 6f, -56f, 30f, -44f, 38f, -18f, 32f, 6f, 0f, 10f, shade = .5f)
        for (i in 0..5) gouge(-22f + i * 9, -4f - (i % 2) * 12, -20f + i * 9, -26f - (i % 3) * 7, 2.4f, Ink.MINT)
        if (!bare) for ((x, y) in listOf(-20f to -16f, -10f to -34f, 6f to -44f, 4f to -20f, 20f to -32f, 24f to -12f, -6f to -6f, -27f to -28f)) {
            oval(Ink.CORAL, x, y, 7f, 7f, 0f, 2.6f); dot(Ink.PAPER, x - 2, y - 2, 1.8f)
        }
    }

    private fun wreck(v: Int) = shop.get("wreck$v", -96f, -124f, 98f, 24f) {
        val f = if (v == 1) -1f else 1f
        c.scale(f, 1f)
        for (i in 0..4) limb(Ink.WOOD, 9f, -58f + i * 28f, 6f, -76f + i * 30f, -54f - i * 7, -44f + i * 30f, -88f - i * 5)
        slab(Ink.WOOD, -84f, 12f, -88f, -26f, -30f, -18f, 40f, -22f, 84f, -44f, 78f, 0f, 60f, 16f)
        gouge(-78f, -10f, 70f, -20f, 2.2f, Ink.LINE); gouge(-74f, 3f, 62f, -4f, 2.2f, Ink.LINE)
        slab(Ink.CORAL, 12f, 11f, 9f, -16f, 24f, -19f, 27f, 9f, shade = .2f, out = 2.4f)
        oval(Ink.LINE, -40f, -5f, 8f, 8f, 0f); oval(Ink.MUSTARD, -40f, -5f, 5f, 5f, 0f, 0f)
    }

    /** Four states of repair, from a dark ruin to a working lamp. */
    fun lighthouse(stage: Int) = shop.get("light$stage", -112f, -396f, 114f, 34f) {
        blob(Ink.SLATE, -98f, 16f, -84f, -22f, -40f, -36f, 40f, -36f, 86f, -18f, 98f, 16f, 40f, 28f, -40f, 28f)
        slab(Ink.PAPER, -52f, 0f, -34f, -262f, 34f, -262f, 52f, 0f, 0f, 9f, shade = .42f)
        for (i in 0..2) {
            val y = -50f - i * 82f; val a = 50f + y * .069f; val b = 50f + (y - 38) * .069f
            slab(Ink.CORAL, -a, y, -b, y - 38, b, y - 38, a, y, shade = .45f)
        }
        blob(Ink.LINE, -15f, 6f, -15f, -34f, 0f, -48f, 15f, -34f, 15f, 6f, shade = 0f)
        oval(if (stage > 1) Ink.MUSTARD else Ink.LINE, 0f, -112f, 8f, 11f, 0f); oval(if (stage > 0) Ink.MUSTARD else Ink.LINE, -4f, -192f, 7f, 10f, 0f)
        if (stage == 0) { // the wound in its side
            slab(Ink.LINE, 14f, -150f, 40f, -176f, 38f, -214f, 24f, -204f, 18f, -186f, 4f, -170f, shade = 0f)
            limb(Ink.WOOD, 5f, 4f, -150f, 20f, -176f, 42f, -206f)
        }
        slab(Ink.TEAL, -48f, -258f, -46f, -276f, 46f, -276f, 48f, -258f, shade = .3f)
        slab(when (stage) { 3 -> Ink.MUSTARD; 2 -> Ink.GHOST; else -> Ink.LINE }, -28f, -276f, -26f, -326f, 26f, -326f, 28f, -276f, shade = 0f)
        gouge(-9f, -276f, -9f, -326f, 2.4f, Ink.LINE); gouge(10f, -276f, 10f, -326f, 2.4f, Ink.LINE)
        if (stage < 2) blob(Ink.TEAL, -40f, -318f, -18f, -350f, 10f, -340f, 22f, -318f, shade = .4f)
        else { blob(Ink.TEAL, -40f, -322f, -28f, -352f, 0f, -376f, 28f, -352f, 40f, -322f, 0f, -318f); oval(Ink.MUSTARD, 0f, -372f, 7f, 7f) }
        if (stage == 3) oval(Ink.PAPER, 0f, -301f, 13f, 15f, 0f)
    }

    // ---- the lamplighter: a small person under a very large copper bell ----

    val leg = shop.get("leg", -11f, -4f, 13f, 27f) {
        slab(Ink.PLUM, -5f, 0f, 6f, 0f, 6f, 15f, -5f, 15f, shade = 0f, out = 2.8f)
        blob(Ink.LINE, -7f, 14f, 6f, 13f, 11f, 22f, -7f, 23f, shade = 0f)
    }
    val coat = shop.get("coat", -30f, -46f, 32f, 10f) {
        blob(Ink.PAPER, -20f, 4f, -21f, -16f, -13f, -38f, 13f, -38f, 21f, -16f, 22f, 4f, 0f, 7f, shade = .3f)
        for (y in listOf(-28f, -17f, -6f)) gouge(-19f, y, 20f, y + 1, 3.6f, Ink.TEAL)
        blob(Ink.CORAL, -17f, -32f, -14f, -42f, 14f, -42f, 18f, -32f, 0f, -26f, shade = .2f, out = 2.8f)
        slab(Ink.CORAL, 5f, -31f, 13f, -32f, 17f, -13f, 8f, -12f, shade = .2f, out = 2.6f)
    }
    val oilskin = shop.get("oilskin", -30f, -46f, 32f, 14f) {
        blob(Ink.PLUM, -25f, 8f, -23f, -16f, -13f, -40f, 13f, -40f, 23f, -16f, 26f, 8f, 0f, 11f, shade = .4f)
        for (y in listOf(-26f, -14f, -2f)) dot(Ink.MUSTARD, -2f, y, 2.4f)
    }
    val arm = shop.get("arm", -10f, -6f, 11f, 28f) {
        limb(Ink.PAPER, 8f, 0f, 0f, 2f, 9f, 0f, 16f); oval(Ink.WOOD, 0f, 19f, 5.5f, 5.5f, 0f, 2.6f)
    }
    val helmet = shop.get("helmet", -40f, -66f, 42f, 10f) {
        blob(Ink.MUSTARD, -31f, 2f, -33f, -26f, -20f, -50f, 0f, -55f, 20f, -50f, 33f, -26f, 32f, 2f, 0f, 6f, shade = .34f)
        slab(Ink.TEAL, -33f, -3f, 33f, -3f, 35f, 6f, -35f, 6f, shade = .2f, out = 2.8f)
        for (x in -2..2) dot(Ink.PAPER, x * 12f, 1.5f, 1.8f)
        limb(Ink.WOOD, 5f, 0f, -52f, 1f, -56f, 0f, -60f)
        oval(Ink.WOOD, 7f, -25f, 20f, 18f, 0f); oval(Ink.LINE, 7f, -25f, 14f, 12.5f, 0f, 0f)
        gouge(-3f, -31f, 5f, -36f, 1.6f, Ink.MINT)
    }

    // ---- beasts ----

    val skitter = shop.get("skitter", -30f, -34f, 32f, 12f) {
        for (s in listOf(-1f, 1f)) for (i in 0..2) limb(Ink.CORAL, 3f, s * 9f, -6f, s * (19f + i * 2), -14f + i * 6, s * (18f + i * 3), 3f + i * 2)
        blob(Ink.CORAL, -17f, -4f, -14f, -20f, 0f, -25f, 14f, -20f, 17f, -4f, 0f, 1f)
        for (s in listOf(-6f, 7f)) { limb(Ink.CORAL, 2f, s, -20f, s, -25f, s * 1.1f, -28f); dot(Ink.PAPER, s * 1.1f, -28f, 4f); dot(Ink.LINE, s * 1.1f + 1, -28f, 2f) }
    }
    val pincher = shop.get("pincher", -62f, -66f, 64f, 16f) {
        for (s in listOf(-1f, 1f)) for (i in 0..2) limb(Ink.PLUM, 5f, s * 16f, -10f, s * (32f + i * 3), -26f + i * 9, s * (31f + i * 4), 5f + i * 2)
        blob(Ink.PLUM, -28f, -4f, -30f, -28f, -10f, -40f, 12f, -40f, 31f, -27f, 28f, -4f, 0f, 4f, shade = .45f)
        for (i in -2..2) slab(Ink.PAPER, i * 9f - 4, -36f, i * 9f, -47f, i * 9f + 4, -36f, shade = 0f, out = 2.4f)
        dot(Ink.MUSTARD, 6f, -22f, 5.5f); dot(Ink.MUSTARD, 21f, -22f, 5f); dot(Ink.LINE, 8f, -22f, 2.2f); dot(Ink.LINE, 23f, -22f, 2.2f)
        gouge(3f, -29f, 12f, -26f, 2f, Ink.LINE); gouge(26f, -28f, 17f, -26f, 2f, Ink.LINE)
        blob(Ink.CORAL, 28f, -12f, 34f, -36f, 50f, -44f, 45f, -28f, 58f, -30f, 50f, -8f)
        blob(Ink.CORAL, -30f, -10f, -46f, -14f, -52f, -32f, -42f, -26f, -38f, -36f, -28f, -22f)
    }
    val boatback = shop.get("boatback", -88f, -116f, 92f, 20f) {
        for (i in 0..3) limb(Ink.ROSE, 9f, -40f + i * 24f, -14f, -48f + i * 28f, -10f, -48f + i * 29f, 9f)
        blob(Ink.ROSE, 28f, -8f, 34f, -38f, 58f, -46f, 76f, -30f, 70f, -8f, 48f, 0f)
        dot(Ink.LINE, 62f, -28f, 3.4f); gouge(56f, -36f, 68f, -34f, 2f, Ink.LINE); gouge(58f, -13f, 72f, -16f, 1.8f, Ink.LINE)
        limb(Ink.ROSE, 3f, 60f, -42f, 68f, -56f, 78f, -58f); limb(Ink.ROSE, 3f, 52f, -44f, 56f, -60f, 64f, -68f)
        blob(Ink.WOOD, -80f, -20f, -66f, -66f, -30f, -92f, 14f, -88f, 44f, -58f, 54f, -20f, 0f, -12f, shade = .4f)
        gouge(-62f, -46f, 40f, -44f, 2.4f, Ink.LINE); gouge(-50f, -66f, 28f, -66f, 2.4f, Ink.LINE)
        slab(Ink.TEAL, -78f, -28f, 53f, -28f, 55f, -17f, -80f, -17f, shade = .2f)
        limb(Ink.WOOD, 5f, -24f, -86f, -30f, -96f, -42f, -108f)
    }
    val moonJelly = shop.get("mjelly", -30f, -80f, 32f, 4f) {
        for (i in 0..4) limb(Ink.ROSE, 2.5f, -14f + i * 7f, -42f, -20f + i * 9f + (i % 2) * 8, -24f, -13f + i * 7f, -7f - (i % 2) * 9)
        blob(Ink.GHOST, -24f, -40f, -22f, -60f, 0f, -72f, 22f, -60f, 25f, -40f, 12f, -45f, 0f, -39f, -12f, -45f, shade = .25f)
        for (s in listOf(-8f, 0f, 8f)) dot(Ink.CORAL, s, -54f, 3f)
    }
    val angler = shop.get("angler", -78f, -98f, 72f, 10f) {
        blob(Ink.LINE, -48f, -44f, -74f, -72f, -68f, -44f, -74f, -18f, shade = 0f)
        blob(Ink.TEAL, -52f, -42f, -30f, -76f, 14f, -84f, 48f, -62f, 60f, -36f, 30f, -8f, -14f, -8f, -44f, -26f, shade = .55f)
        blob(Ink.LINE, 8f, -40f, 34f, -44f, 62f, -40f, 48f, -14f, 22f, -14f, shade = 0f)
        for (i in 0..4) slab(Ink.PAPER, 13f + i * 9.5f, -42f, 17f + i * 9.5f, -29f, 21f + i * 9.5f, -42f, shade = 0f, out = 0f)
        for (i in 0..3) slab(Ink.PAPER, 17f + i * 9f, -14f, 21f + i * 9f, -26f, 25f + i * 9f, -15f, shade = 0f, out = 0f)
        blob(Ink.MINT, -18f, -32f, -34f, -8f, -12f, -14f, -2f, -28f, shade = .3f)
    }

    /** Flames are printed fresh three ways and flicked between. */
    fun flame(i: Int) = shop.get("flame$i", -28f, -78f, 28f, 8f) {
        val k = i * 6f - 6f
        blob(Ink.CORAL, -19f, 0f, -20f, -20f, -10f + k, -34f, -5f + k, -60f, 8f, -36f, 18f - k * .5f, -44f, 20f, -14f, 14f, 2f, shade = 0f)
        blob(Ink.MUSTARD, -10f, 0f, -11f, -16f, k * .6f, -40f, 9f, -18f, 9f, 0f, shade = 0f, out = 0f)
        blob(Ink.PAPER, -4f, 0f, -5f, -8f, 1f, -18f, 5f, -8f, 4f, 0f, shade = 0f, out = 0f)
    }

    // ---- item pictures, drawn in a 48-unit square around (0,0) ----

    fun item(i: Item) = shop.get("item$i", -26f, -26f, 26f, 26f) {
        when (i) {
            Item.TIMBER -> { limb(Ink.WOOD, 9f, -16f, 12f, -2f, 2f, 15f, -8f); limb(Ink.WOOD, 6f, 0f, 2f, 0f, -8f, 5f, -15f); gouge(-12f, 9f, 11f, -5f, 1.6f, Ink.PAPER) }
            Item.FIBRE -> for (k in -2..2) { c.save(); c.translate(k * 3f, 17f); c.rotate(k * 13f); blob(if (k % 2 == 0) Ink.MINT else Ink.TEAL, -4f, 0f, -4f, -18f, 1f, -36f, 5f, -18f, 4f, 0f, shade = 0f, out = 2.6f); c.restore() }
            Item.SHELL -> { c.scale(1.35f, 1.35f); razor(0f, 9f, 14f) }
            Item.STONE -> { slab(Ink.SLATE, -18f, 12f, -16f, -8f, -2f, -17f, 14f, -10f, 18f, 10f, 2f, 16f); gouge(-2f, -12f, -4f, 8f, 1.8f, Ink.PAPER) }
            Item.SCRAP -> { oval(Ink.MUSTARD, 3f, 3f, 14f, 14f); dot(Ink.LINE, 3f, 3f, 5.5f); limb(Ink.SLATE, 5f, -17f, 14f, -12f, -4f, -8f, -17f) }
            Item.JELLY -> { blob(Ink.GHOST, -16f, 4f, -14f, -12f, 0f, -19f, 14f, -12f, 16f, 4f, 0f, 2f, shade = .25f); for (k in -1..1) { limb(Ink.ROSE, 2.5f, k * 8f, 5f, k * 11f, 11f, k * 7f, 17f); dot(Ink.CORAL, k * 6f, -6f, 2.4f) } }
            Item.HIDE -> { blob(Ink.PLUM, -18f, -16f, -4f, -11f, 8f, -18f, 18f, -12f, 13f, 2f, 18f, 16f, 2f, 12f, -16f, 18f, -12f, 2f); gouge(-8f, -4f, 6f, 6f, 1.8f, Ink.ROSE) }
            Item.PEARL -> { oval(Ink.PAPER, 0f, 0f, 14f, 14f); gouge(-8f, -2f, -1f, -9f, 2f, Ink.ROSE) }
            Item.LENS -> { oval(Ink.MUSTARD, 0f, 0f, 19f, 19f); oval(Ink.GHOST, 0f, 0f, 13f, 13f, 0f); gouge(-7f, 1f, 1f, -8f, 2.4f, Ink.PAPER); gouge(-2f, 6f, 6f, -3f, 1.8f, Ink.TEAL) }
            Item.GRAPES, Item.TOASTED -> { val col = if (i == Item.GRAPES) Ink.CORAL else Ink.WOOD; limb(Ink.TEAL, 3f, 0f, -8f, 1f, -14f, 6f, -19f); for ((x, y) in listOf(-9f to -5f, 1f to -7f, 10f to -3f, -5f to 4f, 6f to 6f, 0f to 14f)) { oval(col, x, y, 6.5f, 6.5f, 0f, 2.6f); dot(Ink.PAPER, x - 2, y - 2, 1.5f) } }
            Item.MEAT, Item.ROAST -> { blob(if (i == Item.MEAT) Ink.ROSE else Ink.WOOD, -17f, 6f, -14f, -10f, 0f, -16f, 8f, -6f, 18f, -14f, 17f, 4f, 6f, 14f, -8f, 15f); gouge(-8f, 2f, 5f, -4f, 2f, Ink.PAPER); if (i == Item.ROAST) { gouge(-10f, 9f, 4f, 7f, 2f, Ink.LINE); gouge(-10f, -3f, 0f, -8f, 2f, Ink.LINE) } }
            Item.CHOWDER -> { blob(Ink.TEAL, -20f, -2f, -14f, 16f, 14f, 16f, 20f, -2f, 0f, 2f); oval(Ink.MUSTARD, 0f, -3f, 19f, 6f, 0f); dot(Ink.CORAL, -6f, -4f, 3.2f); gouge(4f, -10f, 8f, -21f, 2f, Ink.LINE); gouge(-4f, -11f, -7f, -20f, 2f, Ink.LINE) }
            Item.HATCHET -> { limb(Ink.WOOD, 5f, -13f, 17f, -2f, 2f, 7f, -14f); blob(Ink.PAPER, 0f, -14f, 8f, -21f, 19f, -14f, 18f, 0f, 8f, -3f) }
            Item.PICK -> { limb(Ink.WOOD, 5f, -12f, 18f, -2f, 2f, 5f, -12f); blob(Ink.PAPER, -17f, -10f, -4f, -20f, 10f, -15f, 20f, 3f, 7f, -7f, -4f, -10f) }
            Item.HARPOON -> { limb(Ink.WOOD, 4f, -18f, 18f, 0f, 0f, 9f, -9f); slab(Ink.PAPER, 4f, -11f, 19f, -20f, 12f, -4f, 9f, -9f, shade = .2f, out = 2.8f); gouge(-6f, 9f, 0f, 3f, 3f, Ink.CORAL) }
            Item.LANTERN -> { limb(Ink.WOOD, 3f, -9f, -9f, 0f, -26f, 9f, -9f); slab(Ink.GHOST, -11f, -8f, 11f, -8f, 13f, 13f, -13f, 13f, shade = 0f); oval(Ink.CORAL, 0f, 3f, 5.5f, 6.5f, 0f, 2.4f); slab(Ink.MUSTARD, -14f, 12f, 14f, 12f, 14f, 19f, -14f, 19f, shade = .2f) }
            Item.OILSKIN -> { slab(Ink.PLUM, -9f, -17f, 9f, -17f, 21f, 0f, 13f, 5f, 13f, 18f, -13f, 18f, -13f, 5f, -21f, 0f); for (k in 0..2) dot(Ink.MUSTARD, 0f, -8f + k * 9, 2f) }
            Item.DRIFTFIRE -> { limb(Ink.WOOD, 6f, -16f, 16f, 0f, 12f, 15f, 8f); limb(Ink.WOOD, 6f, 16f, 16f, 0f, 12f, -15f, 8f); blob(Ink.CORAL, -10f, 7f, -11f, -5f, -1f, -21f, 9f, -5f, 10f, 7f, shade = 0f); blob(Ink.MUSTARD, -4f, 6f, -4f, -1f, 0f, -9f, 5f, 0f, 4f, 6f, shade = 0f, out = 0f) }
            Item.POT -> { c.scale(.62f, .62f); c.translate(0f, 24f); pot() }
            Item.TENT -> { blob(Ink.TEAL, -19f, 16f, -14f, -8f, 0f, -20f, 14f, -8f, 19f, 16f); blob(Ink.LINE, -6f, 16f, -5f, 2f, 0f, -4f, 5f, 2f, 6f, 16f, shade = 0f) }
        }
    }
}
