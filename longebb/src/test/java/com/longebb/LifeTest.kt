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
import com.longebb.ui.Bend
import com.longebb.ui.Bleed
import com.longebb.ui.Blocks
import com.longebb.ui.GameView
import com.longebb.ui.Mode
import com.longebb.ui.Move
import com.longebb.ui.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/** Limbs, firelight on things, moving water, shapes close to the eye and a page that loses its nerve. */
class LifeTest : Studio() {
    private fun blank(w: Int, h: Int, color: Int = 0xFF928364.toInt()) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.eraseColor(color) }
    private fun Bitmap.pixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
    private fun differ(a: Bitmap, b: Bitmap): Int { val x = a.pixels(); val y = b.pixels(); return x.indices.count { abs(Color.green(x[it]) - Color.green(y[it])) > 24 } }
    private fun GameView.frame(at: Float = 2f) = blank(width, height).also { clock = at; render(Canvas(it)) }
    private fun watch(s: Sim, ink: Boolean = true) = view().apply { sim = s; mode = Mode.PLAY; ui.ink = ink; s.step(.001f); s.cues.clear(); s.messageAge = 99f }

    /** Every creature resting, in mid stride and about to bite, for looking over. */
    @Test fun creaturesInMotion() {
        val b = blank(2000, 960); val c = Canvas(b); val scene = view().scene; var x = 0f; var y = 0f; var high = 0f
        for (q in Beast.entries) { val o = scene.blocks.beast(q, true); val z = if (q.boss) .72f else 1.25f; val w = (o.w + 14) * z
            if (x + w * 3 > 2000) { x = 0f; y += high; high = 0f }; high = maxOf(high, (o.h + 28) * z)
            for (k in 0..2) { val m = Mob(q, 0f, 0f).also { it.awake = true; if (k == 1) { it.gait = 1f; it.walk = 60f }; if (k == 2) it.windup = .1f }
                c.save(); c.translate(x - o.left * z + 6, y - o.top * z + 18); c.scale(z, z); scene.beast(c, m, 1.3f); c.restore(); x += w } }
        write(b, "screenshots/35_creatures.jpg")
    }

    @Test fun takenApartAndPutBackTogetherIsTheSameCreature() {
        val book = Blocks(1.2f, ctx.resources)
        for (q in Beast.entries) {
            val whole = book.beast(q, true); val rig = book.rig(q, true)
            assertEquals("$q", rig.joints.size, rig.parts.size)
            if (q != Beast.URCHIN) assertTrue("$q has nothing to move", rig.joints.isNotEmpty())
            fun Canvas.lay(s: com.longebb.ui.Sprite) = drawBitmap(s.bmp, (s.left - whole.left) * s.res, (s.top - whole.top) * s.res, null)
            val a = blank(whole.bmp.width, whole.bmp.height); Canvas(a).lay(whole)
            val b = blank(whole.bmp.width, whole.bmp.height); Canvas(b).apply { for (front in listOf(false, true)) { if (front) lay(rig.body); rig.joints.forEachIndexed { i, j -> if (j.front == front) lay(rig.parts[i]) } } }
            val back = 0xFF928364.toInt(); val x = a.pixels(); val y = b.pixels()
            // A nervous nib never lands twice in the same place, so the outlines may differ a little, but no piece may be missing.
            val inked = x.count { it != back }; val again = y.count { it != back }; val odd = x.indices.count { (x[it] == back) != (y[it] == back) }
            assertTrue("$q: $odd odd, $inked whole, $again in pieces", odd < inked * .25f && abs(again - inked) < inked * .08f)
        }
    }

    @Test fun legsWalkAndJawsOpen() {
        val scene = view().scene
        fun shot(q: Beast, set: Mob.() -> Unit) = blank(500, 400).also { val c = Canvas(it); c.translate(250f, 320f); scene.beast(c, Mob(q, 0f, 0f).also { m -> m.awake = true; m.set() }, 1f) }
        // The bob repeats every half stride, so only the legs can tell these two apart.
        val step = 3.14159f / .09f
        assertTrue(differ(shot(Beast.PINCHER) { gait = 1f; walk = step * .5f }, shot(Beast.PINCHER) { gait = 1f; walk = step * 1.5f }) > 400)
        val book = Blocks(1f, ctx.resources)
        for (q in listOf(Beast.PINCHER, Beast.ANGLER, Beast.EEL, Beast.HOLLOW, Beast.MIMIC, Beast.WIDOW, Beast.BOATBACK)) assertTrue("$q", book.rig(q, true).joints.any { it.move == Move.BITE })
        for (q in listOf(Beast.SKITTER, Beast.PINCHER, Beast.HOLLOW, Beast.TOLLER, Beast.MITE, Beast.BOATBACK)) assertTrue("$q", book.rig(q, true).joints.count { it.move == Move.STEP } >= 2)
    }

    @Test fun legsRestWhenTheBeastDoes() {
        val s = at(Biome.SAND, 8).apply { clear(600f); world.mobs.clear(); time = 60f }; val m = Mob(Beast.SKITTER, s.x + 90, s.y); s.world.mobs += m
        repeat(10) { s.step(.05f) }; assertTrue("running from you", m.gait > .5f)
        m.pinned = 5f; repeat(10) { s.step(.05f) }
        val calm = Mob(Beast.MIMIC, s.x + 200, s.y).also { it.gait = 1f }; s.world.mobs += calm; repeat(10) { s.step(.05f) }; assertEquals(0f, calm.gait, .01f)
    }

    /** One rock either side of a fire: each has to be brighter on the side that faces it. */
    @Test fun rocksGlowTowardTheFire() {
        val s = at(Biome.SAND, 8).apply { clear(700f); world.mobs.clear(); time = Sim.DAY * .8f; put(Kind.FIRE, 0f, -120f) { fuel = 90f }; put(Kind.BOULDER, -95f, -120f); put(Kind.BOULDER, 95f, -120f) }
        val v = watch(s); val b = v.frame(); val z = v.height / 600f
        fun light(dx: Float): Float { var sum = 0f; var n = 0; val cx = v.width / 2 + dx * z; val cy = v.height * .76f + (-120 * Scene.TILT - 28) * z
            for (y in (cy - 16 * z).toInt()..(cy + 16 * z).toInt()) for (x in (cx - 9 * z).toInt()..(cx + 9 * z).toInt()) { sum += Color.luminance(b.getPixel(x, y)); n++ }; return sum / n }
        assertTrue("left rock", light(-95f + 24) > light(-95f - 22) * 1.5f)
        assertTrue("right rock", light(95f - 22) > light(95f + 24) * 1.5f)
    }

    /** Lit from any side, whoever you are playing has to stand out. */
    @Test fun thePlayerStaysEasyToSee() {
        for ((dx, dy) in listOf(80f to 0f, -80f to 0f, 0f to 60f, 0f to -60f)) {
            val s = at(Biome.SAND, 8).apply { clear(700f); world.mobs.clear(); time = Sim.DAY * .8f; put(Kind.FIRE, dx, dy) { fuel = 90f } }
            fun helmet(ink: Boolean): Float { val v = watch(s, ink); val b = v.frame(); val z = v.height / 600f; var sum = 0f; var n = 0
                for (y in -112..-84 step 2) for (x in -20..20 step 2) { sum += Color.luminance(b.getPixel((v.width / 2 + x * z).toInt(), (v.height * .76f + y * z).toInt())); n++ }; return sum / n }
            val on = helmet(true); val off = helmet(false); assertTrue("fire at $dx,$dy: $on against $off", on > off * .5f)
        }
    }

    /** Kelp in front of you goes thin, however it is drawn. */
    @Test fun kelpStillFadesInFrontOfYou() {
        for (ink in listOf(true, false)) {
            // The same kelp just beside the reach of the fade, so the fade is the only difference.
            fun trunk(dx: Float): Int { val b = watch(at(Biome.SAND, 8).apply { clear(700f); world.mobs.clear(); time = Sim.DAY * .3f; put(Kind.MAST_KELP, dx, 100f) }, ink).frame(); val z = b.height / 600f
                var sum = 0; for (k in -4..4) sum += Color.green(b.getPixel((b.width / 2 + (dx + k) * z).toInt(), (b.height * .76f + (100 * Scene.TILT - 60) * z).toInt())); return sum / 9 }
            val thin = trunk(0f); val solid = trunk(75f); assertTrue("ink=$ink: thin $thin, solid $solid", thin > solid + 15)
        }
    }

    @Test fun waterMovesTheGroundOnlyOutsideTheLight() {
        val scene = view().scene; val f = scene.javaClass.getDeclaredField("ripples").also { it.isAccessible = true }.get(scene) as com.longebb.ui.Ripples
        f.set(1f, listOf(com.longebb.game.Light(0f, 0f, 200f, true, 44f)), 1f)
        assertEquals(0f, f.depth(40f, 20f), 0f); assertEquals(1f, f.depth(400f, 0f), 0f); assertTrue(f.depth(185f, 0f) in .01f.. .99f)
        f.set(0f, emptyList(), 1f); assertEquals(0f, f.depth(400f, 0f), 0f)
    }

    @Test fun aBentPageCanStillBeTapped() {
        val b = Bend().apply { set(1f, 1000f, 700f, 3f) }
        b.at(1000f, 700f); assertEquals("steady underfoot", 0f, hypot(b.ox, b.oy), 0f); b.at(1050f, 700f); assertEquals(0f, hypot(b.ox, b.oy), 0f)
        var most = 0f
        for (dx in -600..600 step 100) for (dy in -300..300 step 60) {
            b.at(1000f + dx, 700f + dy); most = maxOf(most, hypot(b.ox, b.oy)); val (x, y) = b.undo(1000f + dx + b.ox, 700f + dy + b.oy)
            assertEquals(1000f + dx, x, 1.5f); assertEquals(700f + dy, y, 1.5f)
        }
        assertTrue("it does bend: $most", most in 18f..90f)
        b.set(0f, 1000f, 700f, 3f); b.at(1500f, 700f); assertEquals(0f, b.ox, 0f)
    }

    /** However bad it gets, the ink stays out of the middle, and nothing close to the eye covers it either. */
    @Test fun theMiddleOfThePageStaysClear() {
        val ink = Bitmap.createBitmap(1333, 600, Bitmap.Config.ARGB_8888); var worst = 0
        for (k in 0..11) { ink.eraseColor(0); Bleed().draw(Canvas(ink), 1333f, 600f, 1f, k * .37f)
            for (y in 170..430 step 13) for (x in 400..930 step 13) worst = maxOf(worst, Color.alpha(ink.getPixel(x, y)))
            assertTrue("corners soak", Color.alpha(ink.getPixel(6, 6)) > 200) }
        assertTrue("ink in the middle: $worst", worst < 60)
        val s = at(Biome.KELP); val near = view().scene.near; var seen = false
        for (k in 0..40) { ink.eraseColor(0); near.draw(Canvas(ink), s.world, s.x + k * 61, s.y + k * 23, 1333f, 600f, k * .3f)
            for (y in 0 until 600 step 20) { if (y in 120..460) for (x in 540..790 step 11) assertTrue("covered at $x,$y", Color.alpha(ink.getPixel(x, y)) < 20); if (Color.alpha(ink.getPixel(60, y)) > 100) seen = true } }
        assertTrue("shapes at the sides", seen)
    }

    @Test fun steadyNerveLeavesThePageAlone() {
        val v = watch(at(Biome.SAND, 8).apply { nerve = 100f }); v.frame()
        val bend = v.scene.javaClass.getDeclaredField("bend").also { it.isAccessible = true }.get(v.scene) as Bend
        assertFalse(bend.on); v.sim.nerve = 10f; v.frame(); assertTrue(bend.on); v.ui.ink = false; v.frame(); assertFalse(bend.on)
    }

    @Test fun newPictures() {
        play("36_firelight", at(Biome.SAND, 8).apply { clear(150f); world.mobs.clear(); time = Sim.DAY * .8f; put(Kind.FIRE, 70f, -10f) { fuel = 90f }; put(Kind.BOULDER, 190f, 10f); put(Kind.BOULDER, -90f, -50f); put(Kind.CHEST, 80f, -110f); world.mobs += Mob(Beast.PINCHER, x - 130, y + 70); world.mobs += Mob(Beast.SKITTER, x + 20, y + 90) })
        play("37_losing_nerve", at(Biome.KELP).apply { clear(130f); nerve = 9f; time = Sim.DAY * .3f }); play("38_frayed_night", at(Biome.CORAL).apply { clear(130f); nerve = 5f; time = Sim.DAY * .8f; put(Kind.FIRE, 70f, -10f) { fuel = 90f }; give(Item.CLUB, 1) })
        play("39_close_by", at(Biome.SALT)); play("40_tide_coming", at(Biome.CORAL, 8).apply { clear(120f); put(Kind.FIRE, 70f, -10f) { fuel = 90f }; time = Sim.DAY * .66f })
    }
}
