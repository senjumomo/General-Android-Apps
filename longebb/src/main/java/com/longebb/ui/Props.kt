package com.longebb.ui

import com.longebb.game.Beast
import com.longebb.game.Hero
import com.longebb.game.Item
import com.longebb.game.Kind
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** How much paper each of the later drawings needs: left, top, right, bottom. */
internal object Props {
    fun bounds(k: Kind) = when (k) {
        Kind.BONES -> floatArrayOf(-40f, -38f, 42f, 14f)
        Kind.CORAL_TREE -> floatArrayOf(-62f, -122f, 64f, 14f)
        Kind.CLAY_BED, Kind.SALT_CRUST, Kind.OIL_SEEP -> floatArrayOf(-54f, -34f, 56f, 26f)
        Kind.SEA_KALE -> floatArrayOf(-46f, -48f, 48f, 14f)
        Kind.SEA_GLASS -> floatArrayOf(-30f, -34f, 32f, 12f)
        Kind.GLOWCAP -> floatArrayOf(-34f, -62f, 36f, 12f)
        Kind.CAVE_MOUTH -> floatArrayOf(-82f, -70f, 84f, 34f)
        Kind.CAVE_ROPE -> floatArrayOf(-66f, -420f, 68f, 24f)
        Kind.BURIED_CHEST -> floatArrayOf(-46f, -46f, 48f, 20f)
        Kind.SATCHEL -> floatArrayOf(-34f, -58f, 36f, 12f)
        Kind.WHALE -> floatArrayOf(-176f, -176f, 182f, 34f)
        Kind.HEARTH -> floatArrayOf(-54f, -44f, 56f, 26f)
        Kind.LAMP_POST -> floatArrayOf(-26f, -152f, 40f, 14f)
        Kind.GLOW -> floatArrayOf(-34f, -22f, 36f, 22f)
        Kind.RACK -> floatArrayOf(-50f, -92f, 52f, 16f)
        Kind.BARREL -> floatArrayOf(-32f, -70f, 34f, 14f)
        Kind.KELP_BED -> floatArrayOf(-50f, -58f, 52f, 22f)
        Kind.TRAP -> floatArrayOf(-34f, -46f, 36f, 14f)
        Kind.SPIKES -> floatArrayOf(-38f, -34f, 40f, 18f)
        Kind.DECOY -> floatArrayOf(-34f, -104f, 36f, 12f)
        Kind.BENCH -> floatArrayOf(-60f, -84f, 62f, 16f)
        Kind.KILN -> floatArrayOf(-52f, -118f, 54f, 18f)
        Kind.CHEST -> floatArrayOf(-42f, -52f, 44f, 14f)
        Kind.BEDROLL -> floatArrayOf(-54f, -30f, 56f, 20f)
        Kind.WALL -> floatArrayOf(-34f, -84f, 36f, 14f)
        Kind.GATE -> floatArrayOf(-38f, -92f, 40f, 14f)
        Kind.TIDE_BELL -> floatArrayOf(-36f, -112f, 38f, 12f)
        Kind.SIGNPOST -> floatArrayOf(-36f, -96f, 44f, 12f)
        else -> floatArrayOf(-40f, -40f, 40f, 14f)
    }

    fun bounds(b: Beast) = when (b) {
        Beast.EEL -> floatArrayOf(-64f, -66f, 66f, 14f)
        Beast.URCHIN -> floatArrayOf(-44f, -72f, 46f, 14f)
        Beast.HOLLOW -> floatArrayOf(-46f, -138f, 50f, 12f)
        Beast.MIMIC -> floatArrayOf(-58f, -96f, 60f, 18f)
        Beast.MITE -> floatArrayOf(-18f, -26f, 20f, 8f)
        Beast.TOLLER -> floatArrayOf(-154f, -300f, 158f, 30f)
        else -> floatArrayOf(-150f, -196f, 142f, 24f)
    }
}

internal fun Pen.bell(x: Float, y: Float, r: Float) {
    slab(Ink.BRASS, x - r, y + r * .7f, x - r * .7f, y, x - r * .5f, y - r * .8f, x, y - r * 1.05f, x + r * .5f, y - r * .8f, x + r * .7f, y, x + r * 1.05f, y + r * .7f, shade = .7f, out = 1.8f)
    dot(Ink.LINE, x, y + r * .85f, r * .24f)
}

private fun Pen.stake(x: Float, y: Float, tall: Float, fat: Float, lean: Float, color: Int = Ink.WOOD) =
    slab(color, x - fat / 2, y, x - fat / 2 + lean, y - tall + fat, x + lean + fat * .1f, y - tall - 2, x + fat / 2 + lean, y - tall + fat, x + fat / 2, y, shade = .6f, out = 1.8f)

private fun Pen.lash(x: Float, y: Float, w: Float) { for (k in -1..1) scratch(x - w, y + k * 2.4f, x + w, y + k * 2.4f - 1.5f, 1.3f, Ink.PAPER) }

private fun Pen.sprig(x: Float, y: Float, a: Float, len: Float, w: Float, deep: Int) {
    val x1 = x + cos(a) * len; val y1 = y + sin(a) * len
    limb(if (deep % 2 == 0) Ink.FLESH else Ink.RUST, w, x, y, (x + x1) / 2 + j(5f), (y + y1) / 2 + j(5f), x1, y1, w * .6f, out = 1.6f)
    if (deep == 0) { dot(Ink.BONE, x1, y1, w * .3f); return }
    sprig(x1, y1, a - .45f + j(.15f), len * .72f, w * .62f, deep - 1); sprig(x1, y1, a + .5f + j(.15f), len * .68f, w * .6f, deep - 1)
}

/** Everything that stands on the seabed, after the first few. [state] 0 is whole, 1 spent or empty. */
internal fun Pen.prop(k: Kind, state: Int, v: Int) {
    when (k) {
        Kind.BONES -> {
            for (i in 0..4) limb(Ink.BONE, 4f, -26f + i * 9, 5f, -32f + i * 9, -10f, -20f + i * 9, -24f + abs(i - 2) * 4 - v * 2, 1.2f, shade = .3f, out = 1.4f)
            blob(Ink.BONE, 12f, 4f, 10f, -12f, 24f, -18f, 36f, -8f, 34f, 5f, 22f, 8f, shade = .5f, out = 1.9f)
            dot(Ink.LINE, 24f, -8f, 3f); for (i in 0..2) scratch(27f + i * 3, 0f, 28f + i * 3, 6f, .9f)
        }
        Kind.CORAL_TREE -> if (state == 1) {
            limb(Ink.FLESH, 15f, -2f, 8f, -4f, -8f, 3f, -20f, 9f); limb(Ink.FLESH, 7f, 0f, -8f, 9f, -14f, 13f, -23f, 4f); for (i in 0..3) dot(Ink.BONE, -20f + i * 13, 6f, 2f)
        } else {
            limb(Ink.FLESH, 17f, 0f, 9f, -3f, -10f, 2f, -34f, 11f)
            sprig(1f, -32f, -2.35f + v * .1f, 30f, 10f, 2); sprig(2f, -34f, -.85f - v * .1f, 28f, 9f, 2); sprig(2f, -34f, -1.6f, 24f, 8f, 2)
            sprig(-1f, -14f, -2.8f + v * .2f, 20f, 6f, 1)
        }
        Kind.CLAY_BED -> {
            blob(if (state == 1) 0xFF3D352D.toInt() else 0xFF6E675D.toInt(), -46f, 4f, -38f, -14f, -8f, -21f, 24f, -18f, 46f, -5f, 40f, 12f, 8f, 18f, -28f, 15f, shade = .4f, out = 1.5f)
            if (state == 0) { blob(0xFF86807A.toInt(), -26f, 0f, -16f, -11f, 8f, -13f, 22f, -3f, 6f, 6f, -14f, 7f, shade = .3f, out = 1.2f); scratch(-20f, 8f, 18f, 9f, 1f, Ink.BONE); scratch(-8f, -8f, 8f, -9f, 1.2f, Ink.BONE) }
            else for (i in 0..5) scratch(-24f + i * 9, -4f, -28f + i * 10, 9f, 1.2f)
        }
        Kind.SALT_CRUST -> {
            blob(0xFFA09A88.toInt(), -42f, 4f, -30f, -11f, 4f, -15f, 38f, -8f, 44f, 6f, 14f, 13f, -22f, 12f, shade = .2f, out = .8f)
            if (state == 0) for (i in 0..5) { val x = -28f + i * 11 + j(3f); val h = 13f + (i * 7 + v * 5) % 15; slab(Ink.BONE, x - 6, 5f + i % 2 * 4, x - 5, -h * .5f, x + 1, -h, x + 6, -h * .4f, x + 6, 5f + i % 2 * 4, shade = .4f, out = 1.5f) }
        }
        Kind.SEA_KALE -> for (i in 0..8) {
            val a = -90f + (i - 4) * 19f
            if (state == 1) { if (i % 2 == 0) limb(Ink.MOSS, 4f, 0f, 5f, 0f, 0f, (i - 4) * 3f, -9f, 2f, out = 1.2f) } else rag(if (i % 3 == 0) Ink.MOSS else Ink.LICHEN, (i - 4) * 1.5f, 5f, 38f - abs(i - 4) * 2f + v * 2, a, 10f)
        }
        Kind.OIL_SEEP -> {
            blob(if (state == 1) 0xFF3A322A.toInt() else 0xFF120E0C.toInt(), -34f, 3f, -28f, -11f, 2f, -16f, 30f, -9f, 36f, 5f, 10f, 13f, -20f, 12f, shade = 0f, out = 1.6f)
            if (state == 0) { scratch(-18f, -4f, 8f, -8f, 1.6f, Ink.SLATE); scratch(0f, 4f, 20f, 2f, 1.2f, Ink.BRASS); oval(0xFF120E0C.toInt(), 12f, -10f, 5f, 4f, 0f, 1.4f); dot(Ink.SLATE, 11f, -12f, 1.4f) }
        }
        Kind.SEA_GLASS -> if (state == 1) for (i in 0..3) dot(Ink.GHOST, -12f + i * 8, 2f + i % 2 * 4, 1.6f) else {
            for (i in 0..3) { val x = -16f + i * 11; val h = 16f + (i * 11 + v * 7) % 14; slab(0xFF7E8D7C.toInt(), x - 6, 6f, x - 3 + v, -h, x + 7, 5f, shade = .4f, out = 1.6f); scratch(x - 2, 0f, x - 1, -h * .6f, 1f, Ink.BONE) }
        }
        Kind.GLOWCAP -> for (i in 0..3) {
            val x = -20f + i * 13; val h = 20f + (i * 13 + v * 9) % 28
            limb(Ink.PAPER, 5f, x, 7f, x + 3, -h * .5f, x + 1, -h, 3f, out = 1.4f)
            if (state == 0) { slab(Ink.GHOST, x - 11, -h + 2, x - 8, -h - 8, x + 1, -h - 14, x + 10, -h - 7, x + 13, -h + 3, x + 1, -h - 1, shade = .5f, out = 1.8f); dot(Ink.BONE, x - 2, -h - 7, 2f); dot(Ink.BONE, x + 5, -h - 4, 1.4f) }
        }
        Kind.CAVE_MOUTH -> {
            blob(Ink.LINE, -58f, 6f, -48f, -26f, -10f, -40f, 32f, -36f, 60f, -10f, 50f, 18f, 0f, 26f, -40f, 22f, shade = 0f)
            for (i in 0..8) { val a = -3.6f + i * .5f; val x = cos(a) * 60; val y = sin(a) * 34 - 6; slab(Ink.SLATE, x - 14, y + 9, x - 11, y - 8 - i % 3 * 5, x + 2, y - 16 - i % 2 * 6, x + 13, y - 6, x + 15, y + 9, shade = .7f, out = 2f) }
            limb(Ink.PAPER, 4f, 22f, -44f, 14f, -18f, 16f, 12f, 3f, out = 1.4f); for (i in 0..3) scratch(12f, -30f + i * 11, 21f, -28f + i * 11, 1.4f)
            limb(Ink.WOOD, 6f, 6f, -46f, 24f, -50f, 44f, -44f, 5f)
        }
        Kind.CAVE_ROPE -> {
            for (i in 0..5) slab(0x16E6D6AE, -14f - i * 6, -420f, 14f + i * 6, -420f, 34f + i * 5, 14f, -34f - i * 5, 14f, shade = 0f, out = 0f)
            limb(Ink.PAPER, 5f, 0f, 8f, 7f, -180f, 2f, -420f, 4f, out = 1.5f)
            for (i in 0..8) { val y = -10f - i * 46; oval(Ink.PAPER, 2f + 3 * sin(i * .8f), y, 6f, 5f, .4f, 1.6f) }
            for (i in 0..2) slab(Ink.SLATE, -34f + i * 24, 14f, -30f + i * 24, 0f, -20f + i * 24, -4f, -13f + i * 24, 13f, out = 1.7f)
        }
        Kind.BURIED_CHEST -> {
            c.save(); c.translate(2f, 2f); c.rotate(-19f)
            slab(Ink.WOOD, -25f, 12f, -27f, -14f, 25f, -16f, 24f, 12f, shade = .7f); slab(Ink.WOOD, -28f, -13f, -26f, -26f, -13f, -34f, 13f, -35f, 25f, -27f, 28f, -15f, shade = .7f)
            for (x in listOf(-16f, 15f)) limb(Ink.SLATE, 4.4f, x, 10f, x - 1, -14f, x * .9f, -31f, 4f, out = 1.4f)
            slab(Ink.BRASS, -5f, -17f, 6f, -17f, 5f, -5f, -4f, -5f, out = 1.5f); c.restore()
            slab(0xFF7B6C52.toInt(), -42f, 13f, -34f, 3f, -22f, 6f, -13f, -2f, -2f, 5f, 9f, -1f, 19f, 6f, 30f, -3f, 41f, 12f, 16f, 16f, -14f, 15f, shade = .5f, out = 1.7f)
            for (i in 0..5) scratch(-30f + i * 11, 8f, -23f + i * 11, 12f, 1f)
        }
        Kind.SATCHEL -> {
            limb(Ink.WOOD, 5f, 12f, 7f, 16f, -24f, 10f, -52f, 2.4f)
            slab(Ink.RUST, -22f, 6f, -25f, -14f, -16f, -27f, 6f, -28f, 15f, -14f, 14f, 6f, -4f, 9f, shade = .7f); slab(Ink.WOOD, -25f, -13f, -16f, -28f, 6f, -28f, 15f, -14f, 6f, -8f, -2f, -4f, -12f, -9f, shade = .4f, out = 1.7f)
            limb(Ink.LINE, 2f, -14f, -26f, -4f, -46f, 10f, -46f, 2f, out = 1f); dot(Ink.BRASS, -3f, -6f, 2.4f); slab(Ink.BONE, 2f, -26f, 5f, -39f, 14f, -36f, 11f, -24f, shade = .2f, out = 1.2f)
        }
        Kind.WHALE -> {
            for (i in 0..7) limb(Ink.BONE, 11f - i * .5f, -60f + i * 27, 12f, -98f + i * 25, -70f - 30 * sin(i * .42f), -30f + i * 24, -98f - 58 * sin(i * .42f), 3f, shade = .5f, out = 2.2f)
            for (i in 0..11) oval(Ink.BONE, -50f + i * 19, 10f + i % 2 * 2, 10f, 8f, .5f, 1.9f)
            blob(Ink.BONE, -166f, 10f, -162f, -26f, -132f, -56f, -92f, -58f, -62f, -30f, -58f, 4f, -92f, 18f, -138f, 22f, shade = .7f, out = 2.8f)
            blob(Ink.LINE, -118f, -22f, -108f, -38f, -90f, -36f, -86f, -20f, -100f, -10f, shade = 0f); for (i in 0..6) scratch(-160f + i * 12, 4f, -156f + i * 11, 18f, 1.4f)
            scratch(-150f, -18f, -122f, -8f, 1.6f); rag(Ink.MOSS, 24f, -120f, 44f, 98f, 8f); rag(Ink.MOSS, 86f, -118f, 34f, 84f, 7f)
        }
        Kind.HEARTH -> {
            for (i in 0..6) { val a = 3.3f + i * .47f; slab(Ink.SLATE, cos(a) * 38 - 12, sin(a) * 18 + 7, cos(a) * 38 - 10, sin(a) * 18 - 14 - i % 2 * 5, cos(a) * 38 + 9, sin(a) * 18 - 16, cos(a) * 38 + 12, sin(a) * 18 + 7, shade = .6f, out = 1.9f) }
            blob(Ink.LINE, -30f, 2f, -18f, -12f, 18f, -12f, 30f, 2f, 14f, 10f, -14f, 10f, shade = 0f)
            limb(Ink.WOOD, 8f, -24f, 6f, 0f, -4f, 20f, -14f, 4f); limb(Ink.WOOD, 8f, 24f, 6f, 0f, -4f, -20f, -14f, 4f)
            for (i in 0..4) slab(Ink.SLATE, -46f + i * 19, 20f, -45f + i * 19, 6f - i % 2 * 3, -32f + i * 19, 3f, -28f + i * 19, 19f, shade = .6f, out = 1.9f)
        }
        Kind.LAMP_POST -> {
            limb(Ink.WOOD, 9f, 0f, 9f, -5f, -60f, 0f, -132f, 5f); limb(Ink.WOOD, 5f, -1f, -128f, 10f, -140f, 24f, -134f, 3f)
            for (i in 0..2) slab(Ink.SLATE, -18f + i * 12, 11f, -16f + i * 12, -2f, -6f + i * 12, -4f, -4f + i * 12, 11f, out = 1.6f)
            limb(Ink.LINE, 2f, 22f, -134f, 22f, -128f, 22f, -124f, 2f, out = .9f)
            slab(Ink.GHOST, 13f, -122f, 32f, -123f, 35f, -96f, 10f, -95f, shade = .4f, out = 1.8f); slab(Ink.BRASS, 10f, -121f, 22f, -130f, 35f, -122f, out = 1.6f); slab(Ink.BRASS, 8f, -96f, 37f, -97f, 34f, -89f, 11f, -89f, out = 1.6f); lash(0f, -124f, 5f)
        }
        Kind.GLOW -> {
            blob(Ink.GHOST, -24f, 2f, -14f, -11f, 8f, -13f, 25f, -4f, 20f, 9f, -2f, 11f, -16f, 10f, shade = .2f, out = .7f)
            for (i in 0..5) dot(Ink.GHOST, -28f + i * 11, -13f + (i * 13) % 29, 2.4f); dot(Ink.BONE, -4f, -2f, 5f); dot(Ink.BONE, 9f, 2f, 3f)
        }
        Kind.FLARE -> { limb(Ink.WOOD, 6f, 0f, 9f, 2f, -4f, -2f, -20f, 5f); slab(Ink.RUST, -5f, -6f, 4f, -6f, 3f, -20f, -6f, -20f, out = 1.5f) }
        Kind.RACK -> {
            for (s in listOf(-1f, 1f)) { limb(Ink.WOOD, 6f, s * 40 - 9, 9f, s * 38, -40f, s * 36 + 4, -80f, 3f); limb(Ink.WOOD, 6f, s * 40 + 10, 7f, s * 38, -40f, s * 36 - 4, -82f, 3f); lash(s * 37, -70f, 6f) }
            limb(Ink.WOOD, 5f, -46f, -70f, 0f, -64f, 47f, -71f, 4f)
            if (state >= 2) for (i in 0..4) { val x = -26f + i * 13; slab(if (state == 3) Ink.RUST else Ink.FLESH, x - 4, -66f, x + 4, -66f, x + 5 + j(2f), -40f, x + 1, -27f - i % 2 * 6, x - 5, -42f, shade = .6f, out = 1.6f) }
        }
        Kind.BARREL -> {
            blob(Ink.WOOD, -23f, 7f, -28f, -22f, -22f, -52f, 0f, -56f, 22f, -52f, 29f, -22f, 23f, 7f, 0f, 11f, shade = .8f)
            for (y in listOf(-40f, -8f)) { limb(Ink.SLATE, 4f, -26f, y, 0f, y + 7, 26f, y, 4f, out = 1.3f) }
            for (i in -2..2) scratch(i * 9f, -50f, i * 10.5f, 6f, 1f)
            oval(if (state == 2) Ink.WOOD else Ink.LINE, 0f, -53f, 21f, 6f, 0f, 1.9f)
            if (state == 2) slab(Ink.SLATE, -11f, -53f, -9f, -64f, 6f, -67f, 12f, -54f, shade = .5f, out = 1.7f) else for (i in 0..4) dot(Ink.BONE, -10f + i * 5, -53f, 1.8f)
        }
        Kind.KELP_BED -> {
            slab(0xFF2E2620.toInt(), -38f, -10f, 38f, -12f, 42f, 8f, -42f, 10f, shade = .3f, out = 1.6f)
            if (state == 2) for (i in 0..4) { val x = -27f + i * 13; limb(Ink.LICHEN, 3f, x, 2f, x + 2, -8f, x + 3, -15f, 1f, out = 1.2f); limb(Ink.LICHEN, 2.6f, x, 0f, x - 4, -6f, x - 7, -9f, 1f, out = 1f) }
            if (state == 3) for (i in 0..8) rag(if (i % 3 == 0) Ink.MOSS else Ink.LICHEN, -29f + i * 7.2f, 3f, 34f + i * 5 % 14, -90f + (i - 4) * 7 + j(8f), 8f)
            limb(Ink.WOOD, 8f, -44f, 13f, 0f, 9f, 45f, 13f, 7f); limb(Ink.WOOD, 6f, -42f, -9f, -45f, 3f, -45f, 13f, 6f); limb(Ink.WOOD, 6f, 42f, -9f, 44f, 3f, 45f, 13f, 6f)
        }
        Kind.TRAP -> {
            if (state == 2) { oval(Ink.RUST, 0f, -11f, 13f, 8f, .7f, 1.8f); dot(Ink.BONE, -4f, -17f, 2.4f); dot(Ink.BONE, 5f, -17f, 2.4f) }
            for (i in 0..5) limb(Ink.WOOD, 3.6f, -26f + i * 10.4f, 7f, -30f + i * 12, -20f, -17f + i * 7, -36f, 2.4f, out = 1.4f)
            for (y in listOf(4f, -10f, -24f)) limb(Ink.WOOD, 3.2f, -27f + abs(y) * .2f, y, 0f, y + 4, 28f - abs(y) * .2f, y, 3f, out = 1.3f); lash(0f, -36f, 7f)
        }
        Kind.SPIKES -> {
            blob(0xFF4C4132.toInt(), -32f, 2f, -20f, -10f, 18f, -11f, 34f, 2f, 12f, 12f, -18f, 11f, shade = .3f, out = 1.2f)
            for (i in 0..8) { val x = -26f + i * 6.6f; limb(Ink.BONE, 7f, x, 4f + i % 3 * 3, x + 1, -8f, x + j(5f), -22f - i % 2 * 7, .8f, shade = 0f, out = 1.2f) }
        }
        Kind.DECOY -> {
            limb(Ink.WOOD, 6f, 0f, 8f, -3f, -40f, 1f, -78f, 3f); limb(Ink.WOOD, 4f, -22f, -52f, 0f, -58f, 24f, -50f, 3f)
            slab(Ink.PLUM, -20f, -54f, 0f, -60f, 21f, -52f, 16f, -30f, 11f, -22f, 5f, -31f, -3f, -20f, -9f, -31f, -15f, -24f, shade = .7f)
            oval(Ink.FLAME, 1f, -84f, 10f, 10f, .3f, 2f); dot(Ink.BONE, -2f, -87f, 4f)
        }
        Kind.BENCH -> {
            for (x in listOf(-44f, 40f)) limb(Ink.WOOD, 8f, x, 11f, x * .94f, -16f, x * .9f, -38f, 6f)
            limb(Ink.WOOD, 5f, -42f, -8f, 0f, -12f, 40f, -6f, 4f)
            slab(Ink.WOOD, -55f, -34f, -50f, -46f, 50f, -48f, 56f, -35f, 0f, -31f, shade = .7f, out = 2.4f); scratch(-48f, -40f, 48f, -41f, 1f)
            cog(-30f, -56f, 11f); slab(Ink.SLATE, 14f, -46f, 13f, -66f, 24f, -68f, 24f, -58f, 32f, -58f, 33f, -69f, 44f, -66f, 42f, -46f, shade = .7f, out = 1.9f); limb(Ink.LINE, 3f, 20f, -73f, 28f, -76f, 38f, -72f, 3f, out = .8f)
            limb(Ink.WOOD, 4f, -10f, -48f, -2f, -58f, 6f, -70f, 3f, out = 1.4f); slab(Ink.SLATE, -1f, -75f, 6f, -80f, 14f, -70f, 8f, -65f, out = 1.5f)
        }
        Kind.KILN -> {
            slab(Ink.WOOD, 8f, -78f, 10f, -106f, 27f, -108f, 28f, -70f, shade = .7f, out = 2f)
            blob(0xFF74675A.toInt(), -42f, 11f, -45f, -30f, -32f, -66f, -4f, -84f, 28f, -72f, 44f, -36f, 43f, 10f, 0f, 14f, shade = .85f, out = 2.6f)
            for (i in 0..11) { val y = -8f - i * 23 % 62; val x = -34f + i * 19 % 64; scratch(x, y, x + 13, y - 1, 1.1f); scratch(x + 13, y - 1, x + 12, y - 9, 1f) }
            blob(Ink.LINE, -19f, 9f, -21f, -14f, -10f, -31f, 9f, -31f, 19f, -14f, 18f, 9f, shade = 0f)
            slab(Ink.EMBER, -12f, 7f, -14f, -4f, -6f, -9f, -2f, -19f, 5f, -8f, 11f, -11f, 12f, 7f, shade = 0f, out = 1.2f); slab(Ink.FLAME, -5f, 7f, -5f, 0f, 1f, -9f, 5f, 0f, 5f, 7f, shade = 0f, out = 0f)
        }
        Kind.CHEST -> {
            slab(Ink.WOOD, -34f, 8f, -36f, -18f, 36f, -20f, 35f, 7f, shade = .7f); slab(Ink.WOOD, -37f, -17f, -34f, -34f, -18f, -45f, 18f, -46f, 35f, -35f, 38f, -19f, 0f, -14f, shade = .7f)
            for (x in listOf(-23f, 22f)) { limb(Ink.SLATE, 5f, x, 8f, x - 1, -14f, x * .9f, -42f, 5f, out = 1.4f) }
            slab(Ink.BRASS, -6f, -23f, 7f, -23f, 6f, -8f, -5f, -8f, out = 1.6f); dot(Ink.LINE, .5f, -15f, 2f)
        }
        Kind.BEDROLL -> {
            slab(Ink.PLUM, -34f, 8f, -40f, -7f, 32f, -16f, 48f, -2f, 38f, 12f, 0f, 14f, shade = .5f); for (i in 0..4) scratch(-24f + i * 13, 9f, -30f + i * 14, -8f, 1f)
            oval(Ink.PLUM, -37f, -5f, 12f, 15f, .7f); oval(Ink.PAPER, -37f, -5f, 6.5f, 9f, .3f, 1.4f); oval(Ink.PLUM, -37f, -5f, 3f, 4.4f, 0f, 1f); lash(-20f, 3f, 3f)
        }
        Kind.WALL -> {
            for (i in 0..3) stake(-20f + i * 13.5f, 8f - i % 2 * 3, 60f + (i * 17) % 21, 13f, j(4f), if (i == 2) Ink.SEPIA else Ink.WOOD)
            limb(Ink.WOOD, 6f, -28f, -22f, 0f, -26f, 29f, -21f, 5f); lash(-14f, -24f, 7f); lash(13f, -24f, 7f)
        }
        Kind.GATE -> {
            stake(-28f, 9f, 80f, 11f, 1f, Ink.SEPIA); stake(29f, 9f, 78f, 11f, -2f, Ink.SEPIA)
            for (i in 0..3) limb(Ink.WOOD, 8f, -15f + i * 10.5f, 2f, -14f + i * 10, -26f, -16f + i * 10.5f, -54f + i % 2 * 5, 6f, out = 1.7f)
            limb(Ink.WOOD, 5f, -24f, -12f, 0f, -15f, 24f, -12f, 5f); limb(Ink.WOOD, 5f, -24f, -42f, 0f, -40f, 24f, -44f, 5f); oval(Ink.BRASS, 13f, -27f, 4f, 4f, .3f, 1.4f)
        }
        Kind.TIDE_BELL -> {
            limb(Ink.WOOD, 8f, -20f, 9f, -23f, -46f, -17f, -96f, 5f); limb(Ink.WOOD, 8f, 22f, 9f, 24f, -46f, 18f, -96f, 5f); limb(Ink.WOOD, 7f, -29f, -92f, 0f, -102f, 31f, -92f, 6f)
            limb(Ink.PAPER, 3f, 0f, -95f, 0f, -88f, 0f, -82f, 3f, out = 1.1f); bell(0f, -58f, 19f); limb(Ink.PAPER, 2.4f, 0f, -42f, 4f, -30f, 1f, -20f, 2f, out = 1f)
        }
        Kind.SIGNPOST -> {
            limb(Ink.WOOD, 8f, 0f, 9f, -4f, -40f, 1f, -88f, 5f)
            slab(Ink.PAPER, -26f, -76f, 22f, -80f, 40f, -68f, 23f, -56f, -25f, -57f, -20f, -66f, shade = .5f, out = 2f); for (i in 0..2) scratch(-14f, -72f + i * 5, 18f - i * 5, -73f + i * 5, 1f); dot(Ink.LINE, 0f, -76f, 1.4f)
        }
        else -> Unit
    }
}

internal fun Pen.beast(b: Beast, awake: Boolean) {
    when (b) {
        Beast.EEL -> { // a ribbon of a thing with a face it doesn't deserve
            joint(-31f, -14f, Move.TRAIL, 11f) { limb(Ink.PLUM, 6f, -58f, -4f, -48f, -30f, -30f, -14f, 12f) }; limb(Ink.PLUM, 13f, -32f, -14f, -14f, 10f, 4f, -10f, 16f); limb(Ink.PLUM, 16f, 2f, -8f, 10f, -46f, 30f, -44f, 15f)
            for (i in 0..5) slab(Ink.MOSS, -28f + i * 8, -14f + i % 3 * 4, -26f + i * 8, -26f - i % 2 * 6, -20f + i * 8, -12f, shade = 0f, out = 1.2f)
            joint(26f, -42f, Move.BITE, -16f, front = true) {
                slab(Ink.PLUM, 18f, -40f, 24f, -58f, 42f, -60f, 62f, -48f, 44f, -45f, 60f, -36f, 40f, -31f, 26f, -30f, shade = .7f)
                for (i in 0..3) { slab(Ink.BONE, 44f + i * 4, -49f, 46f + i * 4, -43f, 48f + i * 4, -49f, shade = 0f, out = .7f) }
                oval(Ink.BONE, 34f, -51f, 5f, 5.4f, 0f, 1.5f); dot(Ink.LINE, 36f, -50f, 1.5f); scratch(27f, -58f, 40f, -55f, 1.6f)
            }
        }
        Beast.URCHIN -> {
            for (i in 0 until 26) { val a = i * .2417f; val q = 30f + (i * 7) % 11; scratch(cos(a) * 14, -28f + sin(a) * 14, cos(a) * q, -28f + sin(a) * q, 2.3f, if (i % 3 == 0) Ink.SEPIA else Ink.LINE) }
            oval(Ink.PLUM, 0f, -28f, 19f, 19f, .9f, 2.4f)
            if (awake) { for (i in 0..3) scratch(-10f + i * 6, -36f, 2f + i * 5, -20f, 1.2f, Ink.FLESH) }
            else { oval(Ink.BONE, -5f, -30f, 5f, 3.6f, 0f, 1.4f); oval(Ink.BONE, 8f, -30f, 4f, 3.2f, 0f, 1.4f); dot(Ink.LINE, -4f, -29f, 1.3f); dot(Ink.LINE, 8.6f, -29f, 1.2f) }
        }
        Beast.HOLLOW -> { // the suit is empty; look inside
            for (s in listOf(-1f, 1f)) joint(s * 9, -48f, Move.STEP, 15f, s * 1.57f) { limb(Ink.SLATE, 12f, s * 9, -48f, s * 13, -24f, s * 11, -2f, 9f); slab(Ink.LINE, s * 11 - 9, 6f, s * 11 - 8, -7f, s * 11 + 9, -7f, s * 11 + 13, 6f, shade = 0f) }
            joint(-18f, -84f, Move.STEP, 12f, 1.57f) { limb(Ink.SLATE, 11f, -18f, -86f, -36f, -66f, -30f, -44f, 7f); slab(Ink.BRASS, -36f, -44f, -25f, -46f, -23f, -34f, -31f, -30f, -37f, -35f, shade = .4f, out = 1.6f) }
            joint(18f, -84f, Move.BITE, -62f) { limb(Ink.SLATE, 11f, 18f, -86f, 38f, -78f, 44f, -60f, 7f); slab(Ink.BRASS, 39f, -62f, 49f, -58f, 47f, -48f, 39f, -50f, shade = .4f, out = 1.6f) }
            slab(Ink.SLATE, -22f, -42f, -24f, -76f, -16f, -94f, 16f, -94f, 23f, -76f, 21f, -42f, 8f, -46f, -4f, -40f, shade = .85f, out = 2.5f)
            slab(Ink.LINE, -4f, -76f, 7f, -80f, 5f, -62f, -5f, -56f, shade = 0f, out = 1f); scratch(-18f, -54f, 16f, -52f, 2.2f, Ink.WOOD)
            blob(Ink.SLATE, -25f, -92f, -28f, -114f, -12f, -132f, 12f, -132f, 28f, -114f, 26f, -92f, 0f, -88f, shade = .8f, out = 2.7f)
            oval(Ink.BRASS, 5f, -110f, 15f, 15f, .5f, 2f); oval(Ink.LINE, 5f, -110f, 11f, 11f, 0f, 1f); scratch(-2f, -118f, 10f, -101f, 1.1f, Ink.SLATE); scratch(8f, -119f, 4f, -106f, .9f, Ink.SLATE)
            joint(-22f, -98f, Move.TRAIL, 9f, front = true) { rag(Ink.MOSS, -22f, -98f, 26f, 104f, 5f) }; joint(19f, -90f, Move.TRAIL, 9f, 2f, true) { rag(Ink.MOSS, 19f, -90f, 22f, 82f, 5f) }
        }
        Beast.MIMIC -> {
            blob(Ink.PLUM, -40f, 4f, -44f, -18f, -16f, -27f, 16f, -27f, 44f, -16f, 38f, 6f, 0f, 13f)
            slab(Ink.LINE, -42f, -18f, -38f, -56f, 0f, -70f, 38f, -56f, 43f, -18f, 0f, -10f, shade = 0f)
            for (i in 0..7) slab(Ink.BONE, -38f + i * 10, -20f + abs(i - 3.5f), -33f + i * 10, -40f - i % 2 * 6, -29f + i * 10, -20f + abs(i - 3.5f), shade = .2f, out = 1.1f)
            joint(-42f, -30f, Move.BITE, -19f, front = true) {
                for (i in 0..7) slab(Ink.BONE, -36f + i * 9.6f, -62f, -32f + i * 9.6f, -46f - i % 2 * 5, -28f + i * 9.6f, -62f, shade = .2f, out = 1.1f)
                slab(Ink.FLESH, -45f, -56f, -38f, -74f, -24f, -80f, -12f, -90f, 0f, -84f, 14f, -91f, 26f, -79f, 40f, -73f, 45f, -55f, 34f, -64f, 15f, -68f, -8f, -68f, -29f, -64f)
                for (s in listOf(-1f, 1f)) { limb(Ink.FLESH, 3f, s * 22, -78f, s * 30, -86f, s * 28, -92f, 2f, out = 1f); oval(Ink.BONE, s * 28, -88f, 5f, 5.4f, 0f, 1.4f); dot(Ink.LINE, s * 28 + 1, -87f, 1.6f) }
            }
            joint(-4f, -24f, Move.TRAIL, 7f, front = true) { slab(Ink.RUST, -8f, -22f, 4f, -34f, 22f, -28f, 40f, -6f, 30f, 2f, 14f, -14f, shade = .4f, out = 1.6f) }
        }
        Beast.MITE -> {
            for (i in -2..2) joint(i * 3f, -7f, Move.STEP, 26f, i * 2.2f) { limb(Ink.RUST, 2f, i * 3f, -7f, i * 6f, -11f, i * 6.4f, 4f, .8f, out = .9f) }
            oval(Ink.RUST, 0f, -11f, 10f, 8f, .7f, 1.7f); for (i in 0..2) scratch(-6f + i * 5, -17f, -8f + i * 6, -23f, 1.2f); dot(Ink.BONE, 5f, -12f, 2.4f); dot(Ink.LINE, 5.6f, -12f, 1f)
        }
        Beast.TOLLER -> { // stilts under a stolen bell
            for (s in listOf(-1f, 1f)) for (i in 0..1) joint(s * (28f + i * 26), -98f, Move.STEP, 6f, i * 3.14f + s * .9f) {
                val hip = s * (28f + i * 26); val knee = s * (84f + i * 44)
                limb(Ink.FLESH, 15f, hip, -96f, knee * .8f, -170f + i * 26, knee, -118f + i * 22, 9f, out = 2.2f); limb(Ink.FLESH, 10f, knee, -118f + i * 22, knee * 1.06f, -56f, knee * (.9f + i * .04f), 12f - i * 5, 3f, out = 2f)
                for (q in 0..3) scratch(knee, -100f + i * 20 + q * 16, knee + s * 8, -92f + i * 20 + q * 16, 1.4f)
            }
            blob(Ink.LINE, -76f, -78f, -40f, -96f, 40f, -96f, 78f, -78f, 44f, -62f, -44f, -62f, shade = 0f)
            for ((x, y, q) in listOf(Triple(-26f, -78f, 8f), Triple(2f, -74f, 10f), Triple(29f, -79f, 7f))) { oval(Ink.BONE, x, y, q, q * .9f, 0f, 1.6f); dot(Ink.LINE, x + 2, y + 1, q * .3f) }
            joint(-4f, -70f, Move.TRAIL, 17f) { limb(Ink.FLESH, 11f, -4f, -66f, -10f, -40f, 2f, -24f, 9f); oval(Ink.BRASS, 3f, -20f, 13f, 14f, .7f, 2.2f) }
            slab(Ink.BRASS, -92f, -82f, -80f, -100f, -72f, -146f, -66f, -204f, -44f, -250f, -14f, -268f, 14f, -268f, 46f, -248f, 66f, -204f, 73f, -146f, 82f, -98f, 95f, -80f, 50f, -88f, 0f, -84f, -48f, -89f, shade = .95f, out = 3.2f)
            limb(Ink.SLATE, 9f, -80f, -104f, 0f, -94f, 82f, -104f, 9f, out = 1.8f); limb(Ink.SLATE, 7f, -62f, -212f, 0f, -200f, 62f, -212f, 7f, out = 1.7f)
            slab(Ink.LINE, 24f, -236f, 32f, -206f, 22f, -186f, 38f, -158f, 28f, -126f, 48f, -160f, 34f, -186f, 43f, -208f, shade = 0f, out = 1f)
            slab(Ink.WOOD, -18f, -264f, -12f, -290f, 14f, -291f, 20f, -264f, shade = .5f, out = 2f); for (i in 0..5) scratch(-56f + i * 9, -180f + i * 7, -44f + i * 9, -150f + i * 5, 1.4f); for ((k, q) in listOf(floatArrayOf(-60f, -190f, 60f, 96f, 9f), floatArrayOf(62f, -200f, 50f, 84f, 8f), floatArrayOf(-26f, -262f, 44f, 110f, 7f)).withIndex()) joint(q[0], q[1], Move.TRAIL, 7f, k * 1.9f, true) { rag(Ink.MOSS, q[0], q[1], q[2], q[3], q[4]) }
        }
        else -> { // the Widow: an angler in mourning
            for (i in 0..6) joint(-52f + i * 11, -70f, Move.TRAIL, 8f, i * .8f) { rag(Ink.PLUM, -52f + i * 11, -70f, 84f + i * 13 % 30, 112f - i * 9f, 14f, 2f) }
            joint(-84f, -72f, Move.TRAIL, 13f) { slab(Ink.LINE, -80f, -84f, -118f, -132f, -146f, -146f, -126f, -108f, -144f, -84f, -118f, -70f, -138f, -28f, -98f, -46f, -78f, -58f, shade = 0f) }
            slab(Ink.PLUM, -92f, -72f, -66f, -112f, -48f, -150f, -28f, -126f, -8f, -168f, 14f, -138f, 38f, -160f, 50f, -128f, 86f, -112f, 112f, -76f, 98f, -48f, 66f, -12f, 10f, -8f, -44f, -24f, -80f, -48f, shade = .95f, out = 3f)
            slab(Ink.LINE, 0f, -68f, 44f, -86f, 112f, -78f, 102f, -46f, 74f, -16f, 30f, -14f, shade = 0f)
            for (i in 0..8) slab(Ink.BONE, 10f + i * 11f, -78f, 16f + i * 10.6f, -40f + i % 2 * 10, 19f + i * 11f, -79f, shade = .2f, out = 1f)
            joint(16f, -26f, Move.BITE, 6f, front = true) { for (i in 0..7) slab(Ink.BONE, 26f + i * 8.6f, -14f - i * 1.5f, 32f + i * 9f, -44f - i % 2 * 8, 35f + i * 8.6f, -15f - i * 1.5f, shade = .2f, out = 1f) }
            oval(Ink.BONE, 40f, -106f, 11f, 9f, 0f, 2f); dot(Ink.LINE, 44f, -104f, 2.4f); oval(Ink.BONE, 66f, -102f, 7f, 6f, 0f, 1.7f); dot(Ink.LINE, 68f, -101f, 1.7f); scratch(24f, -120f, 56f, -112f, 3f)
            for (i in 0..3) { val x = -30f + i * 24; limb(Ink.FLESH, 4f, x, -136f + i % 2 * 10, x + 6, -170f, x + 26, -172f + i * 7, 1.6f, out = 1.3f); oval(Ink.FLAME, x + 28, -168f + i * 7, 6f, 6f, 0f, 1.4f) }
            for (i in 0..6) scratch(-60f + i * 14, -96f, -52f + i * 14, -52f, 1.3f)
        }
    }
}

/** Everyone but Pim, who came first. */
internal fun Pen.coat(h: Hero) {
    val body = when (h) { Hero.OLLA -> Ink.BONE; Hero.MARROW -> Ink.SLATE; Hero.SUNNY -> Ink.PLUM; else -> Ink.LICHEN }
    slab(body, -15f, 5f, -14f, -12f, -9f, -36f, 9f, -36f, 14f, -12f, 17f, 4f, 11f, 1f, 8f, 9f, 2f, 3f, -4f, 9f, -9f, 3f, shade = .7f)
    when (h) {
        Hero.OLLA -> { slab(Ink.PLUM, -13f, -22f, 13f, -22f, 15f, -16f, -14f, -16f, out = 1.4f); slab(Ink.WOOD, -8f, -16f, 9f, -16f, 11f, 2f, -9f, 2f, shade = .5f, out = 1.5f); dot(Ink.RUST, -2f, -7f, 2f); dot(Ink.RUST, 4f, -3f, 1.4f) }
        Hero.MARROW -> { limb(Ink.LINE, 4f, -13f, -14f, 0f, -11f, 14f, -14f, 4f, out = 1f); for (y in listOf(-28f, -22f, -4f)) dot(Ink.BRASS, 3f, y, 1.8f); slab(Ink.BRASS, -5f, -17f, 5f, -17f, 5f, -9f, -5f, -9f, out = 1.4f) }
        Hero.SUNNY -> { // a beach towel, worn like a sash
            slab(Ink.RUST, -13f, -37f, -4f, -37f, 13f, -8f, 15f, 1f, 8f, -4f, -12f, -26f, shade = .5f, out = 1.6f)
            for (k in 0..3) scratch(-11f + k * 6f, -29f + k * 7f, -5f + k * 6f, -33f + k * 7f, 1.3f, Ink.PAPER)
        }
        else -> { for (x in listOf(-9f, 8f)) limb(Ink.WOOD, 3f, x * .7f, -36f, x, -20f, x, 0f, 3f, out = 1.1f); slab(Ink.WOOD, -9f, -14f, 9f, -14f, 9f, -3f, -8f, -3f, shade = .4f, out = 1.4f); limb(Ink.SLATE, 2.6f, 3f, -12f, 4f, -19f, 6f, -24f, 2f, out = 1f) }
    }
}

/** The face the pen gives Sunny when there is no photograph to paste in. */
private fun Pen.squint() {
    blob(0xFF9C7254.toInt(), -29f, -64f, -29f, -30f, -18f, -4f, 3f, 6f, 20f, -4f, 31f, -30f, 31f, -64f, 2f, -70f, shade = .32f, out = 2.6f)
    blob(STRAW, -34f, -62f, -32f, -76f, 4f, -86f, 42f, -74f, 66f, -52f, 62f, -38f, 44f, -36f, 30f, -58f, 4f, -66f, shade = .45f, out = 2.4f)
    for (k in 0..5) scratch(-24f + k * 13, -68f + k * 2, -18f + k * 13, -78f + k * 4, 1f, Ink.WOOD)
    for (x in listOf(-13f, 17f)) { // shut tight, and pleased about it
        limb(Ink.LINE, 2.2f, x - 8, -35f, x, -47f, x + 8, -35f, 2.2f, out = .6f); scratch(x - 8, -51f, x + 7, -52f, 2f)
        scratch(x - 5, -33f, x + 5, -33f, 1f); for (k in -1..1) if (x < 0) scratch(x - 11, -37f + k * 2, x - 15, -38f + k * 4, .8f) else scratch(x + 11, -37f + k * 2, x + 14, -38f + k * 4, .8f)
    }
    scratch(1f, -36f, 7f, -24f, 1.6f); scratch(7f, -24f, -1f, -23f, 1.6f); for (k in -1..1) scratch(-2f, -34f + k * 3, 6f, -35f + k * 3, .8f)
    slab(Ink.BONE, -14f, -16f, 3f, -12f, 21f, -17f, 15f, -8f, 3f, -5f, -9f, -8f, shade = 0f, out = 1.9f); for (k in -1..2) scratch(-2f + k * 6, -13f, -2f + k * 6, -7f, .9f)
}

/** How wide the photograph is on the page, in world units. */
internal const val CUT_WIDE = 96f
/** Taken from the photograph, so the inked part of the hat belongs to the rest. */
private const val STRAW = 0xFFCDB27C.toInt()
/** The edge of the photograph, from the left cheek round under the chin and up to the top of the hat. */
private val SNIPS = intArrayOf(
    0, 372, 6, 375, 25, 409, 56, 441, 106, 477, 125, 483, 154, 485, 186, 482, 210, 475, 233, 453, 260, 413, 296, 390, 299, 377, 308, 366, 329, 358, 428, 299, 455, 277, 472, 254,
    479, 239, 479, 208, 458, 179, 403, 128, 389, 122, 381, 113, 357, 107, 342, 96, 323, 91, 284, 74, 277, 47, 266, 37, 267, 27, 258, 22, 253, 9, 226, 0,
)

/** No helmet, just a sun hat and a squint. A photograph stops short on two sides, so the pen finishes the hat and the hair behind it. */
internal fun Pen.sunny(photo: android.graphics.Bitmap?) {
    val z = CUT_WIDE / 480; val left = 2 - 153 * z; val top = 5 - 485 * z
    limb(Ink.SEPIA, 12f, -23f, -59f, -35f, -32f, -23f, 8f, 4f, out = 1.7f); limb(Ink.SEPIA, 10f, 27f, -25f, 37f, -5f, 26f, 15f, 2f, out = 1.7f)
    blob(STRAW, -20f, -86f, -43f, -77f, -57f, -59f, -51f, -52f, -34f, -61f, -20f, -63f, shade = .3f, out = 2.2f)
    blob(STRAW, -31f, -72f, -32f, -95f, -19f, -106f, 0f, -108f, 15f, -101f, 23f, -88f, 20f, -75f, shade = .2f, out = 2.2f)
    for (k in 0..4) { scratch(-26f + k * 9, -90f, -20f + k * 8, -104f, 1f, Ink.WOOD); scratch(-52f + k * 6, -59f - k * 2, -45f + k * 4, -70f - k * 2, 1f, Ink.WOOD) }
    if (photo == null) { squint(); return }
    c.drawBitmap(photo, null, android.graphics.RectF(left, top, left + CUT_WIDE, top + CUT_WIDE * photo.height / photo.width), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
    outline(android.graphics.Path().apply { for (i in SNIPS.indices step 2) { val x = left + SNIPS[i] * z; val y = top + SNIPS[i + 1] * z; if (i == 0) moveTo(x, y) else lineTo(x, y) } }, 2.4f)
}

internal fun Pen.helmet(h: Hero) {
    fun port(x: Float, r: Float) { oval(Ink.WOOD, x, -28f, r + 4.5f, r + 4f, .5f, 2.2f); oval(Ink.LINE, x, -28f, r, r - 1, 0f, 0f) }
    when (h) {
        Hero.OLLA -> { // a stock pot, upside down, with a window cut in it
            limb(Ink.WOOD, 4f, 8f, -56f, 20f, -66f, 24f, -80f, 3f); oval(Ink.WOOD, 25f, -77f, 6f, 4.6f, .4f, 1.6f)
            slab(Ink.SLATE, -33f, 2f, -30f, -32f, -27f, -58f, 26f, -60f, 30f, -32f, 34f, 1f, 0f, 6f, shade = .75f, out = 2.8f)
            slab(Ink.SLATE, -37f, -4f, 0f, 0f, 37f, -5f, 38f, 3f, 0f, 8f, -38f, 4f, shade = .4f, out = 1.9f)
            for (s in listOf(-1f, 1f)) limb(Ink.SLATE, 4f, s * 30, -40f, s * 42, -36f, s * 32, -24f, 4f, out = 1.7f)
            scratch(-26f, -48f, -18f, -20f, 1.4f)
            port(7f, 15.5f)
        }
        Hero.MARROW -> { // older, heavier, and mended more often
            blob(Ink.SLATE, -31f, 3f, -37f, -22f, -29f, -52f, -4f, -64f, 21f, -58f, 35f, -36f, 34f, -10f, 31f, 3f, 0f, 6f, shade = .85f, out = 3f)
            slab(Ink.PLUM, -36f, -5f, 0f, -1f, 36f, -6f, 38f, 4f, 0f, 8f, -38f, 5f, shade = .5f, out = 1.9f); for (x in -2..2) dot(Ink.BRASS, x * 13f, 1.6f, 1.9f)
            slab(Ink.PLUM, -30f, -50f, -20f, -60f, -10f, -46f, -20f, -36f, shade = .4f, out = 1.6f); for (i in 0..3) dot(Ink.BRASS, -27f + i * 5, -51f + i * 2, 1.2f)
            oval(Ink.WOOD, 5f, -56f, 11f, 6f, .4f, 1.7f); oval(Ink.LINE, 5f, -56f, 7f, 3.4f, 0f, 0f)
            port(7f, 15.5f); for (i in -1..1) scratch(7f + i * 8, -44f, 7f + i * 8, -12f, 1.5f, Ink.SLATE)
            rag(Ink.PAPER, -2f, -9f, 20f, 100f, 6f); rag(Ink.PAPER, 13f, -9f, 20f, 82f, 6f)
        }
        else -> { // a funnel, a lamp glass and a good deal of solder
            slab(Ink.BRASS, -14f, -56f, -6f, -70f, -3f, -83f, 5f, -83f, 8f, -70f, 18f, -55f, shade = .6f, out = 2f)
            slab(Ink.BRASS, -27f, 3f, -31f, -22f, -26f, -46f, -10f, -58f, 16f, -57f, 30f, -44f, 32f, -20f, 28f, 3f, 0f, 6f, shade = .7f, out = 2.8f)
            slab(Ink.WOOD, -31f, -4f, 0f, -1f, 31f, -5f, 33f, 3f, 1f, 7f, -33f, 4f, shade = .5f, out = 1.9f); cog(-23f, -34f, 9f); cog(-29f, -20f, 6f)
            port(7f, 15.5f); limb(Ink.LINE, 2.4f, 20f, -44f, 34f, -52f, 38f, -64f, 2f, out = 1f); oval(Ink.GHOST, 38f, -67f, 4f, 4f, 0f, 1.4f)
        }
    }
}

internal fun Pen.worn(i: Item) {
    when (i) {
        Item.SHELL_ARMOUR -> {
            for (s in listOf(-1f, 1f)) blob(Ink.BONE, s * 9, -40f, s * 24, -38f, s * 25, -26f, s * 13, -24f, shade = .5f, out = 1.8f)
            for (r in 0..2) for (k in -1..1) blob(Ink.BONE, k * 10f - 6, -33f + r * 11, k * 10f, -36f + r * 11, k * 10f + 6, -33f + r * 11, k * 10f + 4, -22f + r * 11, k * 10f - 4, -22f + r * 11, shade = .6f, out = 1.5f)
        }
        Item.CLOAK -> {
            slab(Ink.MOSS, -24f, 14f, -23f, -10f, -13f, -42f, 0f, -46f, 13f, -42f, 23f, -10f, 28f, 12f, 19f, 6f, 13f, 19f, 5f, 8f, -3f, 20f, -10f, 8f, -17f, 18f, shade = .9f)
            for (k in 0..3) scratch(-13f + k * 8, -30f, -17f + k * 11, 6f, 1.2f); dot(Ink.FLAME, 0f, -35f, 3f); for (k in -2..2) slab(Ink.BONE, k * 6f - 2, -41f, k * 6f, -34f, k * 6f + 2, -41f, shade = 0f, out = .8f)
        }
        Item.SHIELD -> { oval(Ink.FLESH, 14f, -14f, 17f, 19f, .6f, 2.2f); for (k in -2..2) scratch(14f, 2f, 14f + k * 7, -29f + abs(k) * 4, 1.3f); oval(Ink.BRASS, 14f, -10f, 5f, 5f, .4f, 1.5f) }
        else -> for (s in listOf(-1f, 1f)) slab(Ink.SLATE, s * 7 - 7, 20f, s * 7 - 6, 8f, s * 7 + 6, 8f, s * 7 + 11, 20f, shade = .6f, out = 1.8f)
    }
}

// ---- items, in a 48-unit square ----

private fun Pen.bowl(soup: Int, vararg bits: Int) {
    blob(Ink.WOOD, -21f, -2f, -16f, 17f, 16f, 17f, 21f, -2f, 0f, 2f, shade = .7f); oval(soup, 0f, -3f, 19f, 5.4f, .3f, 1.7f)
    bits.forEachIndexed { k, col -> dot(col, -11f + k * 22f / maxOf(1, bits.size - 1), -4f + k % 2 * 2, 2.6f) }
    scratch(4f, -10f, 8f, -23f, 1.1f); scratch(-4f, -11f, -7f, -22f, 1.1f)
}

private fun Pen.jar(inside: Int, lid: Int = Ink.BRASS) {
    slab(Ink.GHOST, -13f, -10f, -15f, 17f, 0f, 20f, 15f, 17f, 13f, -10f, shade = .3f); slab(inside, -11f, 0f, -12f, 15f, 0f, 17f, 12f, 15f, 11f, -2f, shade = .4f, out = 1.1f)
    slab(lid, -12f, -10f, -11f, -19f, 11f, -20f, 13f, -10f, shade = .5f, out = 1.8f); scratch(-10f, -6f, -11f, 10f, 1.4f, Ink.BONE)
}

private fun Pen.haft(w: Float = 6f) = limb(Ink.WOOD, w, -14f, 20f, -4f, 4f, 7f, -17f, w * .66f)

private fun Pen.fish(color: Int, burnt: Boolean) {
    slab(color, -10f, 0f, -22f, -9f, -18f, 1f, -22f, 11f, shade = .5f, out = 1.8f); blob(color, -12f, 1f, -2f, -11f, 12f, -9f, 21f, 0f, 12f, 9f, -2f, 11f, shade = .7f)
    oval(Ink.BONE, 12f, -2f, 3.6f, 3.6f, 0f, 1.2f); dot(Ink.LINE, 12.6f, -2f, 1.2f); for (k in 0..2) scratch(-5f + k * 5, -6f, -7f + k * 5, 6f, if (burnt) 2f else 1f)
    if (!burnt) for (k in 0..2) scratch(17f + k, 3f, 16f + k * 1.5f, 8f, .9f, Ink.BONE)
}

internal fun Pen.gear(i: Item) {
    i.places?.let { k -> // a small copy of the thing itself
        val b = Props.bounds(k); val s = 46f / maxOf(b[2] - b[0], b[3] - b[1])
        nib = (.62f / s).coerceIn(1f, 2f); c.scale(s, s); c.translate(-(b[0] + b[2]) / 2, -(b[1] + b[3]) / 2)
        prop(k, when (k) { Kind.RACK, Kind.KELP_BED -> 3; Kind.TRAP -> 1; else -> 0 }, 0)
        return
    }
    when (i) {
        Item.CLAY -> { blob(0xFF7A736A.toInt(), -19f, 12f, -17f, -5f, -5f, -15f, 11f, -12f, 20f, 4f, 15f, 15f, -4f, 18f, shade = .6f); scratch(-10f, 2f, 5f, -4f, 1.6f, Ink.BONE); scratch(-6f, 9f, 9f, 5f, 1.2f) }
        Item.SAND -> { slab(Ink.PAPER, -20f, 16f, -9f, 0f, 0f, -11f, 8f, -1f, 21f, 16f, 0f, 19f, shade = .5f); for (k in 0..9) dot(Ink.SEPIA, -11f + k * 7 % 23, 4f + k * 5 % 11, .9f) }
        Item.BONE -> { limb(Ink.BONE, 7f, -13f, 13f, 0f, 2f, 13f, -12f, 7f); for (s in listOf(-1f, 1f)) { oval(Ink.BONE, s * 13 - 4, s * -13 - 3, 5.4f, 5f, .3f, 1.7f); oval(Ink.BONE, s * 13 + 4, s * -13 + 3, 5.4f, 5f, .3f, 1.7f) }; limb(Ink.BONE, 7f, -11f, 11f, 0f, 1f, 11f, -10f, 6f, shade = .4f, out = 0f) }
        Item.CORAL -> { limb(Ink.FLESH, 8f, 0f, 20f, -2f, 8f, 0f, 0f, 5f); sprig(0f, 1f, -2.3f, 12f, 5f, 1); sprig(0f, 1f, -.85f, 12f, 5f, 1); sprig(0f, 1f, -1.57f, 10f, 4f, 1) }
        Item.SALT -> { for (k in 0..3) { val x = -13f + k * 9; val h = 12f + k * 11 % 17; slab(Ink.BONE, x - 7, 16f, x - 5, -h * .6f + 4, x + 1, -h, x + 7, -h * .4f + 4, x + 7, 16f, shade = .5f, out = 1.8f) } }
        Item.ROPE -> { for (k in 0..2) { oval(Ink.PAPER, 0f, 9f - k * 8, 18f, 9f, .4f, 1.9f) }; oval(Ink.LINE, 0f, -7f, 10f, 4f, 0f, 1f); limb(Ink.PAPER, 5f, 14f, 6f, 22f, 12f, 16f, 21f, 3f); for (k in 0..6) scratch(-16f + k * 5, 14f, -12f + k * 5, 9f, 1.1f) }
        Item.BRASS -> { slab(Ink.BRASS, -19f, 8f, -9f, -12f, 20f, -9f, 11f, 13f, shade = .7f); for ((x, y) in listOf(-11f to 5f, -5f to -7f, 14f to -5f, 8f to 8f)) dot(Ink.LINE, x, y, 1.6f); scratch(-3f, 2f, 9f, -3f, 1.6f, Ink.PAPER) }
        Item.GLASS -> { slab(0xFF7E8D7C.toInt(), -15f, 12f, -10f, -17f, 8f, -19f, 17f, 2f, 9f, 17f, shade = .5f); scratch(-6f, 6f, -3f, -12f, 1.9f, Ink.BONE); scratch(2f, 9f, 6f, -4f, 1.2f, Ink.BONE); dot(Ink.BONE, 9f, 3f, 1.5f) }
        Item.OIL -> { slab(Ink.GHOST, -12f, 18f, -15f, 2f, -5f, -8f, -5f, -17f, 6f, -17f, 6f, -8f, 15f, 2f, 13f, 18f, shade = .4f); slab(Ink.SEPIA, -11f, 16f, -12f, 5f, 12f, 3f, 12f, 16f, shade = .4f, out = 1f); slab(Ink.WOOD, -4f, -15f, -4f, -22f, 5f, -22f, 5f, -15f, out = 1.5f); scratch(-9f, 10f, -9f, 2f, 1.5f, Ink.FLAME) }
        Item.AMBERGRIS -> { blob(Ink.BRASS, -18f, 10f, -19f, -6f, -7f, -17f, 9f, -15f, 19f, -3f, 15f, 13f, 0f, 17f, shade = .7f); blob(Ink.PAPER, -8f, -3f, -4f, -11f, 5f, -10f, 6f, -3f, 0f, 1f, shade = .2f, out = 1f); for (k in 0..4) dot(Ink.LINE, -10f + k * 5, 7f - k % 2 * 4, 1.2f) }
        Item.BELL_HEART -> { limb(Ink.SLATE, 6f, 0f, -22f, 3f, -10f, 0f, 0f, 6f); oval(Ink.BRASS, 0f, 7f, 13f, 14f, .8f); oval(Ink.EMBER, 0f, 7f, 6f, 7f, .3f, 1.4f); dot(Ink.FLAME, -1f, 6f, 3f) }
        Item.WIDOW_LURE -> { limb(Ink.FLESH, 4f, -18f, 20f, -20f, -14f, 3f, -14f, 2f); oval(Ink.EMBER, 7f, -4f, 13f, 13f, .3f); oval(Ink.FLAME, 7f, -4f, 8f, 8f, 0f, 1f); dot(Ink.BONE, 6f, -6f, 4f); for (k in 0..2) scratch(3f + k * 5, 9f, 1f + k * 6, 20f, 1.2f) }
        Item.SEED -> for ((x, y) in listOf(-9f to -7f, 8f to -9f, 0f to 7f)) { blob(Ink.LICHEN, x - 6, y + 5, x - 5, y - 6, x + 3, y - 9, x + 7, y, x + 2, y + 8, shade = .6f, out = 1.8f); scratch(x - 2, y - 5, x + 2, y + 5, 1f) }
        Item.ROT -> { blob(Ink.MOSS, -19f, 13f, -17f, 0f, -7f, -8f, 6f, -6f, 18f, 2f, 19f, 14f, 0f, 18f, shade = .8f); for (k in 0..5) dot(Ink.LINE, -11f + k * 5, 4f + k * 7 % 8, 1.6f); scratch(-6f, -11f, -10f, -21f, 1.2f, Ink.LICHEN); scratch(4f, -10f, 9f, -21f, 1.2f, Ink.LICHEN) }
        Item.FISH -> fish(Ink.SLATE, false)
        Item.GRILLED -> { limb(Ink.WOOD, 3f, -23f, 16f, 0f, 2f, 23f, -14f, 2f, out = 1.3f); fish(Ink.WOOD, true) }
        Item.KALE -> { for (k in 0..4) rag(if (k % 2 == 0) Ink.LICHEN else Ink.MOSS, 0f, 19f, 36f - abs(k - 2) * 4, -90f + (k - 2) * 21, 8f); lash(0f, 15f, 5f) }
        Item.JERKY -> for (k in 0..2) slab(Ink.RUST, -17f + k * 12, -19f + k * 3, -8f + k * 12, -20f + k * 3, -6f + k * 12, 5f, -9f + k * 12, 18f, -16f + k * 12, 6f, shade = .8f, out = 1.9f)
        Item.RATION -> { slab(Ink.PAPER, -18f, 14f, -17f, -10f, 16f, -12f, 18f, 13f, shade = .5f); limb(Ink.WOOD, 3f, -17f, 2f, 0f, 3f, 17f, 0f, 3f, out = 1.1f); limb(Ink.WOOD, 3f, 0f, -11f, 1f, 2f, 0f, 14f, 3f, out = 1.1f); for (k in 0..4) dot(Ink.BONE, -11f + k * 6, -5f + k % 2 * 13, 1.5f) }
        Item.STEW -> bowl(Ink.SEPIA, Ink.SLATE, Ink.LICHEN, Ink.SLATE)
        Item.JAM -> jar(Ink.RUST, Ink.PAPER)
        Item.BROTH -> bowl(Ink.LICHEN, Ink.MOSS, Ink.MOSS, Ink.MOSS)
        Item.PUDDING -> { oval(Ink.PAPER, 0f, 14f, 21f, 5.4f, .3f, 1.8f); slab(Ink.GHOST, -15f, 12f, -13f, -7f, -6f, -15f, 7f, -15f, 13f, -7f, 15f, 12f, shade = .5f); dot(Ink.RUST, 0f, -17f, 4f); scratch(-8f, 5f, -7f, -7f, 1.8f, Ink.BONE) }
        Item.PICKLED -> { jar(Ink.LICHEN); limb(Ink.SLATE, 6f, -6f, 12f, 0f, 7f, 6f, 2f, 3f, out = 1.2f) }
        Item.CAKES -> { oval(Ink.PAPER, 0f, 14f, 21f, 5.4f, .3f, 1.8f); for ((x, y) in listOf(-8f to 8f, 8f to 7f, 0f to -4f)) { oval(Ink.WOOD, x, y, 10f, 6.5f, .7f, 1.9f); dot(Ink.LICHEN, x - 2, y - 2, 1.5f) } }
        Item.BONE_SOUP -> { bowl(Ink.PAPER, Ink.LICHEN, Ink.LICHEN); limb(Ink.BONE, 5f, -2f, -3f, 6f, -12f, 12f, -18f, 5f, out = 1.6f); oval(Ink.BONE, 13f, -20f, 4.4f, 3.6f, 0f, 1.4f) }
        Item.CORAL_TEA -> { slab(Ink.PAPER, -16f, -5f, -13f, 15f, 8f, 16f, 12f, -6f, shade = .6f); limb(Ink.PAPER, 4f, 11f, -2f, 24f, 2f, 9f, 12f, 4f, out = 1.7f); oval(Ink.RUST, -2f, -5f, 13f, 4f, 0f, 1.6f); scratch(-6f, -11f, -9f, -22f, 1.2f); scratch(2f, -11f, 5f, -23f, 1.2f) }
        Item.CAPTAINS_CAKE -> { slab(Ink.PAPER, -20f, 18f, -20f, 7f, 20f, 6f, 20f, 17f, out = 1.9f); slab(Ink.FLESH, -14f, 7f, -14f, -3f, 14f, -4f, 14f, 6f, out = 1.9f); slab(Ink.PAPER, -8f, -3f, -8f, -11f, 8f, -12f, 8f, -4f, out = 1.9f); limb(Ink.BONE, 3f, 0f, -11f, 0f, -14f, 1f, -18f, 3f, out = 1f); dot(Ink.FLAME, 1f, -21f, 2.6f); for (k in 0..4) dot(Ink.RUST, -14f + k * 7, 12f, 1.8f) }
        Item.BRASS_HATCHET -> { haft(); slab(Ink.BRASS, -1f, -13f, 7f, -23f, 22f, -19f, 23f, 2f, 13f, 5f, 8f, -5f, shade = .7f); scratch(18f, -14f, 19f, 0f, 1.6f, Ink.PAPER) }
        Item.BRASS_PICK -> { haft(); slab(Ink.BRASS, -22f, -4f, -11f, -18f, 5f, -21f, 18f, -12f, 22f, 10f, 11f, -4f, 2f, -10f, -9f, -10f, shade = .7f); scratch(-12f, -13f, 4f, -16f, 1.4f, Ink.PAPER) }
        Item.SPADE -> { limb(Ink.WOOD, 5f, 13f, -20f, 4f, -6f, -5f, 5f, 4f); limb(Ink.WOOD, 4f, 7f, -23f, 13f, -20f, 20f, -16f, 4f, out = 1.6f); slab(Ink.BONE, -12f, -1f, 2f, 9f, -5f, 18f, -20f, 21f, -18f, 7f, shade = .6f) }
        Item.LINE -> { limb(Ink.WOOD, 4f, -18f, 20f, -8f, -6f, 16f, -20f, 1.6f); limb(Ink.LINE, 1f, 16f, -20f, 18f, -4f, 14f, 9f, 1f, out = .6f); limb(Ink.SLATE, 2f, 14f, 9f, 18f, 18f, 9f, 15f, 1f, out = 1.2f); oval(Ink.BRASS, -9f, 7f, 5f, 5f, .5f, 1.5f) }
        Item.HAND_NET -> { limb(Ink.WOOD, 5f, -19f, 20f, -10f, 8f, -3f, 0f, 4f); slab(0x66C6B892, -5f, -4f, -2f, -18f, 13f, -21f, 21f, -8f, 14f, 8f, 4f, 12f, shade = 0f, out = 2f); for (k in 0..3) { scratch(-3f + k * 6, -15f, 1f + k * 4, 9f, .9f); scratch(-3f, -13f + k * 6, 18f, -15f + k * 6, .9f) } }
        Item.SALVAGE_BAR -> { limb(Ink.SLATE, 6f, -15f, 20f, -5f, 3f, 5f, -13f, 5f); limb(Ink.SLATE, 6f, 5f, -13f, 10f, -24f, 20f, -14f, 3f); limb(Ink.SLATE, 5f, -15f, 20f, -20f, 20f, -22f, 13f, 3f); lash(-6f, 5f, 4f) }
        Item.MENDING_KIT -> { slab(Ink.WOOD, -19f, 16f, -20f, -4f, 19f, -6f, 20f, 15f, shade = .7f); limb(Ink.WOOD, 3f, -9f, -5f, 0f, -20f, 9f, -6f, 3f, out = 1.5f); slab(Ink.PAPER, -8f, 0f, 8f, -1f, 8f, 11f, -8f, 12f, shade = .2f, out = 1.4f); limb(Ink.BONE, 2.4f, -6f, 10f, 0f, 4f, 6f, 1f, 1f, out = 1f); for (k in 0..2) scratch(-5f + k * 5, 3f, -3f + k * 5, 9f, 1.4f, Ink.SEPIA) }
        Item.TORCH -> { limb(Ink.WOOD, 7f, -10f, 22f, -4f, 8f, 1f, -4f, 6f); lash(1f, -4f, 5f); slab(Ink.EMBER, -8f, -4f, -11f, -13f, -4f, -14f, 1f, -25f, 6f, -14f, 12f, -16f, 9f, -4f, shade = 0f, out = 1.6f); slab(Ink.FLAME, -3f, -5f, -3f, -11f, 2f, -18f, 6f, -10f, 5f, -5f, shade = 0f, out = 0f) }
        Item.FLARE -> { slab(Ink.RUST, -11f, 19f, -14f, 14f, 6f, -8f, 12f, -3f, shade = .7f); slab(Ink.BRASS, 5f, -7f, 9f, -12f, 16f, -6f, 12f, -2f, out = 1.5f); for (k in 0..5) { val a = -1.9f + k * .46f; scratch(12f, -9f, 12f + cos(a) * 13, -9f + sin(a) * 13, 1.6f, Ink.FLAME) } }
        Item.BRASS_LANTERN -> { limb(Ink.LINE, 2f, -9f, -11f, 0f, -32f, 9f, -11f, 2f, out = 1f); slab(Ink.GHOST, -10f, -8f, 10f, -9f, 12f, 12f, -12f, 12f, shade = .2f); slab(Ink.FLAME, -4f, 10f, -5f, 1f, 0f, -7f, 5f, 2f, 4f, 10f, shade = 0f, out = 1.2f); slab(Ink.BRASS, -15f, 11f, 15f, 10f, 13f, 21f, -13f, 21f, shade = .6f); slab(Ink.BRASS, -14f, -8f, 13f, -10f, 6f, -18f, -7f, -18f, shade = .6f, out = 1.8f); for (x in listOf(-11f, 11f)) scratch(x, -8f, x, 11f, 1.7f) }
        Item.CLUB -> { limb(Ink.BONE, 6f, -15f, 20f, -5f, 5f, 4f, -8f, 9f); blob(Ink.BONE, -2f, -7f, 0f, -21f, 13f, -22f, 20f, -10f, 11f, 1f, shade = .7f); for ((x, y) in listOf(1f to -18f, 15f to -20f, 19f to -8f)) slab(Ink.SEPIA, x - 3, y + 2, x + (x - 8) * .5f, y + (y + 11) * .6f, x + 3, y + 3, shade = 0f, out = 1.2f); lash(-9f, 11f, 4f) }
        Item.TRIDENT -> { limb(Ink.WOOD, 5f, -19f, 21f, -6f, 4f, 5f, -8f, 4f); for ((dx, dy) in listOf(-9f to -5f, 0f to 0f, 6f to 8f)) limb(Ink.BRASS, 4f, 4f + dx * .7f, -7f + dy * .7f, 10f + dx, -14f + dy, 18f + dx, -22f + dy, 1f, out = 1.6f); limb(Ink.BRASS, 5f, -4f, -12f, 5f, -8f, 9f, 0f, 5f, out = 1.6f) }
        Item.THROW_NET -> { slab(0x66C6B892, -18f, 12f, -12f, -10f, 0f, -19f, 13f, -10f, 19f, 12f, shade = 0f, out = 1.9f); for (k in 0..4) { scratch(0f, -18f, -16f + k * 8, 12f, 1f); scratch(-14f + k, -8f + k * 5, 14f - k, -8f + k * 5, 1f) }; for (k in 0..3) oval(Ink.SLATE, -17f + k * 11.5f, 14f, 4.4f, 4.4f, .5f, 1.6f) }
        Item.SHELL_ARMOUR -> { slab(Ink.WOOD, -9f, -19f, 9f, -19f, 18f, -8f, 14f, 18f, 0f, 21f, -14f, 18f, -18f, -8f, shade = .5f); for (r in 0..2) for (k in -1..1) blob(Ink.BONE, k * 9f - 5, -9f + r * 10, k * 9f, -13f + r * 10, k * 9f + 5, -9f + r * 10, k * 9f, 1f + r * 10, shade = .6f, out = 1.5f) }
        Item.SHIELD -> { oval(Ink.FLESH, 0f, 0f, 19f, 20f, .7f); for (k in -3..3) scratch(0f, 15f, k * 6f, -16f + abs(k) * 4, 1.5f); oval(Ink.BRASS, 0f, 3f, 6f, 6f, .5f, 1.7f) }
        Item.TIDE_GLASS -> { slab(Ink.BRASS, -14f, -16f, -13f, -22f, 13f, -22f, 14f, -16f, out = 1.7f); slab(Ink.BRASS, -14f, 21f, -13f, 15f, 13f, 15f, 14f, 21f, out = 1.7f); slab(Ink.GHOST, -10f, -16f, 10f, -16f, 8f, -6f, 2f, 0f, 8f, 6f, 10f, 15f, -10f, 15f, -8f, 6f, -2f, 0f, -8f, -6f, shade = .4f); slab(Ink.PAPER, -7f, 14f, 0f, 6f, 7f, 14f, shade = .3f, out = 1f); scratch(0f, -5f, 0f, 9f, 1.4f, Ink.PAPER) }
        Item.CLOAK -> { slab(Ink.MOSS, -19f, 20f, -16f, -4f, -8f, -18f, 0f, -22f, 8f, -18f, 16f, -4f, 20f, 19f, 11f, 13f, 4f, 21f, -3f, 13f, -10f, 20f, shade = .9f); blob(Ink.LINE, -6f, -7f, 0f, -15f, 6f, -7f, 0f, -2f, shade = 0f); dot(Ink.FLAME, 0f, 1f, 3f); dot(Ink.BONE, -2.4f, -9f, 1.4f); dot(Ink.BONE, 2.4f, -9f, 1.4f) }
        Item.WHISTLE -> { limb(Ink.BONE, 9f, -19f, 9f, 0f, 4f, 18f, -8f, 11f); slab(Ink.LINE, 0f, 0f, 8f, -4f, 9f, 0f, 2f, 4f, shade = 0f, out = .8f); limb(Ink.PAPER, 2f, -18f, 9f, -24f, -14f, -4f, -20f, 2f, out = 1f); for (k in 0..2) scratch(15f + k * 3, -15f - k * 2, 19f + k * 3, -21f - k, 1.2f) }
        Item.CHARM -> { limb(Ink.PAPER, 2.4f, -13f, -20f, -10f, 0f, 0f, 2f, 2f, out = 1f); limb(Ink.PAPER, 2.4f, 13f, -20f, 10f, 0f, 0f, 2f, 2f, out = 1f); slab(Ink.BRASS, -11f, 3f, 0f, -3f, 11f, 3f, 8f, 17f, 0f, 21f, -8f, 17f, shade = .7f, out = 1.8f); oval(Ink.BONE, 0f, 9f, 6.4f, 6.4f, .4f, 1.5f) }
        Item.BOOTS -> for (s in listOf(-10f, 8f)) { slab(Ink.PLUM, s - 7, -16f, s + 5, -17f, s + 5, 4f, s + 12, 9f, s + 12, 15f, s - 7, 15f, shade = .7f); slab(Ink.SLATE, s - 9, 14f, s + 14, 13f, s + 14, 20f, s - 9, 20f, shade = .5f, out = 1.8f) }
        Item.STORM_JAR -> { jar(Ink.PLUM); slab(Ink.FLAME, 2f, -2f, -6f, 7f, 0f, 7f, -4f, 15f, 7f, 5f, 1f, 5f, 6f, -2f, shade = 0f, out = 1f) }
        else -> oval(Ink.PAPER, 0f, 0f, 14f, 14f)
    }
}
