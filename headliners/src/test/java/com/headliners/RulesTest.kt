package com.headliners

import com.headliners.game.*
import org.junit.Assert.*
import org.junit.Test

class RulesTest {
    private fun bout(a: Who = Who.FLAG, b: Who = Who.BASS, gap: Float = 110f) = Fight(a, b).apply { repeat(116) { step() }; f[0].x = 1100 - gap / 2; f[1].x = 1100 + gap / 2; assertEquals(Stage.FIGHT, stage) }
    private fun Fight.run(n: Int, each: () -> Unit = {}) = repeat(n) { each(); step() }
    private fun Fight.act(b: Button, x: Float = 0f, y: Float = 0f, i: Int = 0) { f[i].pad.x = x; f[i].pad.y = y; f[i].pad.press(b); step(); f[i].pad.x = 0f; f[i].pad.y = 0f }

    @Test fun everyMoveCanLand() {
        for (w in Who.entries) for ((k, m) in Moves.specials(w).withIndex()) for (left in listOf(false, true)) {
            if (m.counter) continue
            val g = bout(w, Who.RED, if (m.rank == 2 || m.shot != null) 300f else 110f); val me = if (left) 1 else 0
            val h = if (left) Fight(Who.RED, w).apply { run(116); f[0].x = g.f[0].x; f[1].x = g.f[1].x } else g
            h.f[me].meter = 100f; val fwd = if (left) -1f else 1f
            h.act(if (k == 3) Button.SUPER else Button.SPECIAL, if (k == 1) fwd else 0f, if (k == 2) -1f else 0f, me); assertEquals(m.id, h.f[me].move?.id)
            h.run(240); assertTrue("${m.name} left=$left", h.f[1 - me].hp < Who.RED.hp)
        }
        for ((b, x, y) in listOf(Triple(Button.PUNCH, 0f, 0f), Triple(Button.KICK, 0f, 0f), Triple(Button.KICK, 1f, 0f), Triple(Button.PUNCH, 0f, -1f), Triple(Button.KICK, 0f, -1f), Triple(Button.GRAB, 0f, 0f))) { val g = bout(); g.act(b, x, y); g.run(60); assertTrue("$b $x $y", g.f[1].hp < Who.BASS.hp) }
    }

    @Test fun blocking() {
        fun hurt(b: Button, x: Float, y: Float, low: Boolean): Boolean { val g = bout(); val v = g.f[1]; v.pad.x = 1f; v.pad.y = if (low) -1f else 0f; g.act(b, x, y); g.run(30) { v.pad.x = 1f; v.pad.y = if (low) -1f else 0f }; return v.hp < v.who.hp }
        assertFalse(hurt(Button.PUNCH, 0f, 0f, false)); assertFalse(hurt(Button.PUNCH, 0f, 0f, true))
        assertTrue(hurt(Button.KICK, 0f, -1f, false)); assertFalse(hurt(Button.KICK, 0f, -1f, true))
        assertTrue(hurt(Button.KICK, 1f, 0f, true)); assertFalse(hurt(Button.KICK, 1f, 0f, false))
        assertTrue(hurt(Button.GRAB, 0f, 0f, true))
    }

    @Test fun combosChainAndFade() {
        val g = bout(); repeat(50) { g.f[0].pad.press(Button.PUNCH); g.step(); if (g.f[0].move?.id == "hook") g.f[0].pad.take() }
        val lost = Who.BASS.hp - g.f[1].hp; assertTrue("$lost", lost in 110..142)
    }

    @Test fun counterTurnsAHitRound() {
        val g = bout(Who.RED, Who.FLAG); g.act(Button.SPECIAL, 0f, -1f); g.act(Button.PUNCH, i = 1); g.run(40)
        assertEquals(Who.RED.hp, g.f[0].hp); assertTrue(g.f[1].hp < Who.FLAG.hp)
        val quiet = bout(Who.RED, Who.FLAG); quiet.act(Button.SPECIAL, 0f, -1f); quiet.run(60); assertEquals(Who.FLAG.hp, quiet.f[1].hp)
    }

    @Test fun chargeShrugsOffOneBlow() { val g = bout(Who.BASS, Who.FLAG, 120f); g.act(Button.PUNCH, i = 1); g.act(Button.SPECIAL, 1f); g.run(60); assertTrue(g.f[1].hp < Who.FLAG.hp) }

    /** The computer against itself: every match must end, inside the ring, with neither side stuck. */
    @Test fun matchesFinish() {
        val wins = HashMap<Who, Int>(); var n = 0
        for (a in Who.entries) for (b in Who.entries) for (seed in 1..30) {
            val g = Fight(a, b, seed); val brains = listOf(Brain(0, 3, seed), Brain(1, 3, seed + 50)); var t = 0
            while (g.stage != Stage.OVER) { brains.forEach { it.step(g) }; g.step(); g.events.clear(); t++; assertTrue("$a $b $seed never ends", t < 60 * 60 * 9)
                for (p in g.f) assertTrue("$a $b $seed at ${p.x},${p.y}", p.x in Fight.EDGE - 1..Fight.WIDE - Fight.EDGE + 1 && p.y in 0f..700f) }
            if (a != b && g.winner >= 0) { wins.merge(g.f[g.winner].who, 1, Int::plus); n++ }
        }
        println("WINS $wins of $n")
        for (w in Who.entries) assertTrue("$wins", (wins[w] ?: 0) > n / 6)
    }

    @Test fun harderIsHarder() {
        var hard = 0; for (seed in 1..24) { val g = Fight(Who.FLAG, Who.FLAG, seed); val b = listOf(Brain(0, 5, seed), Brain(1, 0, seed)); while (g.stage != Stage.OVER) { b.forEach { it.step(g) }; g.step(); g.events.clear() }; if (g.winner == 0) hard++ }
        println("HARD $hard/24"); assertTrue("$hard", hard >= 18)
    }

    @Test fun drawsEndToo() { val g = Fight(Who.FLAG, Who.FLAG); var t = 0; while (g.stage != Stage.OVER && t++ < 60 * 60 * 6) g.step(); assertEquals(Stage.OVER, g.stage); assertEquals(-1, g.winner) }

    // ---- Z Mode ----

    private fun zed(a: Who = Who.FLAG, b: Who = Who.BASS, gap: Float = 420f) = bout(a, b, gap).apply { zed = true }

    @Test fun withoutZModeTheButtonDoesNothing() { for (y in listOf(0f, -1f)) for (x in listOf(-1f, 0f, 1f)) { val g = bout(gap = 420f); g.act(Button.KI, x, y); assertNull(g.f[0].move) }
        val g = bout(); g.f[0].meter = 100f; g.act(Button.SUPER, 0f, -1f); assertEquals("finale", g.f[0].move?.id) }

    @Test fun energyMovesLand() {
        for (w in Who.entries) for ((k, m) in Moves.zed(w).withIndex()) if (m.dmg > 0) for (gap in listOf(320f, 700f)) {
            val g = zed(w, Who.RED, gap); g.f[0].meter = 100f; g.act(if (k == 4) Button.SUPER else Button.KI, if (k == 1) 1f else 0f, if (k == 4) -1f else 0f); assertEquals(m.id, g.f[0].move?.id); g.run(260)
            val lost = Who.RED.hp - g.f[1].hp; println("Z $w ${m.id} from $gap takes $lost of ${Who.RED.hp}"); assertTrue("$w ${m.id} $gap: $lost", lost > 40 && lost < Who.RED.hp * .5f)
        }
    }

    @Test fun beamsCanBeBlockedOrJumped() {
        fun lost(set: Pad.(Int) -> Unit): Int { val g = zed(gap = 500f); g.act(Button.KI, 1f); var t = 0; g.run(150) { g.f[1].pad.set(t++) }; return Who.BASS.hp - g.f[1].hp }
        val plain = lost {}; val held = lost { x = 1f }; assertTrue("$held of $plain", held < plain / 2)
    }

    @Test fun transmissionComesOutBehind() { val g = zed(); g.act(Button.KI, -1f); var out = 0; g.run(30) { if (g.f[0].gone) out++ }; assertTrue(out > 0); assertTrue(g.f[0].x > g.f[1].x); assertEquals(-1, g.f[0].face)
        for (at in listOf(Fight.EDGE, Fight.WIDE - Fight.EDGE)) { val h = zed(); h.f[1].x = at; h.f[0].x = if (at < 1000f) at + 300 else at - 300; h.act(Button.KI, -h.f[0].face.toFloat()); h.run(40); assertTrue(h.f[0].x in Fight.EDGE - 1..Fight.WIDE - Fight.EDGE + 1); assertTrue(kotlin.math.abs(h.f[0].x - at) > 60f) } }

    @Test fun poweringUpTurnsGoldenForAWhile() {
        val g = zed(gap = 700f); g.f[0].pad.charging = true; g.act(Button.KI, 0f, -1f); var t = 0; while (g.f[0].golden == 0 && t++ < 400) g.step(); println("GOLDEN after $t"); assertTrue("$t", t in 60..240)
        g.f[0].pad.charging = false; g.run(80); assertTrue(g.f[0].free); g.run(Fight.GOLDEN); assertEquals(0, g.f[0].golden)
        val brief = zed(gap = 700f); brief.act(Button.KI, 0f, -1f); brief.run(60); assertTrue(brief.f[0].free); assertEquals(0, brief.f[0].golden)
    }

    @Test fun beamsMeetAndTheFasterFingersWin() {
        for (win in 0..1) for (late in listOf(0, 24)) { val g = zed(gap = 700f); g.act(Button.KI, 1f); g.run(late); g.act(Button.KI, -1f, i = 1); var met = 0; var t = 0
            g.run(400) { if (g.clash != null) { met++; if (t++ % 8 == 0) g.f[win].pad.press(Button.PUNCH) } }
            assertTrue("met $met", met in 20..200); assertNull(g.clash); assertTrue(g.f[1 - win].hp < g.f[1 - win].who.hp); assertEquals(g.f[win].who.hp, g.f[win].hp) }
    }

    @Test fun matchesFinishInZMode() {
        val wins = HashMap<Who, Int>(); var n = 0; val used = HashMap<String, Int>(); var golden = 0; var clashes = 0; var long = 0L
        for (a in Who.entries) for (b in Who.entries) for (seed in 1..20) {
            val g = Fight(a, b, seed, zed = true); val brains = listOf(Brain(0, 3, seed), Brain(1, 3, seed + 50)); var t = 0; var last: Any? = null; var c: Any? = null
            while (g.stage != Stage.OVER) { brains.forEach { it.step(g) }; g.step(); t++; for (e in g.events) if (e.sfx == Sfx.GOLDEN) golden++; g.events.clear(); assertTrue("$a $b $seed never ends", t < 60 * 60 * 9)
                if (g.clash != null && g.clash !== c) clashes++; c = g.clash
                for (p in g.f) { if (p.move != null && p.t == 1) used.merge(p.move!!.id, 1, Int::plus); assertTrue("$a $b $seed at ${p.x},${p.y}", p.x in Fight.EDGE - 1..Fight.WIDE - Fight.EDGE + 1 && p.y in 0f..700f) } }
            long += t; if (a != b && g.winner >= 0) { wins.merge(g.f[g.winner].who, 1, Int::plus); n++ }
        }
        println("ZWINS $wins of $n, ${long / 180 / 60}s a match, golden $golden, clashes $clashes, $used")
        for (w in Who.entries) assertTrue("$wins", (wins[w] ?: 0) > n / 6)
        for (id in listOf("ki", "kame", "warp", "power", "bomb", "flash", "cannon")) assertTrue(id, (used[id] ?: 0) > 0); assertTrue(golden > 0 && clashes > 0)
    }
}
