package com.headliners

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.headliners.game.*
import com.headliners.ui.*
import org.junit.Assert.assertTrue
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

    private fun rig() = Art(ApplicationProvider.getApplicationContext<android.content.Context>().assets).let { Rig(it, Glow(it), true) }

    @Test fun portraits() {
        val b = Bitmap.createBitmap(1800, 1000, Bitmap.Config.ARGB_8888); b.eraseColor(0xFF39415A.toInt()); val c = Canvas(b); val rig = rig()
        for ((i, w) in Who.entries.withIndex()) { c.save(); c.translate(280f + i * 600, 970f); c.scale(3.2f, 3.2f); rig.draw(c, w, rig.still(w, 0), 0); c.restore() }
        save(b, "portraits")
    }

    /** Every move and state has a rendered frame close to the pose it asks for. */
    @Test fun moves() {
        val rig = rig()
        for (w in Who.entries) for (dress in 0..1) {
            val b = Bitmap.createBitmap(1960, 1360, Bitmap.Config.ARGB_8888); b.eraseColor(0xFF39415A.toInt()); val c = Canvas(b); val reel = rig.reel(w, dress); var n = 0
            fun put(name: String, set: Fighter.() -> Unit) { val f = Fighter(0, w); f.set(); val v = Poses.target(f, 1f).first.v.copyOf(); if (f.move?.id == "puff") v[Pose.PUFF] = .9f
                val q = reel.pick(v, null); assertTrue("$w $dress $name ${Pose.gap(q.v, v)}", Pose.gap(q.v, v) < 16f)
                c.save(); c.translate(130f + n % 7 * 280, 330f + n / 7 * 335); c.scale(1.05f, 1.05f); rig.draw(c, w, q, dress); c.restore(); n++ }
            for (m in Moves.all(w)) put(m.id) { begin(m); t = m.startup }
            for (a in listOf(Act.WALK, Act.CROUCH, Act.JUMP, Act.DASH, Act.BLOCK, Act.HURT, Act.FALL, Act.DOWN, Act.WIN, Act.LOSE)) put("$a") { set(a); t = 12; if (a == Act.WALK) vx = 5f; if (a == Act.DASH) vx = 9f }
            save(b, "moves_$w$dress")
        }
    }
}
