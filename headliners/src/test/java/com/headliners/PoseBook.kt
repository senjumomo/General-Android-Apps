package com.headliners

import com.headliners.game.*
import com.headliners.ui.Pose
import com.headliners.ui.Poses
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

/** Plays through everything a fighter can do and writes down each distinct pose, for tools/render.cpp to draw. */
class PoseBook {
    private class Seen(val v: FloatArray, var n: Int = 1)

    @Test fun write() {
        for (w in Who.entries) {
            val book = ArrayList<Seen>(); val eased = Poses.guard.getValue(w).copy(); var puff = 0f; var clock = 0f
            fun note(f: Fighter, g: Fight) {
                clock += 1 / 60f
                if (g.freeze == 0 && g.showT == 0) { val (to, k) = Poses.target(f, clock); eased.towards(to, k) }
                val full = if (f.move?.id == "puff" && f.phase == 1) (if (f.countered) 1.35f else .9f) else 0f; puff += (full - puff) * .35f
                val v = eased.v.copyOf(16).also { it[15] = if (puff < .06f) 0f else puff }
                val fine = when (f.act) { Act.STAND -> 1.6f; Act.WIN -> 3f; Act.WALK -> 8f; else -> 23f }
                val near = book.minByOrNull { Pose.gap(it.v, v) }
                if (near == null || Pose.gap(near.v, v) > fine) book += Seen(v) else near.n++
            }
            // Every key pose exactly as designed comes first, so a punch always reaches.
            fun key(set: Fighter.() -> Unit) { val f = Fighter(0, w); f.set(); val v = Poses.target(f, 0f).first.v.copyOf(16); if (book.none { Pose.gap(it.v, v) < 1.6f }) book += Seen(v, 99) }
            for (m in Moves.all(w)) { key { begin(m) }; key { begin(m); t = m.startup } }
            for (a in listOf(Act.STAND, Act.CROUCH, Act.JUMP, Act.BLOCK, Act.HURT, Act.FALL, Act.DOWN, Act.HELD, Act.WIN, Act.LOSE)) { key { set(a) }; key { set(a); low = true; vy = 1f } }
            for (d in listOf(1f, -1f)) key { set(Act.DASH); vx = d }
            fun scene(foe: Who, gap: Float, len: Int, script: Fight.(Int) -> Unit) { val g = Fight(w, foe, 5, true); repeat(116) { g.step(); g.events.clear() }; g.f[0].x = 1100 - gap / 2; g.f[1].x = 1100 + gap / 2; g.f.forEach { it.meter = 100f }; repeat(len) { g.script(it); g.step(); g.events.clear(); note(g.f[0], g) } }
            fun tap(x: Float, y: Float, b: Button?, i: Int = 0): Fight.(Int) -> Unit = { t -> if (t < 4) { f[i].pad.x = x; f[i].pad.y = y }; if (t == 0 && b != null) f[i].pad.press(b); if (t == 4) { f[i].pad.x = 0f; f[i].pad.y = 0f } }
            scene(Who.FLAG, 300f, 90) {}
            for ((x, y) in listOf(0f to 0f, 1f to 0f, 0f to -1f)) for (b in listOf(Button.PUNCH, Button.KICK, Button.SPECIAL)) for (gap in listOf(110f, 400f)) scene(Who.RED, gap, 80, tap(x, y, b))
            for (gap in listOf(100f, 400f)) scene(Who.RED, gap, 90, tap(0f, 0f, Button.GRAB)); scene(Who.RED, 300f, 190, tap(0f, 0f, Button.SUPER))
            scene(Who.RED, 110f, 80) { if (it % 6 == 0 && it < 40) f[0].pad.press(Button.PUNCH) }
            for (d in listOf(1f, -1f)) { scene(Who.RED, 700f, 70) { f[0].pad.x = if (it < 60) d else 0f }; scene(Who.RED, 700f, 40) { f[0].pad.x = if (it in 0..3 || it in 7..9) d else 0f }; for (b in listOf(null, Button.PUNCH, Button.KICK)) scene(Who.RED, 700f, 70) { f[0].pad.x = d; f[0].pad.y = if (it < 3) 1f else 0f; if (it == 14 && b != null) f[0].pad.press(b); if (it > 40) f[0].pad.x = 0f } }
            scene(Who.RED, 700f, 50) { f[0].pad.y = if (it < 30) -1f else 0f }
            for (foe in Who.entries) for ((x, y) in listOf(0f to 0f, -1f to 0f, 0f to -1f)) for (b in listOf(Button.PUNCH, Button.KICK, Button.SPECIAL, Button.GRAB, Button.SUPER)) scene(foe, 105f, 150, tap(x, y, b, 1))
            for (low in listOf(0f, -1f)) scene(Who.BASS, 110f, 60) { f[0].pad.x = -1f; f[0].pad.y = low; if (it == 2) f[1].pad.press(Button.PUNCH) }
            if (w == Who.RED) scene(Who.FLAG, 110f, 70) { if (it == 0) { f[0].pad.y = -1f; f[0].pad.press(Button.SPECIAL); f[1].pad.press(Button.PUNCH) } else f[0].pad.y = 0f }
            for (end in listOf(Act.WIN, Act.LOSE)) scene(Who.RED, 400f, 100) { if (it == 1) f[0].set(end) else if (it > 1) f[0].act = end }
            // In-betweens glimpsed for a tick or two are dropped when something close enough is staying.
            for (s in book.filter { it.n <= 3 }.sortedBy { it.n }) if (book.any { it !== s && Pose.gap(it.v, s.v) < 40f }) book -= s
            while (book.size > 160) { val s = book.filter { it.n < 99 }.minByOrNull { s -> s.n.coerceAtMost(40) * book.minOf { if (it === s) 999f else Pose.gap(it.v, s.v) } } ?: break; book -= s }
            File("build/poses").mkdirs(); File("build/poses/${w.name.lowercase()}.txt").writeText(book.joinToString("\n") { it.v.joinToString(" ") { x -> "%.2f".format(java.util.Locale.ROOT, x) } })
            println("POSES $w ${book.size}"); assertTrue(book.size in 40..260)
        }
    }
}
