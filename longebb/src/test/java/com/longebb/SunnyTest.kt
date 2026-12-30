package com.longebb

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import com.longebb.game.Biome
import com.longebb.game.Hero
import com.longebb.game.Kind
import com.longebb.game.Sim
import com.longebb.ui.Blocks
import com.longebb.ui.CUT_WIDE
import com.longebb.ui.Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.math.abs

/** The one without a helmet. */
class SunnyTest : Studio() {
    /** Nothing may be drawn over the face: away from its edge it has to match the photograph. */
    @Test fun theFaceIsThePhotograph() {
        assumeTrue("no photograph here", Blocks.PHOTO in ctx.assets.list("")!!); Blocks.photographs = true
        val s = Blocks(2f, ctx.resources).helmet(Hero.SUNNY); val photo = ctx.assets.open(Blocks.PHOTO).use { BitmapFactory.decodeStream(it) }
        val z = CUT_WIDE / 480; val small = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(photo, 240, photo.height / 2, true), (CUT_WIDE * 2).toInt(), (CUT_WIDE * 2 * photo.height / photo.width).toInt(), true)
        var off = 0L; var n = 0
        for (py in 130..440 step 9) for (px in 30..230 step 9) {
            val a = s.bmp.getPixel(((2 + (px - 153) * z - s.left) * s.res).toInt(), ((5 + (py - 485) * z - s.top) * s.res).toInt()); val b = small.getPixel(px * small.width / 480, py * small.height / photo.height)
            off += abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b)); n += 3
        }
        assertTrue("off by ${off / n}", off / n < 12)
    }

    @Test fun picturesOfSunny() {
        fun out(phase: Float, set: Sim.() -> Unit = {}) = Sim(8, hero = Hero.SUNNY).let { s -> val w = at(Biome.SAND, 8); s.x = w.x; s.y = w.y; s.clear(150f); s.world.mobs.clear(); s.time = Sim.DAY * phase; s.kit(); s.set(); s }
        play("41_sunny", out(.3f)); play("42_sunny_night", out(.8f) { put(Kind.FIRE, 75f, -10f) { fuel = 90f }; put(Kind.BOULDER, -95f, -40f); faceLeft = true })
        val v = view(); v.mode = Mode.NEW; v.ui.hero = Hero.SUNNY; assertEquals(Hero.SUNNY, v.ui.hero)
        v.mode = Mode.JOURNAL; v.ui.journalTab = 2; v.journal.made += com.longebb.game.RECIPES.map { it.makes }; v.journal.caved = true; shoot(v, "44_people"); v.mode = Mode.NEW; shoot(v, "43_who_goes_out")
    }
}
