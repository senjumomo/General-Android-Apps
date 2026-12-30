package com.headliners

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.headliners.game.*
import com.headliners.ui.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Draws each screen, and plays by touch. Pictures kept in the repository use the drawn faces: nobody real may be in them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun view(w: Int = 1600, h: Int = 720, real: Boolean = false) = GameView(ctx, null, real).apply { measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); layout(0, 0, w, h); clock = 1f }

    /** Once for the repository, and once with the photographs into the build folder, for looking over. */
    private fun shoot(name: String, w: Int = 1600, h: Int = 720, keep: Boolean = true, set: GameView.() -> Unit) {
        for (real in listOf(false, true)) { if (!real && !keep) continue
            val v = view(w, h, real); v.set(); val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); v.render(Canvas(b))
            for (x in v.buttons()) assertTrue("$name ${x.id} ${x.box}", x.box.left >= 0 && x.box.right <= v.width * 720f / v.height + 1 && x.box.bottom <= 720)
            File(if (real) "build/real" else "screenshots").also { it.mkdirs() }.resolve("$name.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) } }
    }

    private fun GameView.run(n: Int) { repeat(n) { clock += 1 / 60f; fight?.let { if (mode == Mode.FIGHT) tick(it) } } }
    private fun GameView.match(a: Who, b: Who, at: Place, gap: Float = 170f) { play = Play.TRAINING; picks = arrayOf(a, b); place = at; start(); run(116); val g = fight!!; g.f[0].x = 1100 - gap / 2; g.f[1].x = 1100 + gap / 2; g.f.forEach { it.meter = 100f }; run(12) }

    @Test fun menus() {
        shoot("01_title") {}
        shoot("02_select") { press("play:ARCADE") }
        shoot("03_versus_select") { press("play:VERSUS"); press("pick:RED") }
        shoot("04_moves") { press("moves") }
        shoot("05_settings") { press("settings") }
        shoot("06_versus") { play = Play.VERSUS; picks = arrayOf(Who.RED, Who.BASS); place = Place.SUNSET; start(); billing = .8f }
    }

    @Test fun fights() {
        shoot("10_hook") { match(Who.FLAG, Who.BASS, Place.MAIN, 130f); repeat(3) { fight!!.f[0].pad.press(Button.PUNCH); run(12) }; run(4) }
        shoot("11_flag_whip") { match(Who.FLAG, Who.RED, Place.SUNSET, 280f); fight!!.f[0].pad.press(Button.SPECIAL); run(18) }
        shoot("12_bucket_toss") { match(Who.RED, Who.BASS, Place.LATE, 420f); fight!!.f[0].pad.press(Button.SPECIAL); run(28) }
        shoot("13_super_cut_in") { match(Who.RED, Who.FLAG, Place.MAIN, 420f); fight!!.f[0].pad.press(Button.SUPER); run(26) }
        shoot("14_ice_bucket") { match(Who.RED, Who.FLAG, Place.MAIN, 420f); fight!!.f[0].pad.press(Button.SUPER); run(103) }
        shoot("15_wall_of_sound") { match(Who.BASS, Who.RED, Place.LATE, 460f); fight!!.f[0].pad.press(Button.SUPER); run(108) }
        shoot("16_finale") { match(Who.FLAG, Who.BASS, Place.SUNSET, 460f); fight!!.f[0].pad.press(Button.SUPER); run(120) }
        shoot("17_mirror") { match(Who.BASS, Who.BASS, Place.SUNSET, 260f) }
        shoot("18_two_players") { match(Who.FLAG, Who.RED, Place.LATE, 300f); play = Play.DUO }
        shoot("19_ko") { play = Play.DUO; picks = arrayOf(Who.FLAG, Who.RED); start(); run(116); val g = fight!!; g.f[1].hp = 5; g.f[0].x = 1050f; g.f[1].x = 1170f; g.f[0].pad.press(Button.KICK); run(34) }
        shoot("20_result") { play = Play.DUO; picks = arrayOf(Who.BASS, Who.FLAG); start(); run(116); val g = fight!!; g.f[1].hp = 5; g.f[1].rounds = 0; g.f[0].rounds = 1; g.f[0].x = 1050f; g.f[1].x = 1170f; g.f[0].pad.press(Button.KICK); run(330); play = Play.ARCADE }
        shoot("21_pyro", keep = false) { match(Who.FLAG, Who.BASS, Place.MAIN, 120f); fight!!.f[0].pad.y = -1f; fight!!.f[0].pad.press(Button.SPECIAL); fight!!.step(); run(12) }
        shoot("tablet", 1280, 960, keep = false) { match(Who.FLAG, Who.BASS, Place.LATE, 900f); run(60) }
        shoot("tablet_title", 1280, 960, keep = false) {}
        shoot("tablet_select", 1280, 960, keep = false) { press("play:VERSUS") }
    }

    private fun GameView.ki(x: Float = 0f, y: Float = 0f, i: Int = 0) { fight!!.f[i].pad.x = x; fight!!.f[i].pad.y = y; fight!!.f[i].pad.press(Button.KI); fight!!.step() }

    @Test fun energy() {
        ctx.getSharedPreferences("headliners", 0).edit().clear().commit(); val on = { v: GameView -> ctx.getSharedPreferences("headliners", 0).edit().putBoolean("zed", true).commit(); v }
        shoot("30_settings_z") { on(this).press("settings") }
        shoot("31_z_moves") { on(this).press("moves"); press("zpage") }
        shoot("32_gathering") { on(this).match(Who.FLAG, Who.RED, Place.SUNSET, 620f); ki(1f); run(33) }
        shoot("33_kamehameha") { on(this).match(Who.FLAG, Who.RED, Place.SUNSET, 620f); ki(1f); run(60) }
        shoot("34_ki_blasts") { on(this).match(Who.RED, Who.BASS, Place.MAIN, 620f); ki(); run(28) }
        shoot("35_powering_up") { on(this).match(Who.BASS, Who.FLAG, Place.LATE, 620f); fight!!.f[0].meter = 20f; ki(0f, -1f); run(16) }
        shoot("36_golden") { on(this).match(Who.FLAG, Who.BASS, Place.MAIN, 420f); ki(0f, -1f); run(70) }
        shoot("37_beam_clash") { on(this).match(Who.FLAG, Who.BASS, Place.LATE, 760f); fight!!.f[1].golden = 500; fight!!.f[1].pad.x = -1f; fight!!.f[1].pad.press(Button.KI); ki(1f); run(64) }
        shoot("38_final_flash") { on(this).match(Who.BASS, Who.RED, Place.SUNSET, 620f); fight!!.f[0].pad.y = -1f; fight!!.f[0].pad.press(Button.SUPER); fight!!.step(); run(108) }
        shoot("39_beam_cannon") { on(this).match(Who.RED, Who.FLAG, Place.MAIN, 620f); fight!!.f[0].golden = 500; fight!!.f[0].pad.y = -1f; fight!!.f[0].pad.press(Button.SUPER); fight!!.step(); run(90) }
        shoot("40_spirit_bomb") { on(this).match(Who.FLAG, Who.RED, Place.MAIN, 620f); fight!!.f[0].pad.y = -1f; fight!!.f[0].pad.press(Button.SUPER); fight!!.step(); run(100) }
        ctx.getSharedPreferences("headliners", 0).edit().clear().commit()
    }

    /** The switch puts the button on the screen and takes it off again. */
    @Test fun zModeIsOffUntilSwitchedOn() {
        val v = view(); v.play = Play.TRAINING; v.start(); v.run(117); val g = v.fight!!; assertFalse(g.zed); val x = 1600f - 34 - 222
        v.touch(MotionEvent.ACTION_DOWN, x, 378f); v.run(2); assertNull(g.f[0].move); v.touch(MotionEvent.ACTION_UP, x, 378f)
        v.tap("pause"); v.tap("settings"); v.tap("zed"); v.back(); v.tap("resume"); assertTrue(g.zed)
        v.touch(MotionEvent.ACTION_DOWN, x, 378f); v.run(2); assertEquals("ki", g.f[0].move?.id); v.touch(MotionEvent.ACTION_UP, x, 378f)
        v.press("zed"); assertFalse(g.zed)
    }

    /** Two computer players for a few seconds, frame by frame, to watch how it moves: FILM=1, then ffmpeg over build/film. */
    @Test fun film() {
        org.junit.Assume.assumeTrue(System.getenv("FILM") != null)
        val pool = java.util.concurrent.Executors.newFixedThreadPool(2); val name = System.getenv("FILM"); org.junit.Assume.assumeFalse(name.startsWith("z")); val dir = File("build/film").also { it.deleteRecursively(); it.mkdirs() }; var n = 0
        for ((a, b, at) in if (System.getenv("FILM") == "flag") listOf(Triple(Who.FLAG, Who.FLAG, Place.MAIN)) else listOf(Triple(Who.FLAG, Who.RED, Place.MAIN), Triple(Who.BASS, Who.FLAG, Place.SUNSET), Triple(Who.RED, Who.BASS, Place.LATE))) {
            val v = view(1280, 576, true); v.play = Play.VERSUS; v.picks = arrayOf(a, b); v.place = at; v.start(); v.demo = Brain(0, 4, 3); v.run(20)
            repeat(95 + 270) { v.run(1); val p = Bitmap.createBitmap(1280, 576, Bitmap.Config.ARGB_8888); v.render(Canvas(p)); val f = File(dir, "%05d.jpg".format(n++)); if (n % 8 == 0) pool.submit {}.get(); pool.submit { f.outputStream().use { p.compress(Bitmap.CompressFormat.JPEG, 90, it) }; p.recycle() } }
        }
        pool.shutdown(); pool.awaitTermination(1, java.util.concurrent.TimeUnit.MINUTES)
    }

    /** A tour of Z Mode, into build/film/z0 and so on: FILM=z for all of it, FILM=z3 for one scene. */
    @Test fun tour() {
        val only = System.getenv("FILM"); org.junit.Assume.assumeTrue(only != null && only.startsWith("z")); val pool = java.util.concurrent.Executors.newFixedThreadPool(3)
        class Scene(val a: Who, val b: Who, val at: Place, val gap: Float, val long: Int, val play: GameView.(Int) -> Unit)
        // Played on a keyboard: A and D walk, S is down, J punches, U is KI and O the super.
        fun GameView.key(code: Int, down: Boolean = true) { if (down) onKeyDown(code, KeyEvent(KeyEvent.ACTION_DOWN, code)) else onKeyUp(code, KeyEvent(KeyEvent.ACTION_UP, code)) }
        fun GameView.keys(t: Int, at: Int, vararg codes: Int, hold: Int = 3) { if (t == at) codes.forEach { key(it) }; if (t == at + hold) codes.forEach { key(it, false) } }
        val U = KeyEvent.KEYCODE_U; val S = KeyEvent.KEYCODE_S; val A = KeyEvent.KEYCODE_A; val D = KeyEvent.KEYCODE_D; val O = KeyEvent.KEYCODE_O; val J = KeyEvent.KEYCODE_J
        val all = listOf(
            Scene(Who.FLAG, Who.RED, Place.SUNSET, 620f, 175) { t -> keys(t, 5, U); keys(t, 55, D, U) },
            Scene(Who.BASS, Who.FLAG, Place.LATE, 560f, 300) { t -> if (t < 60) fight!!.f[0].meter = 30f + t; keys(t, 4, S, U, hold = 120); keys(t, 175, A, U); for (k in 0..4) keys(t, 201 + k * 9, J) },
            Scene(Who.FLAG, Who.BASS, Place.MAIN, 760f, 215) { t -> keys(t, 5, D, U); if (t == 24) ki(-1f, i = 1); if (t > 50 && t % 11 == 0) fight!!.f[1].pad.press(Button.PUNCH); if (t > 85 && t % 5 == 0 && fight!!.clash != null) { key(J); key(J, false) } },
            Scene(Who.RED, Who.FLAG, Place.LATE, 520f, 185) { t -> if (t == 0) fight!!.f[0].golden = 600; keys(t, 6, S, O) },
            Scene(Who.BASS, Who.RED, Place.SUNSET, 620f, 215) { t -> keys(t, 6, S, O) },
            Scene(Who.FLAG, Who.RED, Place.MAIN, 620f, 235) { t -> if (t == 0) fight!!.f[0].golden = 600; keys(t, 6, S, O) },
            Scene(Who.RED, Who.BASS, Place.SUNSET, 520f, 420) { t -> if (t == 0) fight!!.f[0].golden = 500 },
        )
        ctx.getSharedPreferences("headliners", 0).edit().putBoolean("zed", true).commit()
        for ((k, s) in all.withIndex()) { if (only != "z" && only != "z$k") continue
        val dir = File("build/film/z$k").also { it.deleteRecursively(); it.mkdirs() }; val v = view(1280, 576, true); v.match(s.a, s.b, s.at, s.gap); if (k == 6) { v.play = Play.VERSUS; v.press("again"); v.demo = Brain(0, 4, 5); v.run(116) }
        for (t in 0 until s.long) { s.play(v, t); v.run(1); val p = Bitmap.createBitmap(1280, 576, Bitmap.Config.ARGB_8888); v.render(Canvas(p)); if (t % 8 == 0) pool.submit {}.get(); pool.submit { File(dir, "%04d.jpg".format(t)).outputStream().use { p.compress(Bitmap.CompressFormat.JPEG, 90, it) }; p.recycle() } } }
        pool.shutdown(); pool.awaitTermination(1, java.util.concurrent.TimeUnit.MINUTES)
        ctx.getSharedPreferences("headliners", 0).edit().clear().commit()
    }

    private fun GameView.touch(a: Int, x: Float, y: Float) { val e = MotionEvent.obtain(0, 0, a, x * height / 720, y * height / 720, 0); onTouchEvent(e); e.recycle() }
    private fun GameView.tap(id: String) { render(Canvas(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888))); val b = buttons().last { it.id == id }.box; touch(MotionEvent.ACTION_DOWN, b.centerX(), b.centerY()); touch(MotionEvent.ACTION_UP, b.centerX(), b.centerY()) }

    @Test fun playedByTouch() {
        val v = view(); v.tap("play:TRAINING"); v.tap("pick:RED"); v.tap("pick:FLAG"); assertEquals(Mode.FIGHT, v.mode)
        val g = v.fight!!; v.run(117); val x = g.f[0].x
        v.touch(MotionEvent.ACTION_DOWN, 160f, 560f); v.touch(MotionEvent.ACTION_MOVE, 240f, 560f); v.run(10); assertTrue(g.f[0].x > x + 20)
        v.touch(MotionEvent.ACTION_UP, 240f, 560f); v.run(2); g.f[1].x = g.f[0].x + 500
        v.touch(MotionEvent.ACTION_DOWN, 1600f - 34 - 212, 520f); v.run(2); assertEquals("jab", g.f[0].move?.id); v.touch(MotionEvent.ACTION_UP, 1354f, 520f)
        v.tap("pause"); assertEquals(Mode.PAUSE, v.mode); v.tap("moves"); assertTrue(v.back()); assertEquals(Mode.PAUSE, v.mode); v.tap("title"); assertEquals(Mode.TITLE, v.mode); assertFalse(v.back())
    }

    @Test fun namesAreKept() { view().setName(Who.BASS, " Sam "); assertEquals("Sam", view().nameOf(Who.BASS)); view().setName(Who.BASS, ""); assertEquals(Who.BASS.title, view().nameOf(Who.BASS)) }
}
