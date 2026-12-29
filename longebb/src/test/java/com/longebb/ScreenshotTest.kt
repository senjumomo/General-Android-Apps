package com.longebb

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.longebb.game.*
import com.longebb.ui.GameView
import com.longebb.ui.Mode
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Draws real frames of the game into longebb/screenshots, and drives it by touch. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenshotTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val wide = 1600
    private val high = 720

    private fun view() = GameView(ctx, ctx.resources.getFont(R.font.im_fell_pica), null).apply {
        measure(View.MeasureSpec.makeMeasureSpec(wide, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(high, View.MeasureSpec.EXACTLY))
        layout(0, 0, wide, high)
        clock = 2f
    }

    private fun shoot(v: GameView, name: String): Bitmap {
        val b = Bitmap.createBitmap(wide, high, Bitmap.Config.ARGB_8888)
        v.render(Canvas(b))
        File("screenshots").mkdirs()
        File("screenshots/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue("blank frame", (0 until wide step 40).map { b.getPixel(it, 300) }.toSet().size > 5)
        return b
    }

    private fun Sim.kit() {
        give(Item.HATCHET, 1); give(Item.PICK, 1); give(Item.TIMBER, 9); give(Item.FIBRE, 6); give(Item.SHELL, 4)
        give(Item.ROAST, 2); give(Item.GRAPES, 5); give(Item.JELLY, 3); give(Item.STONE, 7); slots[0].dur = 38
    }

    /** Stands the player in the thick of a biome, so each kind of ground gets looked at. */
    private fun at(b: Biome, seed: Long = 5) = Sim(seed).apply {
        kit()
        var best = -1
        for (cy in 4 until World.SIZE - 4) for (cx in 4 until World.SIZE - 4) {
            var n = 0
            for (dy in -3..3) for (dx in -4..4) if (world.biomeAt(cx + dx, cy + dy) == b) n++
            if (n > best && world.free(cx * 100f + 50, cy * 100f + 50, 20f)) { best = n; x = cx * 100f + 50; y = cy * 100f + 50 }
        }
        time = 60f
    }

    private fun play(name: String, s: Sim, m: Mode = Mode.PLAY) = view().let { it.sim = s; it.mode = m; it.advance(.02f); s.messageAge = 9f; shoot(it, name) }

    @Test fun title() { shoot(view(), "01_title") }

    @Test fun firstMorning() { play("02_morning", Sim(5).apply { time = 20f; y += 60 }) }

    @Test fun kelp() { play("03_kelp", at(Biome.KELP).apply { world.mobs += Mob(Beast.JELLY, x + 170, y + 60) }) }

    @Test fun coral() { play("04_coral", at(Biome.CORAL).apply { world.mobs += Mob(Beast.PINCHER, x + 180, y + 70); world.mobs += Mob(Beast.SKITTER, x - 210, y + 90) }) }

    @Test fun wrecks() { play("05_wrecks", at(Biome.WRECKS).apply { world.mobs += Mob(Beast.BOATBACK, x + 230, y + 60) }) }

    @Test fun salt() { play("06_salt", at(Biome.SALT)) }

    @Test fun night() {
        play("07_tide", at(Biome.SAND).apply {
            time = Sim.DAY * .8f
            world.add(Thing(Kind.FIRE, x + 70, y - 10).also { it.fuel = 90f })
            world.mobs += Mob(Beast.ANGLER, x + 380, y + 60).also { it.faceLeft = true }
            world.mobs += Mob(Beast.ANGLER, x - 370, y - 90)
        })
    }

    @Test fun camp() {
        play("08_camp", at(Biome.SAND, 8).apply {
            time = Sim.DAY * .66f; give(Item.OILSKIN, 1); wearing = true
            world.within(x - 300, y - 250, x + 300, y + 200) { it.y -= 0f }
            world.add(Thing(Kind.FIRE, x + 90, y + 20).also { it.fuel = 90f }); world.add(Thing(Kind.POT, x + 190, y + 10)); world.add(Thing(Kind.TENT, x - 120, y - 30))
        })
    }

    @Test fun crafting() { play("09_craft", Sim(5).apply { kit(); time = 60f }, Mode.CRAFT) }

    @Test fun lampMended() { play("10_lamp", Sim(5).apply { stage = 3; won = true; time = Sim.DAY * .8f; y += 90 }) }

    @Test fun everyDrawingCanBeDrawn() {
        val t = System.nanoTime()
        com.longebb.ui.Blocks(1.8f).warm()
        println("warm-up ${(System.nanoTime() - t) / 1_000_000} ms")
    }

    @Test fun kingTide() {
        play("11_king_tide", at(Biome.SALT).apply {
            time = Sim.DAY * 4.8f; lanternLit = true; give(Item.LANTERN, 1); health = 41f; belly = 33f; dry = 70f
            world.mobs += Mob(Beast.ANGLER, x + 215, y + 20).also { it.faceLeft = true }
        })
    }

    @Test fun menus() {
        val v = view().also { it.sim = Sim(5).apply { time = 60f } }
        for (m in listOf(Mode.PAUSE, Mode.HELP, Mode.CONFIRM, Mode.OVER, Mode.WON)) { v.mode = m; shoot(v, "menu_${m.name.lowercase()}") }
    }

    // ---- touch ----

    private fun touch(v: GameView, a: Int, x: Float, y: Float) {
        val e = MotionEvent.obtain(0, 0, a, x * high / 400, y * high / 400, 0)
        v.onTouchEvent(e); e.recycle()
    }

    private fun tap(v: GameView, x: Float, y: Float) {
        v.render(Canvas(Bitmap.createBitmap(wide, high, Bitmap.Config.ARGB_8888)))
        touch(v, MotionEvent.ACTION_DOWN, x, y); touch(v, MotionEvent.ACTION_UP, x, y)
    }

    @Test fun aWholeSessionByTouch() {
        val w = wide / (high / 400f)
        val v = view()
        tap(v, 16f + 170, 275f)
        assertEquals(Mode.PLAY, v.mode)
        val x0 = v.sim.x
        v.render(Canvas(Bitmap.createBitmap(wide, high, Bitmap.Config.ARGB_8888)))
        touch(v, MotionEvent.ACTION_DOWN, 120f, 250f); touch(v, MotionEvent.ACTION_MOVE, 200f, 250f)
        repeat(20) { v.advance(.05f) }
        touch(v, MotionEvent.ACTION_UP, 200f, 250f)
        assertTrue("walked", v.sim.x > x0 + 50)
        v.sim.slots.clear(); v.sim.give(Item.TIMBER, 5); v.sim.give(Item.SHELL, 5); v.sim.give(Item.FIBRE, 5)
        tap(v, w - 98, 36f)
        assertEquals(Mode.CRAFT, v.mode)
        tap(v, w / 2 - 200, 110f)
        assertTrue("crafted", v.sim.has(Item.HATCHET))
        tap(v, w / 2 + 250, 66f)
        assertEquals(Mode.PLAY, v.mode)
        v.sim.slots.clear(); v.sim.give(Item.GRAPES, 3); v.sim.belly = 50f
        tap(v, w / 2 - 5.5f * 37, 372f)
        assertEquals(59f, v.sim.belly, .1f)
        // Holding a slot opens its card, and Drop empties it.
        v.render(Canvas(Bitmap.createBitmap(wide, high, Bitmap.Config.ARGB_8888)))
        touch(v, MotionEvent.ACTION_DOWN, w / 2 - 5.5f * 37, 372f); repeat(10) { v.advance(.05f) }; touch(v, MotionEvent.ACTION_UP, w / 2 - 5.5f * 37, 372f)
        assertEquals(0, v.selected)
        tap(v, w / 2 + 116, 331f)
        assertFalse(v.sim.has(Item.GRAPES))
        // Leave and come back to the same world.
        v.sim.belly = 77f; val seed = v.sim.seed
        v.suspendGame()
        val again = view()
        tap(again, 16f + 170, 275f)
        assertEquals(seed, again.sim.seed); assertEquals(77f, again.sim.belly, .1f)
    }
}
