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
}
