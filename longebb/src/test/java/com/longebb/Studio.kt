package com.longebb

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.longebb.game.*
import com.longebb.ui.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Sets scenes up and photographs them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
abstract class Studio {
    /** Pictures taken here go in the repository, so nobody real may be in them. */
    @org.junit.Before fun noPhotographs() { Blocks.photographs = false }

    protected val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    protected fun view(wide: Int = 1600, high: Int = 720) = GameView(ctx, ctx.resources.getFont(R.font.im_fell_pica), null).apply {
        turn(wide, high)
        clock = 2f
    }

    /** What the phone does to the view when it is turned over. */
    protected fun GameView.turn(wide: Int, high: Int) {
        measure(View.MeasureSpec.makeMeasureSpec(wide, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(high, View.MeasureSpec.EXACTLY))
        layout(0, 0, wide, high)
    }

    protected fun shoot(v: GameView, name: String, dir: String = "screenshots"): Bitmap {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.render(Canvas(b))
        write(b, "$dir/$name.jpg")
        assertTrue("blank frame", (0 until 60).map { b.getPixel(v.width * it / 60, v.height * it / 60) }.toSet().size > 5)
        return b
    }

    protected fun write(b: Bitmap, to: String) { File(to).also { it.parentFile!!.mkdirs() }.outputStream().use { b.compress(if (to.endsWith(".jpg")) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, 88, it) } }

    protected fun Sim.kit() {
        slots.clear()
        give(Item.HATCHET, 1); give(Item.PICK, 1); give(Item.TIMBER, 9); give(Item.FIBRE, 6); give(Item.SHELL, 4)
        give(Item.ROAST, 2); give(Item.GRAPES, 5); give(Item.JELLY, 3); give(Item.STONE, 7); slots[0].dur = 38
    }

    /** Stands the player in the thick of a biome, so each kind of ground gets looked at. */
    protected fun at(b: Biome, seed: Long = 5, w: Sim.() -> Unit = {}) = Sim(seed).apply {
        kit(); w()
        var best = -1
        for (cy in 4 until World.SIZE - 4) for (cx in 4 until World.SIZE - 4) {
            var n = 0
            for (dy in -3..3) for (dx in -4..4) if (world.biomeAt(cx + dx, cy + dy) == b) n++
            if (n > best && world.free(cx * 100f + 50, cy * 100f + 50, 20f)) { best = n; x = cx * 100f + 50; y = cy * 100f + 50 }
        }
        time = 60f; bannerAge = 9f
    }

    protected fun Sim.clear(r: Float = 420f) { val gone = ArrayList<Thing>(); world.near(x, y, r) { gone += it }; gone.forEach { world.remove(it) } }
    protected fun Sim.put(k: Kind, dx: Float, dy: Float, set: Thing.() -> Unit = {}) = world.add(Thing(k, x + dx, y + dy).also { it.hp = 4; it.set() })

    protected fun play(name: String, s: Sim, m: Mode = Mode.PLAY, quiet: Boolean = true, w: Int = 1600, h: Int = 720, set: GameView.() -> Unit = {}) = view(w, h).let {
        s.world.mobs.forEach { q -> q.cooldown = 5f }
        s.log = it.journal; it.sim = s; it.mode = m; it.set(); it.advance(.02f)
        if (quiet) { s.messageAge = 9f; s.bannerAge = 9f }
        shoot(it, name)
    }

    /** A camp with most of what can be built in it. */
    protected fun camp(day: Int = 0, phase: Float = .5f) = at(Biome.SAND, 8).apply {
        clear(); time = Sim.DAY * (day + phase)
        give(Item.OILSKIN, 1); useSlot(slots.indexOfFirst { it.item == Item.OILSKIN }); give(Item.ROPE, 4); give(Item.BRASS, 2)
        put(Kind.HEARTH, 20f, 105f) { fuel = 200f }; put(Kind.BENCH, -150f, -40f); put(Kind.KILN, -260f, 20f); put(Kind.POT, 105f, 70f); put(Kind.TENT, 190f, -70f)
        put(Kind.CHEST, 90f, -50f) { store = arrayListOf(Slot(Item.TIMBER, 20), Slot(Item.STONE, 14), Slot(Item.CLAY, 9), Slot(Item.MEAT, 3, fresh = .4f), Slot(Item.GLASS, 2), Slot(Item.SCRAP, 8), Slot(Item.SHELL, 12)) }
        put(Kind.RACK, 290f, 60f) { count = 3 }; put(Kind.BARREL, 215f, 75f) { count = 2; regrow = 50f }; put(Kind.KELP_BED, -110f, 130f) { count = 1 }; put(Kind.TRAP, -230f, 160f)
        put(Kind.LAMP_POST, -40f, -90f) { fuel = 200f }; put(Kind.TIDE_BELL, 340f, -60f); put(Kind.SIGNPOST, -330f, -60f); put(Kind.DECOY, 370f, 150f) { fuel = 60f }
        for (k in 0..4) put(Kind.WALL, -100f + k * 50, 200f); put(Kind.GATE, 150f, 200f); put(Kind.WALL, 200f, 200f); put(Kind.WALL, 250f, 200f); put(Kind.SPIKES, 320f, 200f); put(Kind.BEDROLL, -20f, -10f); put(Kind.GLOW, 150f, 140f) { fuel = 100f }
    }

    protected fun below(seed: Long = 5) = Sim(seed).apply { kit(); clear(200f); put(Kind.CAVE_MOUTH, 50f, 0f); time = 60f; acting = true; repeat(4) { step(.05f) }; acting = false; cues.clear() }

    // ---- touch ----

    protected fun touch(v: GameView, a: Int, x: Float, y: Float) {
        val u = minOf(minOf(v.width, v.height) / 400f, maxOf(v.width, v.height) / 640f)
        val e = MotionEvent.obtain(0, 0, a, x * u, y * u, 0)
        v.onTouchEvent(e); e.recycle()
    }

    protected fun draw(v: GameView) = v.render(Canvas(Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)))

    protected fun tap(v: GameView, x: Float, y: Float) { draw(v); touch(v, MotionEvent.ACTION_DOWN, x, y); touch(v, MotionEvent.ACTION_UP, x, y) }

    /** Taps the middle of a button by name, and fails if it isn't on screen. */
    protected fun tap(v: GameView, id: String) {
        draw(v)
        val h = v.buttons().lastOrNull { it.id == id } ?: throw AssertionError("no $id among ${v.buttons().map { it.id }}")
        assertEquals("$id is covered", id, v.buttons().last { it.box.contains(h.box.centerX(), h.box.centerY()) }.id)
        tap(v, h.box.centerX(), h.box.centerY())
    }
}
