package com.longebb

import com.longebb.game.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.hypot

class SimTest {
    private fun Sim.run(seconds: Float, each: () -> Unit = {}) {
        repeat((seconds * 30).toInt()) { each(); step(1 / 30f) }
    }

    /** An empty flat stretch, so rules can be tested without the scenery interfering. */
    private fun bare() = Sim(1).apply {
        world.things.toList().forEach { world.remove(it) }
        world.mobs.clear(); slots.clear()
    }

    @Test fun everyWorldCanBeWon() {
        for (seed in 1L..40L) {
            val w = Sim(seed).world
            fun n(k: Kind) = w.things.count { it.kind == k }
            assertTrue("clams, seed $seed", n(Kind.CLAM) >= 3)
            assertTrue("boulders, seed $seed", n(Kind.BOULDER) >= 4)
            assertTrue("wrecks, seed $seed", n(Kind.WRECK) >= 3)
            assertTrue("kelp, seed $seed", n(Kind.MAST_KELP) >= 5)
            assertEquals(1, n(Kind.LIGHTHOUSE))
            for ((k, least) in listOf(Kind.CLAY_BED to 6, Kind.BONES to 6, Kind.CORAL_TREE to 5, Kind.SEA_KALE to 5, Kind.SALT_CRUST to 4, Kind.CAVE_MOUTH to 3, Kind.BURIED_CHEST to 6, Kind.SATCHEL to 4, Kind.WHALE to 1))
                assertTrue("$k ${n(k)}, seed $seed", n(k) >= least)
            val land = w.biomes.count { it.toInt() != 0 }
            assertTrue("land $land, seed $seed", land > 1000)
            for (t in w.things) assertNotEquals(Biome.TRENCH, w.biomeAt(t.x, t.y))
        }
    }

    @Test fun firstMorningHasEnoughForAFire() {
        for (seed in 1L..40L) {
            val near = Sim(seed).world.things.filter { hypot(it.x - World.MID, it.y - World.MID) < 600f }
            assertTrue("wood, seed $seed", near.count { it.kind == Kind.DRIFTWOOD } >= 4)
            assertTrue("shell, seed $seed", near.count { it.kind == Kind.SHELLS } >= 3)
            assertTrue("grass, seed $seed", near.count { it.kind == Kind.EELGRASS } >= 3)
        }
    }

    @Test fun craftingSpendsIngredients() {
        val s = bare()
        val hatchet = recipeFor(Item.HATCHET)!!
        assertFalse(s.craft(hatchet))
        s.give(Item.TIMBER, 3); s.give(Item.SHELL, 2); s.give(Item.FIBRE, 1)
        assertTrue(s.craft(hatchet))
        assertTrue(s.has(Item.HATCHET))
        assertEquals(2, s.count(Item.TIMBER))
        assertEquals(0, s.count(Item.SHELL))
    }

    @Test fun nothingIsLostWhenThePackIsFull() {
        val s = bare()
        assertEquals(0, s.give(Item.TIMBER, 320))
        assertEquals(5, s.give(Item.STONE, 5))
        s.world.add(Thing(Kind.EELGRASS, s.x + 30, s.y))
        s.acting = true
        s.run(1f)
        assertEquals(2, s.world.things.filter { it.item == Item.FIBRE }.sumOf { it.count })
    }

    @Test fun choppingNeedsAHatchet() {
        val s = bare()
        val k = s.world.add(Thing(Kind.MAST_KELP, s.x + 100, s.y).also { it.hp = 4 })
        s.acting = true
        s.run(3f)
        assertEquals(4, k.hp)
        s.give(Item.HATCHET, 1)
        s.run(4f)
        assertTrue(k.regrow > 0)
        assertTrue(s.has(Item.TIMBER) || s.world.things.any { it.item == Item.TIMBER })
    }

    @Test fun theTideKillsInTheDarkButNotByTheFire() {
        val dark = bare().apply { time = Sim.DAY * 0.75f }
        dark.run(50f)
        assertTrue(dark.dead)

        val safe = bare().apply { time = Sim.DAY * 0.75f }
        val fire = safe.world.add(Thing(Kind.FIRE, safe.x + 60, safe.y))
        safe.run(50f) { fire.fuel = 100f }
        assertFalse(safe.dead)
        assertTrue("health ${safe.health}", safe.health > 90)
    }

    @Test fun anglersComeAtNightAndLeaveAtDawn() {
        val s = bare().apply { time = Sim.DAY * 0.75f }
        val fire = s.world.add(Thing(Kind.FIRE, s.x + 60, s.y))
        var seen = false
        s.run(45f) { fire.fuel = 100f; seen = seen || s.world.mobs.any { it.beast == Beast.ANGLER } }
        assertTrue(seen)
        s.run(35f) { fire.fuel = 100f }
        assertEquals(2, s.day)
        assertTrue(s.world.mobs.none { it.beast == Beast.ANGLER })
    }

    @Test fun mendingTheLampSevenTimesWins() {
        val s = Sim(3)
        s.world.mobs.clear()
        // Leave only the lamp, or the held button wanders off to gather driftwood.
        s.world.things.filter { it.kind != Kind.LIGHTHOUSE }.forEach { s.world.remove(it) }
        s.x = World.MID; s.y = World.MID + 10
        s.acting = true
        REPAIRS.forEachIndexed { k, job ->
            s.slots.clear()
            job.needs.forEach { (i, n) -> assertEquals(0, s.give(i, n)) }
            s.run(1.5f)
            assertEquals(k + 1, s.stage)
            assertTrue(s.slots.isEmpty())
        }
        assertTrue(s.won)
        assertEquals(1, s.log.lampsLit)
    }

    @Test fun savesComeBackTheSame() {
        val s = Sim(9)
        s.moveX = 1f
        s.give(Item.HATCHET, 1); s.slots[0].dur = 17; s.give(Item.JELLY, 4); s.mended[Item.STONE] = 3
        s.run(8f)
        val box = s.world.add(Thing(Kind.CHEST, s.x + 60, s.y).also { it.store = arrayListOf(Slot(Item.KALE, 4, 0, .5f)) })
        s.boons[Boon.QUICK] = 30f; s.learned += Item.CLOAK; s.gentle = true; s.pinned = Item.KILN
        val out = ByteArrayOutputStream().also { Save.write(s, it) }.toByteArray()
        val r = Save.read(ByteArrayInputStream(out))!!
        assertEquals(s.x, r.x, 0f); assertEquals(s.time, r.time, 0f)
        assertEquals(17, r.slots[0].dur); assertEquals(3, r.mended[Item.STONE])
        assertEquals(s.world.things.size, r.world.things.size)
        assertEquals(s.world.mobs.size, r.world.mobs.size)
        assertArrayEquals(s.world.biomes, r.world.biomes)
        assertArrayEquals(s.world.seen, r.world.seen)
        val kept = r.world.built.single { it.kind == Kind.CHEST && it.x == box.x }.store!!.single()
        assertEquals(Item.KALE, kept.item); assertEquals(4, kept.count); assertEquals(.5f, kept.fresh, 0f)
        assertEquals(30f, r.boons[Boon.QUICK]); assertEquals(setOf(Item.CLOAK), r.learned); assertTrue(r.gentle); assertEquals(Item.KILN, r.pinned)
        assertNull(Save.read(ByteArrayInputStream(out.copyOf(500))))
        assertNull(Save.read(ByteArrayInputStream(ByteArray(0))))
    }

    /** Plays by the on-screen button alone: walk to things, gather, craft, light a fire, sit by it. */
    @Test fun aPlainPlayerSurvivesTheFirstNight() {
        var lived = 0
        for (seed in 1L..8L) {
            val s = Sim(seed)
            var fire: Thing? = null
            s.acting = true
            s.run(Sim.DAY + 5) {
                if (!s.has(Item.HATCHET) && s.canCraft(recipeFor(Item.HATCHET)!!)) s.craft(recipeFor(Item.HATCHET)!!)
                fire = s.world.built.firstOrNull { it.kind == Kind.FIRE && it.fuel > 0 } // old camps have dead ones
                if (s.has(Item.HATCHET) && s.canCraft(recipeFor(Item.DRIFTFIRE)!!) && fire == null && !s.has(Item.DRIFTFIRE)) s.craft(recipeFor(Item.DRIFTFIRE)!!)
                val f = fire
                if (f == null && s.phase > 0.55f) {
                    val i = s.slots.indexOfFirst { it.item == Item.DRIFTFIRE }
                    if (i >= 0) { s.faceX = kotlin.math.cos(s.time); s.faceY = kotlin.math.sin(s.time); s.useSlot(i) }
                }
                val want = if (f != null) f else if (s.count(Item.TIMBER) >= 12 && s.has(Item.DRIFTFIRE)) null
                else s.world.things.filter {
                    it.regrow <= 0 && hypot(it.x - s.x, it.y - s.y) < 1500 && when (it.kind) {
                        Kind.DRIFTWOOD -> true
                        Kind.SHELLS -> s.count(Item.SHELL) < 3
                        Kind.EELGRASS -> s.count(Item.FIBRE) < 4
                        else -> false
                    }
                }.minByOrNull { hypot(it.x - s.x, it.y - s.y) }
                val d = want?.let { hypot(it.x - s.x, it.y - s.y) } ?: 0f
                if (want != null && d > 60) { s.moveX = (want.x - s.x) / d; s.moveY = (want.y - s.y) / d } else { s.moveX = 0f; s.moveY = 0f }
            }
            if (!s.dead) lived++
        }
        assertTrue("survived $lived of 8", lived >= 6)
    }
}
