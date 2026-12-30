package com.longebb

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.longebb.game.Beast
import com.longebb.game.Biome
import com.longebb.game.Item
import com.longebb.game.Kind
import com.longebb.game.Mob
import com.longebb.game.Sim
import com.longebb.ui.Blocks
import com.longebb.ui.GameView
import com.longebb.ui.Mode
import com.longebb.ui.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fire shadows, shivering lines and hatched darkness. */
class InkTest : Studio() {
    /** Bare sand with one fire burning just to the right of the player. */
    private fun fireside(phase: Float = .8f, seed: Long = 8) = at(Biome.SAND, seed).apply { clear(700f); world.mobs.clear(); time = Sim.DAY * phase; put(Kind.FIRE, 70f, 0f) { fuel = 90f } }

    private fun watch(s: Sim, ink: Boolean) = view().apply { sim = s; mode = Mode.PLAY; ui.ink = ink; s.step(.001f); s.cues.clear(); s.messageAge = 99f }
    private fun GameView.frame(at: Float = 2f): Bitmap { clock = at; return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { render(Canvas(it)) } }

    /** How far down the page the player's feet are: this spot is by the Dead Lamp, where the view tips up. */
    private val feet = .76f

    /** Mean brightness of a patch of the page, given in world units from the player's feet. */
    private fun GameView.light(b: Bitmap, dx: Float, dy: Float, half: Float = 14f): Float {
        val z = height / 600f; val cx = width / 2 + dx * z; val cy = height * feet + dy * Scene.TILT * z
        var sum = 0f; var n = 0
        for (y in (cy - half * z).toInt()..(cy + half * z).toInt() step 2) for (x in (cx - half * z).toInt()..(cx + half * z).toInt() step 2) { sum += Color.luminance(b.getPixel(x, y)); n++ }
        return sum / n
    }

    @Test fun nightfall() {
        for ((name, phase) in listOf("30_dusk" to .648f, "31_nightfall" to .674f, "32_night_ink" to .8f)) play(name, fireside(phase).apply {
            put(Kind.BOULDER, -70f, -80f); put(Kind.WALL, 170f, 60f); put(Kind.EELGRASS, 30f, -90f); put(Kind.CORAL_TREE, -150f, 40f); world.mobs += Mob(Beast.BOATBACK, x + 200, y - 80)
        })
    }

    @Test fun lanternAndEnding() {
        play("33_lantern", at(Biome.CORAL).apply { time = Sim.DAY * .8f; clear(75f); give(Item.LANTERN, 1); useSlot(slots.indexOfFirst { it.item == Item.LANTERN }) })
        play("34_home_waters", camp(3, .8f).apply { won = true })
    }

    /** However it is drawn, a light has to show where it is safe to stand. */
    @Test fun lightStillMarksWhatIsSafe() {
        for (ink in listOf(true, false)) for (day in listOf(0, 4)) {
            val v = watch(fireside(day + .8f), ink); val b = v.frame(); val r = v.sim.lights.first { it.warm }.r
            val inside = v.light(b, 70f, 60f); val outside = v.light(b, 70f - r * 1.6f, 0f)
            assertTrue("ink=$ink day=$day: inside $inside, outside $outside", inside > outside * 5)
        }
    }

    @Test fun firesThrowShadowsAwayFromThemselves() {
        val s = fireside()
        val on = watch(s, true).let { it to it.frame() }; val off = watch(s, false).let { it to it.frame() }
        fun lost(dx: Float, dy: Float) = 1 - on.first.light(on.second, dx, dy, 9f) / off.first.light(off.second, dx, dy, 9f)
        assertTrue("behind the player ${lost(-62f, 0f)}", lost(-62f, 0f) > .25f)
        assertTrue("beside the fire ${lost(75f, 70f)}", lost(75f, 70f) < .12f)
    }

    @Test fun coldLightsThrowNoShadows() {
        val s = fireside().apply { put(Kind.GLOW, -60f, 0f) { fuel = 100f }; step(.001f) }
        assertEquals(1, s.lights.count { it.flame > 0 }); assertEquals(2, s.lights.size)
    }

    @Test fun linesShiverOnlyWhenAsked() {
        // By day, with no fire and nobody walking, the clock should change nothing but the inking.
        fun moved(ink: Boolean): Int {
            val v = watch(fireside(.3f).apply { clear(700f); put(Kind.BOULDER, -260f, 0f) }, ink); val a = v.frame(2f); val b = v.frame(2.2f)
            val z = v.height / 600f; val x0 = (v.width / 2 - 300 * z).toInt(); val y0 = (v.height * feet - 90 * z).toInt(); var n = 0
            for (y in y0 until y0 + (85 * z).toInt()) for (x in x0 until x0 + (80 * z).toInt()) if (a.getPixel(x, y) != b.getPixel(x, y)) n++
            return n
        }
        assertTrue(moved(true) > 200); assertEquals(0, moved(false))
    }

    /** The first frames are drawn while another thread is still sketching. */
    @Test fun drawsWhileStillSketching() {
        val v = view(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        repeat(6) { v.draw(Canvas(b)) }
        assertTrue((0 until v.width step 40).map { b.getPixel(it, 300) }.toSet().size > 5)
    }

    /** Extra pictures have to stay small beside the ones they are made from. */
    @Test fun shadowsAreCheap() {
        val book = Blocks(1.8f, ctx.resources)
        for (b in Beast.entries) { val s = book.beast(b, true); assertTrue("$b", s.cast.bmp.byteCount * 8 < s.bmp.byteCount); assertEquals((s.shiver.cols + 1) * (s.shiver.rows + 1) * 2, s.shiver.takes[0].size) }
    }
}
