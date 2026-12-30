package com.longebb

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import com.longebb.game.*
import com.longebb.ui.*
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.GZIPInputStream

/** Drives the game by touch alone, and draws every picture once. */
class TouchTest : Studio() {
    /** Every picture on one sheet each, so they can be looked over. */
    @Test fun everyDrawingCanBeDrawn() {
        val t = System.nanoTime()
        val book = Blocks(1.8f, ctx.resources); book.warm()
        println("warm-up ${(System.nanoTime() - t) / 1_000_000} ms")
        fun sheet(name: String, cell: Int, across: Int, all: List<Sprite>) {
            val b = Bitmap.createBitmap(cell * across, cell * ((all.size + across - 1) / across), Bitmap.Config.ARGB_8888)
            val c = Canvas(b); c.drawColor(0xFF928364.toInt())
            all.forEachIndexed { k, s ->
                val z = minOf((cell - 8f) / s.bmp.width, (cell - 8f) / s.bmp.height, 1.6f)
                c.save(); c.translate(k % across * cell + (cell - s.bmp.width * z) / 2, k / across * cell + (cell - s.bmp.height * z) / 2); c.scale(z, z); c.drawBitmap(s.bmp, 0f, 0f, android.graphics.Paint(3)); c.restore()
            }
            write(b, "build/sheet_$name.png")
        }
        sheet("items", 100, 14, Item.entries.map { book.item(it) })
        val states = Kind.entries.filter { it != Kind.DROP && it != Kind.LIGHTHOUSE }.flatMap { k -> listOf(0f to 0, 9f to 0, 9f to 1, 0f to 1).mapNotNull { (g, n) -> book.thing(Thing(k, 0f, 0f, 1).also { it.regrow = g; it.count = n }) } }.distinct()
        sheet("things", 190, 9, states)
        sheet("beasts", 260, 6, Beast.entries.flatMap { listOf(book.beast(it, false), book.beast(it, true)) }.distinct())
        assertTrue(states.size > Kind.entries.size)
    }

    // ---- touch ----

    private fun touch(v: GameView, a: Int, x: Float, y: Float) {
        val u = minOf(v.height / 400f, v.width / 640f)
        val e = MotionEvent.obtain(0, 0, a, x * u, y * u, 0)
        v.onTouchEvent(e); e.recycle()
    }

    private fun draw(v: GameView) = v.render(Canvas(Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)))

    private fun tap(v: GameView, x: Float, y: Float) { draw(v); touch(v, MotionEvent.ACTION_DOWN, x, y); touch(v, MotionEvent.ACTION_UP, x, y) }

    /** Taps the middle of a button by name, and fails if it isn't on screen. */
    private fun tap(v: GameView, id: String) {
        draw(v)
        val h = v.buttons().lastOrNull { it.id == id } ?: throw AssertionError("no $id among ${v.buttons().map { it.id }}")
        assertEquals("$id is covered", id, v.buttons().last { it.box.contains(h.box.centerX(), h.box.centerY()) }.id)
        tap(v, h.box.centerX(), h.box.centerY())
    }

    @Test fun aWholeSessionByTouch() {
        val v = view()
        tap(v, "new"); assertEquals(Mode.NEW, v.mode)
        tap(v, "hero2"); assertEquals("locked", Hero.PIM, v.ui.hero)
        tap(v, "begin"); assertEquals(Mode.PLAY, v.mode); assertTrue(v.sim.gentle)
        val x0 = v.sim.x
        draw(v)
        touch(v, MotionEvent.ACTION_DOWN, 120f, 250f); touch(v, MotionEvent.ACTION_MOVE, 200f, 250f)
        repeat(20) { v.advance(.05f) }
        touch(v, MotionEvent.ACTION_UP, 200f, 250f)
        assertTrue("walked", v.sim.x > x0 + 50)
        // Craft a hatchet, and find out where a missing part comes from.
        v.sim.slots.clear(); v.sim.give(Item.TIMBER, 5); v.sim.give(Item.SHELL, 5); v.sim.give(Item.FIBRE, 5)
        tap(v, "craft"); assertEquals(Mode.CRAFT, v.mode)
        tap(v, "tab2"); tap(v, "pickHATCHET"); tap(v, "make"); assertTrue("crafted", v.sim.has(Item.HATCHET))
        tap(v, "pickSPADE"); tap(v, "needROPE"); assertEquals(Item.ROPE, v.ui.recipe); tap(v, "pin")
        tap(v, "close"); assertEquals(Mode.PLAY, v.mode)
        v.sim.take(Item.FIBRE, 9); v.sim.give(Item.FIBRE, 3); tap(v, "pinned"); assertTrue("made from the pin", v.sim.has(Item.ROPE)); assertNull(v.sim.pinned)
        // Eat from the pack, then from the gauge.
        v.sim.slots.clear(); v.sim.give(Item.GRAPES, 3); v.sim.belly = 50f
        tap(v, "slot0"); assertEquals(59f, v.sim.belly, .1f); tap(v, "eat"); assertEquals(68f, v.sim.belly, .1f)
        // Holding a slot opens its card, and Drop empties it.
        draw(v); val b = v.buttons().first { it.id == "slot0" }.box
        touch(v, MotionEvent.ACTION_DOWN, b.centerX(), b.centerY()); repeat(10) { v.advance(.05f) }; touch(v, MotionEvent.ACTION_UP, b.centerX(), b.centerY())
        assertEquals(0, v.ui.selected)
        tap(v, "drop0"); assertFalse(v.sim.has(Item.GRAPES))
        // Leave and come back to the same world.
        v.sim.belly = 77f; val seed = v.sim.seed
        v.suspendGame(); assertEquals(Mode.PAUSE, v.mode)
        val again = view()
        tap(again, "continue"); assertEquals(seed, again.sim.seed); assertEquals(77f, again.sim.belly, .1f); assertTrue(Item.HATCHET in again.journal.made)
    }

    @Test fun livingInkCanBeTurnedOff() {
        val v = view(); assertTrue("on to begin with", v.ui.ink); tap(v, "settings")
        tap(v, "ink"); assertFalse(v.ui.ink); assertFalse("kept", view().ui.ink)
        tap(v, "ink"); assertTrue(v.ui.ink); assertTrue(view().ui.ink); tap(v, "back"); assertEquals(Mode.TITLE, v.mode)
    }

    @Test fun buildingAndStoringByTouch() {
        val v = view(); tap(v, "new"); tap(v, "begin")
        v.sim.apply { clear(600f); world.mobs.clear(); slots.clear(); time = 60f; give(Item.CHEST, 1); give(Item.TIMBER, 12); x = World.MID + 300; y = World.MID + 200 }
        v.advance(.02f); tap(v, "slot0"); assertEquals(Item.CHEST, v.ui.placing); assertTrue("not down yet", v.sim.has(Item.CHEST))
        tap(v, "act"); assertFalse(v.sim.has(Item.CHEST)); assertNull(v.ui.placing)
        repeat(20) { v.advance(.05f) }
        draw(v); val act = v.buttons().first { it.id == "act" }.box
        touch(v, MotionEvent.ACTION_DOWN, act.centerX(), act.centerY()); repeat(4) { v.advance(.05f) }; touch(v, MotionEvent.ACTION_UP, act.centerX(), act.centerY())
        assertEquals(Mode.CHEST, v.mode)
        tap(v, "in0"); assertEquals(0, v.sim.count(Item.TIMBER)); tap(v, "out0"); assertEquals(12, v.sim.count(Item.TIMBER))
        tap(v, "close"); v.advance(.02f); tap(v, "takedown"); assertTrue(v.sim.has(Item.CHEST))
        tap(v, "map"); assertEquals(Mode.MAP, v.mode); tap(v, "close"); assertTrue(v.back()); assertEquals(Mode.PAUSE, v.mode)
        tap(v, "settings"); tap(v, "lefty"); assertTrue(v.ui.lefty); tap(v, "back"); tap(v, "journal"); tap(v, "page2"); tap(v, "back"); tap(v, "resume")
        assertEquals(Mode.PLAY, v.mode); draw(v); assertTrue("mirrored", v.buttons().first { it.id == "act" }.box.centerX() < 200)
        tap(v, 260f, 180f) // the right half is the walking half now, so this is a tap on the ground
        assertTrue(v.sim.errandActive)
    }

    /** A game saved on a phone by version 1 opens from the title screen. */
    @Test fun continuesAnOldSave() {
        File(ctx.filesDir, "world.sav").writeBytes(GZIPInputStream(javaClass.getResourceAsStream("/save_v1.sav.gz")!!).readBytes())
        val v = view(); tap(v, "continue"); assertEquals(Mode.PLAY, v.mode); assertEquals(42L, v.sim.seed); assertEquals(11, v.sim.count(Item.TIMBER))
        File(ctx.filesDir, "world.sav").writeBytes(ByteArray(40) { 9 })
        val w = view(); tap(w, "continue"); assertEquals("a bad save is kept, not wiped", Mode.TITLE, w.mode); assertTrue(File(ctx.filesDir, "world.sav.unread").exists())
    }
}
