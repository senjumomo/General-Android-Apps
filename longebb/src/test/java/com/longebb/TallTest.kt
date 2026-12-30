package com.longebb

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import com.longebb.game.*
import com.longebb.ui.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/** Plays with the phone upright, and turns it over halfway through. */
class TallTest : Studio() {
    private val shapes = listOf(720 to 1600, 1080 to 2244, 1264 to 2736, 720 to 1280, 960 to 1280, 1000 to 1080)

    private fun loaded() = camp().apply {
        give(Item.SCRAP, 6); give(Item.HIDE, 2); give(Item.TORCH, 1); give(Item.JAM, 2); give(Item.CLUB, 1); give(Item.GLASS, 3); belly = 40f; pinned = Item.CAPTAINS_CAKE
        for (b in Boon.entries) boons[b] = 30f
        world.mobs += Mob(Beast.SKITTER, x + 60, y + 40).also { it.cooldown = 9f }
    }

    @Test fun everythingCanBeReached() {
        // Where the buttons go doesn't depend on how much of the picture gets painted, so hardly any of it is.
        val speck = Canvas(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888))
        for ((w, h) in shapes) for ((v, lefty) in view(w, h).let { listOf(it to false, it to true) }) for (notch in listOf(0f, w * .08f)) for (m in Mode.entries) {
            if (v.mode == Mode.TITLE) v.sim = loaded().also { it.log = v.journal }
            v.mode = Mode.PLAY; v.ui.lefty = lefty; v.cutoutTop = notch; v.advance(.001f)
            v.mode = m; v.ui.chest = v.sim.world.built.first { it.kind == Kind.CHEST }; v.ui.recipe = Item.CAPTAINS_CAKE; v.ui.recipeBack += Item.ROPE to 1; v.ui.selected = if (m == Mode.PLAY) 9 else -1
            v.render(speck)
            val u = minOf(minOf(w, h) / 400f, maxOf(w, h) / 640f); val all = v.buttons()
            val where = "$m at ${w}x$h lefty=$lefty notch=$notch"
            assertTrue(where, all.isNotEmpty())
            for (b in all) if (b.id != "none" && b.box.width() < w / u) {
                val x = b.box.centerX(); val y = b.box.centerY()
                assertTrue("${b.id} is off the screen, $where", x in 8f..w / u - 8 && y in notch / u + 8..h / u - 8)
                assertEquals("${b.id} is covered, $where", b.id, all.last { it.box.contains(x, y) }.id)
            }
        }
    }

    @Test fun aSessionHeldUpright() {
        val v = view(720, 1600)
        tap(v, "new"); tap(v, "hero4"); assertEquals(Hero.SUNNY, v.ui.hero); tap(v, "hard"); assertFalse(v.ui.gentle); tap(v, "gentle"); tap(v, "begin"); assertEquals(Mode.PLAY, v.mode)
        val x0 = v.sim.x; draw(v)
        touch(v, MotionEvent.ACTION_DOWN, 100f, 640f); touch(v, MotionEvent.ACTION_MOVE, 160f, 640f); repeat(20) { v.advance(.05f) }; touch(v, MotionEvent.ACTION_UP, 160f, 640f)
        assertTrue("walked", v.sim.x > x0 + 50)
        v.sim.apply { clear(700f); world.mobs.clear(); slots.clear(); give(Item.TIMBER, 5); give(Item.SHELL, 5); give(Item.FIBRE, 5) }
        tap(v, "craft"); tap(v, "tab2"); tap(v, "pickHATCHET"); tap(v, "make"); assertTrue(v.sim.has(Item.HATCHET))
        tap(v, "pickSPADE"); tap(v, "needROPE"); assertEquals(Item.ROPE, v.ui.recipe); tap(v, "recipeback"); assertEquals(Item.SPADE, v.ui.recipe); tap(v, "close")
        // The second row of the pack, and the card that opens over it.
        v.sim.slots.clear(); for (i in Item.entries.filter { it.stack > 1 }.take(11)) v.sim.give(i, 2)
        val i = v.sim.slots[10].item
        draw(v); val b = v.buttons().first { it.id == "slot10" }.box
        touch(v, MotionEvent.ACTION_DOWN, b.centerX(), b.centerY()); repeat(10) { v.advance(.05f) }; touch(v, MotionEvent.ACTION_UP, b.centerX(), b.centerY())
        assertEquals(10, v.ui.selected); tap(v, "drop10"); assertFalse(v.sim.has(i))
        // A tap on open ground, well above the thumbs, goes to the spot under the finger.
        v.sim.apply { world.things.filter { it.kind == Kind.DROP }.forEach { world.remove(it) } }
        val at = v.sim.x to v.sim.y
        tap(v, 300f, 330f); assertTrue(v.sim.errandActive)
        val (ex, ey) = v.sim.errandSpot
        assertEquals("across", (300f - 200) * 640 / 400, ex - at.first, 1f)
        assertEquals("up", (330f - 1600 / 1.8f / 2) * 640 / 400 / Scene.TILT, ey - at.second, 1f)
    }

    @Test fun turningThePhoneOverLosesNothing() {
        val v = view(1600, 720); tap(v, "new"); tap(v, "begin"); v.advance(.02f)
        val s = v.sim; val art = v.scene
        draw(v); touch(v, MotionEvent.ACTION_DOWN, 120f, 250f); touch(v, MotionEvent.ACTION_MOVE, 200f, 250f); v.advance(.05f)
        v.turn(720, 1600); v.advance(.05f)
        assertSame(s, v.sim); assertEquals(Mode.PLAY, v.mode); assertSame("the drawings are kept", art, v.scene)
        assertEquals("a finger from before the turn no longer steers", 0f, v.sim.moveX, 0f); assertTrue(v.sim.upright)
        tap(v, "map"); v.turn(1600, 720); assertEquals(Mode.MAP, v.mode); tap(v, "close"); v.advance(.02f); assertFalse(v.sim.upright); assertSame(s, v.sim)
    }

    @Test fun theScreenCanBeHeldStill() {
        val v = view(720, 1600); val asked = ArrayList<Turn>(); v.onTurn = { asked += it }
        assertEquals(Turn.AUTO, v.ui.turn); tap(v, "settings")
        tap(v, "turn"); assertEquals("kept", Turn.WIDE, view().ui.turn); tap(v, "turn"); assertEquals(Turn.TALL, view().ui.turn); tap(v, "turn")
        assertEquals(listOf(Turn.WIDE, Turn.TALL, Turn.AUTO), asked)
    }

    /** Night after night on an upright screen, no beast steps out of thin air in plain view. */
    @Test fun nothingAppearsInPlainView() {
        var came = 0
        for (seed in 1L..6L) {
            val s = at(Biome.SAND, seed); s.upright = true; s.time = Sim.DAY * 9.5f
            repeat(3000) {
                s.health = 100f; s.belly = 100f; s.dry = 100f; s.nerve = 100f
                val before = s.world.mobs.toSet(); s.step(.05f)
                for (m in s.world.mobs) if (m !in before) { came++; assertTrue("${m.beast} at ${m.x - s.x}, ${m.y - s.y}", abs(m.x - s.x) > 330f || hypot(m.x - s.x, m.y - s.y) > 1000f) }
            }
        }
        assertTrue("$came came", came > 5)
    }
}
