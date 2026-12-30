package com.headliners

import android.graphics.Bitmap
import android.graphics.Canvas
import com.headliners.game.*
import com.headliners.ui.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Contact sheets of the fighters, for looking over. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SheetTest {
    private fun save(b: Bitmap, n: String) = File("build/sheets/$n.png").also { it.parentFile!!.mkdirs() }.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }

    @Test fun portraits() {
        val b = Bitmap.createBitmap(1800, 1000, Bitmap.Config.ARGB_8888); b.eraseColor(0xFF8E9BB8.toInt()); val c = Canvas(b); val rig = Rig(Pen())
        for ((i, w) in Who.entries.withIndex()) { c.save(); c.translate(280f + i * 600, 970f); c.scale(3f, 3f); rig.draw(c, w, Poses.guard.getValue(w), DRESS.getValue(w)[0]); c.restore() }
        save(b, "portraits")
    }

    @Test fun moves() {
        for (w in Who.entries) {
            val all = Moves.all(w); val b = Bitmap.createBitmap(1960, 1360, Bitmap.Config.ARGB_8888); b.eraseColor(0xFF8E9BB8.toInt()); val c = Canvas(b); val rig = Rig(Pen())
            fun put(n: Int, set: Fighter.() -> Unit) { val f = Fighter(0, w); f.set(); c.save(); c.translate(130f + n % 7 * 280, 330f + n / 7 * 335); c.scale(.95f, .95f); val p = Poses.target(f, 1f).first
                rig.draw(c, w, p, DRESS.getValue(w)[0], if (f.act == Act.HURT || f.act == Act.FALL) Mood.HIT else if (f.act == Act.WIN) Mood.GRIN else Mood.EFFORT, 1f, 0f, if (f.move?.id == "puff") 1f else 0f); c.restore() }
            var n = 0
            for (m in all) put(n++) { begin(m); t = m.startup }
            for (a in listOf(Act.WALK, Act.CROUCH, Act.JUMP, Act.DASH, Act.BLOCK, Act.HURT, Act.FALL, Act.DOWN, Act.WIN, Act.LOSE)) put(n++) { set(a); t = 12; if (a == Act.WALK) vx = 5f; if (a == Act.DASH) vx = 9f }
            save(b, "moves_$w")
        }
    }
}
