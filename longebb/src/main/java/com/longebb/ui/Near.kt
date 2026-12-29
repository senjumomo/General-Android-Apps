package com.longebb.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.longebb.game.Biome
import com.longebb.game.World
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/**
 * Dark shapes close to the eye, sliding past faster than the ground does. They are
 * drawn coarsely on purpose: that near, nothing is in focus. They keep to the
 * bottom and the top corners, and thin out toward the middle, where the game is.
 */
class Near(scale: Float) {
    private val book = Sketchbook(scale * .4f)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()

    fun draw(c: Canvas, w: World, x: Float, y: Float, vw: Float, vh: Float, t: Float) {
        val left = x * PACE - vw / 2; val base = y * Scene.TILT * PACE - vh * .56f
        // Rising from below the page.
        for (j in floor((base + vh) / ROW).toInt()..floor((base + vh + 270) / ROW).toInt()) for (i in floor((left - 260) / GAP).toInt()..floor((left + vw + 260) / GAP).toInt()) {
            if (World.hash(i, j, 111) < .22f) continue
            val px = (i + World.hash(i, j, 112) * .7f) * GAP; val py = (j + World.hash(i, j, 113) * .8f) * ROW
            val sx = px - left; val sy = py - base
            val b = w.biomeAt(World.cell(px / PACE), World.cell(py / Scene.TILT / PACE))
            if (b == Biome.TRENCH) continue
            val rise = ((sy - vh - 8) / 55f).coerceIn(0f, 1f) // gone before its foot would show
            show(c, stem(b, (World.hash(i, j, 114) * 2).toInt()), sx, sy, rise * side(sx, vw), i, t, 1f)
        }
        // Hanging from above it.
        for (i in floor((left - 200) / (GAP * 1.4f)).toInt()..floor((left + vw + 200) / (GAP * 1.4f)).toInt()) {
            val px = (i + World.hash(i, 5, 115) * .6f) * GAP * 1.4f; val sx = px - left
            val b = w.biomeAt(World.cell(px / PACE), World.cell(y - 260))
            if (b != Biome.KELP && b != Biome.CAVE && b != Biome.WRECKS || World.hash(i, 6, 115) < .25f) continue
            show(c, hanging(b, (World.hash(i, 7, 115) * 2).toInt()), sx, -14f - World.hash(i, 8, 115) * 34, side(sx, vw), i, t, -1f)
        }
    }

    private fun side(sx: Float, vw: Float) = ((abs(sx / vw - .5f) - .2f) / .15f).coerceIn(0f, 1f)

    private fun show(c: Canvas, s: Sprite, x: Float, y: Float, k: Float, i: Int, t: Float, up: Float) {
        if (k < .03f) return
        c.save(); c.translate(x, y); c.rotate(sin(t * .7f + i * 1.7f) * 1.6f * up); c.scale(if (i % 2 == 0) -SIZE else SIZE, SIZE)
        p.alpha = (k * 236).toInt()
        box.set(s.left, s.top, s.left + s.bmp.width / s.res, s.top + s.bmp.height / s.res)
        c.drawBitmap(s.bmp, null, box, p); c.restore()
    }

    fun warm() { for (b in Biome.entries) for (v in 0..1) { if (b != Biome.TRENCH) stem(b, v); if (b == Biome.KELP || b == Biome.CAVE || b == Biome.WRECKS) hanging(b, v) } }

    /** Things with their feet out of sight. (0,0) is the foot. */
    private fun stem(b: Biome, v: Int) = book.get("near$b$v", -150f, -250f, 150f, 30f, stained = false) {
        nib = 1.8f; val s = if (v == 0) 1f else -1f
        when (b) {
            Biome.KELP -> for (k in 0..2) {
                val x = (k - 1) * 52f + j(10f); val tall = 150f + (k * 37 + v * 50) % 90; val lean = s * (k - 1) * 16f + j(12f)
                limb(DARK, 19f, x, 30f, x - lean, -tall * .5f, x + lean, -tall, 4f)
                for (n in 1..5) { val q = n / 5.6f; rag(DARK, x + lean * q * q - lean * q * .6f, -tall * q, 58f, if (n % 2 == 0) 24f - n * 9 else 160f + n * 9, 13f, 1.6f) }
            }
            Biome.CORAL -> for (k in 0..1) {
                val x = (k * 2 - 1) * 46f; val d = if (k == 0) s else -s
                limb(DARK, 24f, x, 30f, x + 6 * d, -50f, x - 12 * d, -118f - v * 24, 10f)
                limb(DARK, 13f, x + 2 * d, -44f, x + 38 * d, -64f, x + 46 * d, -124f, 5f); limb(DARK, 11f, x - 4 * d, -84f, x - 40 * d, -98f, x - 48 * d, -146f, 4f)
                limb(DARK, 8f, x + 34 * d, -72f, x + 56 * d, -84f, x + 74 * d, -108f, 3f); limb(DARK, 8f, x - 12 * d, -110f, x - 6 * d, -146f, x + 10 * d, -176f - v * 20, 3f)
            }
            Biome.WRECKS -> { // the ribs of a hull
                for (k in 0..2) { val x = -92f + k * 88f; limb(DARK, 26f, x, 30f, x - 34 * s, -90f, x + (24f + k * 8) * s, -196f + k * 28 + v * 14, 9f) }
                slab(DARK, -140f, -28f, 120f, -44f, 146f, -26f, 130f, -16f, -146f, 2f, shade = .2f, out = 2f)
                scratch(-60f, -34f, -56f, -8f, 2.4f); limb(DARK, 5f, 60f, -36f, 66f, -80f, 52f, -112f, 3f)
            }
            Biome.SALT -> for (k in 0..3) { val x = -96f + k * 62f; val h = 74f + (k * 53 + v * 41) % 96; val d = (k - 1.5f) * 14 * s; slab(DARK, x - 26, 30f, x - 17 + d * .4f, -h * .6f, x + d, -h, x + 13 + d * .7f, -h * .72f, x + 30, 30f, shade = .3f) }
            Biome.SAND -> {
                for (k in -5..5) { val x = k * 11f + j(5f); limb(DARK, 9f, x, 30f, x + k * 2f, -60f, x + k * 9f + j(8f), -92f - (k * 29 + v * 17).mod(56), 1.5f, out = 1.3f) }
                if (v == 1) { limb(DARK, 18f, -138f, 24f, -40f, -34f, 96f, -58f, 6f); limb(DARK, 9f, 10f, -40f, 40f, -86f, 62f, -98f, 3f) }
            }
            Biome.GLOWBED -> for (k in 0..2) {
                val x = -84f + k * 78f; val h = 92f + (k * 43 + v * 31) % 74
                limb(DARK, 13f, x, 30f, x + 10 * s, -h * .5f, x + 4 * s, -h, 9f)
                blob(DARK, x - 44, -h + 8, x - 34, -h - 24, x, -h - 40, x + 36, -h - 22, x + 46, -h + 8, x, -h - 2, shade = .2f)
            }
            else -> for (k in 0..2) { val x = -90f + k * 84f; val h = 86f + (k * 61 + v * 47) % 118; slab(DARK, x - 48, 30f, x - 27, -h * .3f, x - 17, -h * .66f, x + j(8f), -h, x + 12, -h * .6f, x + 28, -h * .24f, x + 52, 30f, shade = .3f) }
        }
    }

    /** (0,0) is where it goes out of sight at the top. */
    private fun hanging(b: Biome, v: Int) = book.get("hang$b$v", -150f, -30f, 150f, 190f, stained = false) {
        nib = 1.8f; val s = if (v == 0) 1f else -1f
        when (b) {
            Biome.KELP -> for (k in 0..4) { val x = -110f + k * 54f; val h = 50f + (k * 47 + v * 29) % 86; limb(DARK, 7f, x, -30f, x + 12 * s, h * .5f, x + 4 * s, h, 3f); rag(DARK, x + 4 * s, h * .8f, 60f, 82f + k * 5, 14f, 1.6f); rag(DARK, x + 8 * s, h * .3f, 48f, 60f + k * 14, 11f, 1.6f) }
            Biome.WRECKS -> { slab(DARK, -150f, -30f, 150f, -30f, 140f, 12f, 30f, 4f, -60f, 18f, -146f, 6f, shade = .2f); for (k in 0..2) { val x = -90f + k * 80f; limb(DARK, 4.5f, x, 0f, x + 14 * s, 44f, x + 4 * s, 78f + k * 20, 4f, out = 1f); rag(DARK, x + 4 * s, 72f + k * 20, 40f, 94f, 12f, 1.5f) } }
            else -> for (k in 0..3) { val x = -104f + k * 68f; val h = 52f + (k * 67 + v * 39) % 104; slab(DARK, x - 36, -30f, x - 20, h * .3f, x - 9, h * .7f, x + j(5f), h, x + 9, h * .56f, x + 22, h * .2f, x + 38, -30f, shade = .3f) }
        }
    }

    private companion object {
        const val DARK = 0xFF17110D.toInt()
        /** How many times faster than the ground they pass. */
        const val PACE = 1.75f
        const val GAP = 330f
        const val ROW = 135f
        const val SIZE = 1.35f
    }
}
