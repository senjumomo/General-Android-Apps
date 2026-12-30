package com.longebb

import com.longebb.game.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import kotlin.math.hypot

/** Everything added after the first release: gear, camps, food, seasons, caves, bosses and people. */
class RulesTest {
    private fun Sim.run(seconds: Float, each: () -> Unit = {}) = repeat((seconds * 30).toInt()) { each(); step(1 / 30f) }

    private fun bare(hero: Hero = Hero.PIM, at: Float = 0f) = Sim(1, hero = hero).apply {
        world.things.toList().forEach { world.remove(it) }
        world.mobs.clear(); slots.clear(); time = at
    }

    private fun Sim.put(k: Kind, dx: Float = 70f, dy: Float = 0f) = world.add(Thing(k, x + dx, y + dy).also { it.hp = World.toughness(k); if (k == Kind.CHEST) it.store = ArrayList() })
    private fun Sim.beast(b: Beast, dx: Float, dy: Float = 0f) = Mob(b, x + dx, y + dy).also { world.mobs += it }
    private fun Sim.use(i: Item) = useSlot(slots.indexOfFirst { it.item == i })
    private fun Sim.hold(seconds: Float) { acting = true; run(seconds); acting = false; step(1 / 30f) }
    private fun Sim.lying(i: Item) = count(i) + world.things.filter { it.item == i && it.kind == Kind.DROP }.sumOf { it.count }

    // ---- making ----

    /** Starting with empty hands, everything in the game can eventually be made. */
    @Test fun everythingCanBeMade() {
        val have = HashSet<Item>()
        val tools = mapOf(
            null to listOf(Item.TIMBER, Item.FIBRE, Item.SHELL, Item.SCRAP, Item.BONE, Item.SALT, Item.GRAPES, Item.KALE, Item.SEED, Item.MEAT, Item.JELLY, Item.HIDE),
            Item.PICK to listOf(Item.STONE, Item.PEARL, Item.CORAL, Item.AMBERGRIS), Item.SPADE to listOf(Item.CLAY, Item.SAND), Item.LINE to listOf(Item.FISH),
        )
        repeat(20) {
            for ((t, found) in tools) if (t == null || t in have) have += found
            for (r in RECIPES) if (r.needs.all { it.first in have } && (r.at.kind == null || r.at.kind!!.item in have)) have += r.makes
        }
        assertEquals(emptyList<Item>(), RECIPES.map { it.makes }.filter { it !in have })
        val bossy = setOf(Item.BELL_HEART, Item.WIDOW_LURE)
        for (job in REPAIRS) for ((i, _) in job.needs) assertTrue("$i", i in have || i in bossy)
        assertEquals("one recipe each", RECIPES.size, RECIPES.map { it.makes }.toSet().size)
        assertTrue("${RECIPES.size} recipes", RECIPES.size >= 55)
        for (i in Item.entries) if (i.places != null) assertEquals(i, i.places!!.item)
    }

    /** Anything a recipe asks for either has its own recipe or says where to look. */
    @Test fun nothingIsAskedForWithoutAHint() {
        for (r in RECIPES) for ((i, _) in r.needs) assertTrue("$i", recipeFor(i) != null || i.from.isNotEmpty())
        for (j in REPAIRS) for ((i, _) in j.needs) assertTrue("$i", recipeFor(i) != null || i.from.isNotEmpty())
    }

    @Test fun stationsAndPagesAreNeeded() {
        val s = bare()
        val r = recipeFor(Item.BRASS_HATCHET)!!
        r.needs.forEach { (i, n) -> s.give(i, n * 2) }
        assertFalse(s.craft(r))
        s.put(Kind.BENCH, 90f)
        assertTrue(s.craft(r)); assertTrue(s.has(Item.BRASS_HATCHET))
        val odd = recipeFor(Item.WHISTLE)!!
        odd.needs.forEach { (i, n) -> s.give(i, n) }
        assertFalse(s.craft(odd))
        s.learned += Item.WHISTLE
        assertTrue(s.craft(odd))
    }

    @Test fun craftsStraightOutOfANearbyChest() {
        val s = bare()
        val box = s.put(Kind.CHEST)
        box.store!! += Slot(Item.FIBRE, 5)
        s.give(Item.FIBRE, 1)
        assertTrue(s.craft(recipeFor(Item.ROPE)!!)); assertTrue(s.craft(recipeFor(Item.ROPE)!!))
        assertEquals(0, s.stock(Item.FIBRE)); assertEquals(2, s.count(Item.ROPE)); assertTrue(box.store!!.isEmpty())
    }

    @Test fun chestsSwapAndSortLosesNothing() {
        val s = bare()
        val box = s.put(Kind.CHEST)
        s.give(Item.HATCHET, 1, 12); s.give(Item.TIMBER, 33); s.give(Item.MEAT, 3)
        s.stash(box, 1)
        assertEquals(20, box.store!!.single().count)
        s.stashAlike(box)
        assertEquals(33, box.store!!.sumOf { it.count }); assertEquals(0, s.count(Item.TIMBER))
        s.unstash(box, 0)
        s.sortPack()
        assertEquals(12, s.slots[0].dur); assertEquals(3, s.count(Item.MEAT)); assertEquals(20, s.count(Item.TIMBER))
        // Taking the chest down spills what is inside rather than eating it.
        s.takeDown()
        assertTrue(s.has(Item.CHEST)); assertEquals(33, s.lying(Item.TIMBER))
    }

    // ---- food ----

    @Test fun foodRotsButDriedFoodKeeps() {
        val s = bare()
        s.give(Item.MEAT, 2); s.give(Item.JERKY, 2); s.give(Item.RATION, 1)
        s.run(Sim.DAY * .55f) { s.belly = 100f }
        assertTrue(s.has(Item.MEAT))
        s.time = 0f; s.run(Sim.DAY * .55f) { s.belly = 100f }; s.time = 0f; s.run(Sim.DAY * .55f) { s.belly = 100f }
        assertFalse(s.has(Item.MEAT)); assertEquals(2, s.count(Item.ROT)); assertEquals(2, s.count(Item.JERKY)); assertEquals(1, s.count(Item.RATION))
    }

    @Test fun racksBarrelsAndBedsDoTheirWork() {
        val s = bare()
        s.give(Item.MEAT, 3); val rack = s.put(Kind.RACK)
        s.hold(1f); assertEquals(3, rack.count); assertEquals(0, s.count(Item.MEAT))
        rack.regrow = 0f; s.hold(1f); assertEquals(3, s.count(Item.JERKY))
        s.world.remove(rack)
        s.give(Item.FISH, 2); s.give(Item.SALT, 5); val barrel = s.put(Kind.BARREL)
        s.hold(1f); assertEquals(2, barrel.count); barrel.regrow = 0f; s.hold(1f)
        assertEquals(4, s.count(Item.RATION)); assertEquals(3, s.count(Item.SALT))
        s.world.remove(barrel)
        s.give(Item.SEED, 1); val bed = s.put(Kind.KELP_BED)
        s.hold(1f); assertEquals(1, bed.count); val left = bed.regrow
        s.give(Item.ROT, 1); s.hold(1f); assertTrue(bed.regrow < left * .6f)
        bed.regrow = 0f; s.hold(.3f); assertEquals(4, s.count(Item.KALE)); assertTrue(s.count(Item.SEED) >= 1 || bed.count == 1)
        s.world.remove(bed)
        val trap = s.put(Kind.TRAP); trap.regrow = 0f; val before = s.count(Item.MEAT) + s.count(Item.FISH)
        s.hold(.4f); assertEquals(before + 2, s.count(Item.MEAT) + s.count(Item.FISH)); assertTrue(trap.regrow > 0)
    }

    @Test fun mealsDoWhatTheySay() {
        val s = bare()
        for (i in listOf(Item.JAM, Item.BROTH, Item.PUDDING, Item.PICKLED, Item.CAKES, Item.CORAL_TEA)) { s.give(i, 1); s.use(i); assertTrue("$i", i.boon!! in s.boons) }
        s.moveX = 1f
        val x0 = s.x; s.run(1f); val quick = s.x - x0
        s.boons.clear(); val x1 = s.x; s.run(1f)
        assertTrue(quick > (s.x - x1) * 1.2f)
        s.moveX = 0f; s.belly = 20f; s.give(Item.ROAST, 1); s.give(Item.CAPTAINS_CAKE, 1)
        s.eatSomething(); assertFalse(s.has(Item.ROAST)); assertTrue("treats are never wasted", s.has(Item.CAPTAINS_CAKE))
    }

    // ---- fighting ----

    @Test fun betterWeaponsHitHarder() {
        val left = listOf(Item.HATCHET, Item.HARPOON, Item.CLUB, Item.TRIDENT).map { w -> val s = bare(); s.give(w, 1); val m = s.beast(Beast.BOATBACK, 60f); s.striking = true; s.step(1 / 30f); m.hp }
        assertEquals(left.sortedDescending(), left); assertEquals(4, left.toSet().size)
    }

    @Test fun armourAndShieldSoftenBlows() {
        fun lost(vararg on: Item): Float { val s = bare(); on.forEach { s.give(it, 1); s.use(it) }; s.beast(Beast.PINCHER, 50f); s.run(1f); return 100 - s.health }
        val plain = lost(); assertTrue(plain > 5)
        assertTrue(lost(Item.OILSKIN) < plain); assertTrue(lost(Item.SHELL_ARMOUR) < lost(Item.OILSKIN)); assertEquals(0f, lost(Item.SHIELD), .01f)
    }

    @Test fun netsSpikesJarsAndWhistles() {
        val s = bare()
        val m = s.beast(Beast.PINCHER, 160f); s.give(Item.THROW_NET, 1); s.use(Item.THROW_NET)
        val at = m.x; s.run(3f); assertEquals(at, m.x, .01f); assertEquals(100f, s.health, 1f)
        s.world.mobs.clear()
        val r = s.beast(Beast.PINCHER, 150f); s.put(Kind.SPIKES, 90f); s.run(2f); assertTrue(r.hp < Beast.PINCHER.hp)
        s.world.mobs.clear(); s.world.things.toList().forEach { s.world.remove(it) }
        val b = s.beast(Beast.PINCHER, 150f); s.give(Item.STORM_JAR, 1); s.use(Item.STORM_JAR); assertTrue(b.hp <= 0); assertTrue(s.world.mobs.isEmpty())
        val f = s.beast(Beast.PINCHER, 90f); s.give(Item.WHISTLE, 1); s.use(Item.WHISTLE); s.run(2f); assertTrue(f.x - s.x > 150)
        s.world.mobs.clear(); s.beast(Beast.JELLY, 60f); s.give(Item.HAND_NET, 1); s.hold(.5f); assertEquals(2, s.count(Item.JELLY)); assertTrue(s.world.mobs.isEmpty())
    }

    @Test fun decoysDrawHuntersAway() {
        val s = bare(); s.put(Kind.DECOY, 0f, 200f).fuel = 60f
        val m = s.beast(Beast.PINCHER, 0f, 120f); m.angry = 12f
        s.run(3f); assertTrue(hypot(m.x - s.x, m.y - s.y) > 110); assertEquals(100f, s.health, .5f)
    }

    @Test fun wallsHoldUntilTheyAreBroken() {
        val s = bare()
        for (k in -5..5) s.put(Kind.WALL, 150f, k * 50f)
        val m = s.beast(Beast.PINCHER, 260f); m.angry = 500f
        s.run(3f) { m.angry = 12f; s.health = 100f }
        assertTrue("held", m.x > s.x + 150)
        s.run(20f) { m.angry = 12f; s.health = 100f }
        assertTrue("then broken", s.world.built.count { it.kind == Kind.WALL } < 11 && m.x < s.x + 150)
    }

    @Test fun gatesOpenOnlyForPeople() {
        val s = bare(); s.put(Kind.GATE, 60f); s.moveX = 1f; val x0 = s.x
        s.run(1f); assertTrue(s.x > x0 + 120)
    }

    // ---- light ----

    @Test fun lampsLightThemselvesAtDusk() {
        val s = bare(at = Sim.DAY * .5f); s.autoLight = true
        s.give(Item.TORCH, 1); s.give(Item.LANTERN, 1)
        s.run(5f); assertNull(s.lightSlot)
        s.run(45f) { s.health = 100f }
        assertEquals(Item.LANTERN, s.lightSlot?.item)
        s.put(Kind.FIRE, 30f).fuel = 100f; s.run(1f); assertNull("saved by the fire", s.lightSlot)
    }

    @Test fun theBrassLanternDrinksOil() {
        val s = bare(at = Sim.DAY * .75f)
        s.give(Item.BRASS_LANTERN, 1, 2); s.give(Item.OIL, 2); s.use(Item.BRASS_LANTERN)
        s.run(5f); assertEquals(1, s.count(Item.OIL)); assertTrue(s.slots[0].dur > 290)
        s.slots[0].dur = 1; s.take(Item.OIL, 1); s.run(3f)
        assertTrue("kept, but dark", s.has(Item.BRASS_LANTERN) && s.lightSlot == null)
    }

    @Test fun tideGlassHoldsTheClock() {
        val s = bare(at = 60f); s.give(Item.TIDE_GLASS, 1); s.use(Item.TIDE_GLASS)
        s.run(30f); assertEquals(60f, s.time, .1f); s.run(40f); assertTrue(s.time > 65f); assertEquals(2, s.slots[0].dur)
    }

    @Test fun anglersIgnoreTheCloak() {
        fun near(cloak: Boolean): Float { val s = bare(at = Sim.DAY * .8f); if (cloak) { s.give(Item.CLOAK, 1); s.use(Item.CLOAK) }; s.beast(Beast.ANGLER, 200f); s.run(4f); return s.health }
        assertTrue(near(false) < 95); assertTrue(near(true) > 95)
    }

    // ---- falling, sleeping ----

    @Test fun theCharmBreaksInsteadOfYou() {
        val s = bare(); s.give(Item.CHARM, 1); s.health = .01f; s.belly = 0f; s.run(1f)
        assertFalse(s.dead); assertFalse(s.has(Item.CHARM)); assertTrue(s.health > 30)
    }

    @Test fun gentleGamesWakeYouAtTheLamp() {
        val s = bare(at = 70f); s.gentle = true; s.x += 900f; while (!s.world.free(s.x, s.y, 30f)) s.x -= 50f
        val fell = s.x
        s.give(Item.TIMBER, 7); s.give(Item.HATCHET, 1, 9); s.health = .001f; s.belly = 0f
        s.run(.2f)
        assertFalse(s.dead); assertEquals(2, s.day); assertEquals(World.MID, s.x, 1f); assertTrue(s.slots.isEmpty()); assertTrue(s.hasGrave)
        s.world.mobs.clear(); s.x = fell; s.run(.5f)
        assertEquals(7, s.count(Item.TIMBER)); assertEquals(9, s.slots.first { it.item == Item.HATCHET }.dur); assertFalse(s.hasGrave)
        val hard = bare(); hard.health = .001f; hard.belly = 0f; hard.run(.2f); assertTrue(hard.dead)
    }

    @Test fun sleepingPassesTimeForEverything() {
        val s = bare(at = Sim.DAY * .7f); s.put(Kind.TENT, 80f).hp = 4; val rack = s.put(Kind.RACK, -120f); rack.count = 2; rack.regrow = 60f
        s.health = 50f; s.hold(1f)
        assertEquals(2, s.day); assertTrue(rack.regrow <= 0); assertEquals(85f, s.health, 3f)
    }

    // ---- seasons ----

    @Test fun seasonsTurnEveryFourDays() {
        assertEquals(listOf(Season.CALM, Season.FOG, Season.WINDS, Season.BLOOM, Season.COLD, Season.CALM), listOf(1, 5, 9, 13, 17, 21).map { Sim.seasonOn(it) })
    }

    @Test fun windHurtsInTheOpenOnly() {
        fun after(wall: Boolean): Float { val s = bare(at = Sim.DAY * 8 + 5f); if (wall) s.put(Kind.WALL, -50f); s.run(60f) { s.world.mobs.clear(); s.belly = 50f }; return s.health }
        assertTrue("open ${after(false)}", after(false) < 93); assertTrue("sheltered", after(true) > 98)
    }

    @Test fun coldChillsAwayFromFireAndBloomRots() {
        val s = bare(at = Sim.DAY * 16 + 5f); s.run(20f) { s.world.mobs.clear() }; assertTrue(s.dry < 85)
        s.put(Kind.HEARTH, 60f).fuel = 200f; s.run(5f) { s.world.mobs.clear() }; assertTrue(s.dry > 95)
        fun rot(day: Int): Float { val q = bare(at = Sim.DAY * (day - 1)); q.give(Item.GRAPES, 1); q.run(20f) { q.world.mobs.clear() }; return 1 - q.slots[0].fresh }
        assertTrue(rot(13) > rot(1) * 2)
    }

    @Test fun mitesSwarmInTheBloom() { val s = bare(at = Sim.DAY * 12 + 1f); var most = 0; s.run(60f) { s.health = 100f; most = maxOf(most, s.world.mobs.count { it.beast == Beast.MITE }) }; assertTrue("$most", most >= 4) }

    @Test fun fogBringsAnglersByDay() { val s = bare(at = Sim.DAY * 4 + 1f); var seen = false; s.run(110f) { s.health = 100f; seen = seen || s.world.mobs.any { it.beast == Beast.ANGLER } }; assertTrue(seen) }

    // ---- caves and bosses ----

    @Test fun everyCaveIsWorthTheClimb() {
        for (seed in 1L..25L) {
            val w = World(seed, cave = true).also { it.generateCave() }
            fun n(k: Kind) = w.things.count { it.kind == k }
            assertTrue("floor, seed $seed", w.biomes.count { it.toInt() != 0 } >= 750)
            for (k in listOf(Kind.OIL_SEEP, Kind.SEA_GLASS, Kind.GLOWCAP, Kind.BURIED_CHEST)) assertTrue("$k ${n(k)}, seed $seed", n(k) >= 4)
            val her = w.mobs.single { it.beast == Beast.WIDOW }
            assertTrue("widow far off, seed $seed", hypot(her.x - World.MID, her.y - World.MID) > 1200)
        }
    }

    @Test fun downAndUpAgain() {
        val s = bare(); val mouth = s.put(Kind.CAVE_MOUTH, 60f); val rack = s.put(Kind.RACK, -200f); rack.count = 1; rack.regrow = 40f
        s.hold(.5f)
        assertTrue(s.world.cave); assertTrue(s.log.caved); assertTrue(s.tide > .5f); assertTrue(s.litAt(s.x, s.y))
        s.give(Item.TORCH, 1); s.run(45f) { s.x = World.MID; s.y = World.MID; s.health = 100f }
        val out = ByteArrayOutputStream().also { Save.write(s, it) }.toByteArray()
        val back = Save.read(ByteArrayInputStream(out))!!
        assertTrue(back.world.cave); assertEquals(s.caves.things.size, back.caves.things.size)
        back.y = World.MID - 10; back.world.mobs.clear(); back.hold(.5f)
        assertFalse(back.world.cave); assertEquals(mouth.x, back.x, 5f)
        assertTrue("dried while away", back.surface.built.single { it.kind == Kind.RACK }.regrow <= 0)
    }

    @Test fun theTollerWakesAndCanBeBeaten() {
        val s = Sim(4); s.time = Sim.DAY * 9 - .5f; s.run(1f)
        val t = s.world.mobs.single { it.beast == Beast.TOLLER }
        assertTrue(hypot(t.x - s.x, t.y - s.y) > 500)
        s.world.mobs.retainAll { it === t }
        s.x = t.x - 130; s.y = t.y; s.give(Item.TRIDENT, 1); s.striking = true
        s.run(60f) { s.health = 100f; if (t.hp > 0 && s.slots.none { it.item == Item.TRIDENT }) s.give(Item.TRIDENT, 1) }
        assertTrue("hp ${t.hp}", t.hp <= 0); assertEquals(1, s.lying(Item.BELL_HEART)); assertEquals(1, s.log.slain[Beast.TOLLER])
    }

    @Test fun theWidowSnuffsLightsAndDropsHerLure() {
        val s = bare(); s.put(Kind.CAVE_MOUTH, 60f); s.hold(.5f)
        val w = s.world.mobs.single { it.beast == Beast.WIDOW }; s.world.mobs.retainAll { it === w }
        s.x = w.x - 110; s.y = w.y; s.give(Item.TRIDENT, 1); s.give(Item.TORCH, 1); s.use(Item.TORCH); s.striking = true
        var dark = false
        s.run(60f) { s.health = 100f; dark = dark || s.snuffed > 0; if (w.hp > 0 && !s.has(Item.TRIDENT)) s.give(Item.TRIDENT, 1) }
        assertTrue(dark); assertTrue("hp ${w.hp}", w.hp <= 0); assertEquals(1, s.lying(Item.WIDOW_LURE))
    }

    @Test fun snapjawsSitStillUntilYouAreClose() {
        val s = bare(); val m = s.beast(Beast.MIMIC, 200f); s.run(2f); assertFalse(m.awake); assertNull(s.foe)
        s.x += 130; s.run(1.2f); assertTrue(m.awake); assertTrue(s.health < 100)
    }

    // ---- finding ----

    @Test fun pagesTeachEveryOddity() {
        val s = bare()
        repeat(6) { s.world.add(Thing(Kind.SATCHEL, s.x + 30, s.y)); s.hold(.5f) }
        assertEquals(RECIPES.filter { it.paged }.map { it.makes }.toSet(), s.learned)
        assertEquals(6, s.learned.size)
        s.world.add(Thing(Kind.SATCHEL, s.x + 30, s.y)); s.hold(.5f); assertEquals("no page is wasted", 1, s.lying(Item.AMBERGRIS))
    }

    @Test fun diggingAndFishing() {
        val s = bare(); s.give(Item.SPADE, 1); val c = s.put(Kind.BURIED_CHEST, 60f); s.hold(3f); assertTrue(c.gone); assertTrue(s.slots.size + s.world.things.size > 3)
        val f = Sim(1).apply { world.mobs.clear(); world.things.toList().forEach { world.remove(it) } }; f.give(Item.LINE, 1)
        while (f.world.biomeAt(f.x + 60, f.y) != Biome.TRENCH) f.x += 20
        f.hold(25f); assertTrue(f.count(Item.FISH) > 3)
    }

    /** Days of pressing everything at random, saving and reloading as it goes. Nothing may break, vanish or go out of range. */
    @Test fun randomPlayNeverBreaks() {
        var steps = 0; var caves = 0; var spent = 0L
        for (seed in 1L..5L) {
            var s = Sim(seed, hero = Hero.entries[(seed % Hero.entries.size).toInt()]).apply { gentle = true; autoLight = true }
            val r = kotlin.random.Random(seed)
            while (s.day < 7 + seed * 3) {
                when (r.nextInt(60)) {
                    in 0..5 -> { s.moveX = r.nextFloat() * 2 - 1; s.moveY = r.nextFloat() * 2 - 1 }
                    in 6..8 -> { s.moveX = 0f; s.moveY = 0f }
                    in 9..14 -> s.acting = !s.acting
                    15 -> s.striking = !s.striking
                    in 16..18 -> s.tapAt(s.x + r.nextInt(-500, 500), s.y + r.nextInt(-400, 400))
                    in 19..22 -> RECIPES.filter { s.canCraft(it) }.randomOrNull(r)?.let { s.craft(it) }
                    in 23..25 -> if (s.slots.isNotEmpty()) s.useSlot(r.nextInt(s.slots.size))
                    26 -> if (r.nextInt(6) == 0 && s.slots.isNotEmpty()) s.dropSlot(r.nextInt(s.slots.size), r.nextBoolean())
                    27 -> if (r.nextInt(8) == 0) s.takeDown()
                    28 -> s.sortPack()
                    29 -> Item.entries.random(r).let { s.give(it, r.nextInt(1, 4)) }
                    30 -> s.opened?.let { c -> if (c.store != null) { s.stash(c, 0); s.stash(c, 0); s.unstash(c, 0); s.stashAlike(c) } }
                    31 -> s.world.near(s.x, s.y, 2500f) { if (it.kind == Kind.CAVE_MOUTH && r.nextInt(30) == 0) { s.x = it.x; s.y = it.y + 20 } }
                    32 -> if (r.nextInt(20) == 0) { val out = ByteArrayOutputStream(); Save.write(s, out); s = Save.read(ByteArrayInputStream(out.toByteArray()))!!.also { it.autoLight = true } }
                }
                val t = System.nanoTime(); repeat(4) { s.step(1 / 20f) }; spent += System.nanoTime() - t; steps += 4
                s.cues.clear(); s.goal()
                if (s.world.cave) caves++
                assertFalse(s.dead); assertNotEquals("in the trench", Biome.TRENCH, s.world.biomeAt(s.x, s.y))
                assertTrue(s.health in 0f..s.hero.maxHealth && s.belly in 0f..100f && s.dry in 0f..100f)
                assertTrue(s.slots.size <= Sim.SLOTS && s.slots.all { it.count in 1..it.item.stack && !it.fresh.isNaN() })
            }
            assertTrue("things ${s.surface.things.size}", s.surface.things.size < 6000); assertTrue("mobs ${s.surface.mobs.size}", s.surface.mobs.size < 160)
        }
        println("soak: $steps steps, ${spent / steps / 1000} us each, $caves in caves")
        assertTrue("went down a cave", caves > 0)
    }

    // ---- convenience ----

    @Test fun tappingWalksThereAndDoesIt() {
        val s = bare(); val g = s.put(Kind.EELGRASS, 400f, 60f)
        s.tapAt(g.x, g.y - 20); s.run(4f); assertTrue(g.regrow > 0); assertEquals(2, s.count(Item.FIBRE)); assertFalse(s.errandActive)
        s.tapAt(s.x - 300, s.y); val x0 = s.x; s.run(3f); assertEquals(x0 - 300, s.x, 20f)
        s.give(Item.CLUB, 1); val m = s.beast(Beast.SKITTER, 120f); m.pinned = 9f; s.tapAt(m.x, m.y - 20); s.run(3f); assertTrue(m.hp <= 0)
    }

    @Test fun panelsOpenOncePerPress() {
        val s = bare(); s.put(Kind.BENCH, 80f); var opened = 0
        s.acting = true; s.run(3f) { if (s.opened != null) { opened++; s.opened = null } }
        assertEquals(1, opened)
    }

    @Test fun mendingKitsFixTheWorstTool() {
        val s = bare(); s.give(Item.HATCHET, 1, 50); s.give(Item.PICK, 1, 5); s.give(Item.MENDING_KIT, 1); s.use(Item.MENDING_KIT)
        assertEquals(40, s.slots.first { it.item == Item.PICK }.dur); assertFalse(s.has(Item.MENDING_KIT))
    }

    // ---- people ----

    @Test fun everyoneIsDifferent() {
        assertEquals(70f, Sim(1, hero = Hero.FENN).health, 0f); assertEquals(2, Sim(1, hero = Hero.FENN).learned.size)
        fun hungry(h: Hero): Float { val s = bare(h); s.run(20f); return s.belly }
        assertTrue(hungry(Hero.MARROW) < hungry(Hero.PIM))
        fun soak(h: Hero): Float { val s = bare(h, Sim.DAY * .8f); s.run(8f) { s.world.mobs.clear() }; return s.dry }
        assertTrue(soak(Hero.MARROW) > soak(Hero.PIM) + 10)
        fun meal(h: Hero): Float { val s = bare(h); s.belly = 10f; s.give(Item.STEW, 1); s.use(Item.STEW); return s.belly }
        assertTrue(meal(Hero.OLLA) > meal(Hero.PIM) + 20)
        fun calm(h: Hero, at: Float): Float { val s = bare(h, at); s.nerve = 60f; s.run(10f) { s.world.mobs.clear() }; return s.nerve }
        assertTrue("daylight", calm(Hero.SUNNY, Sim.DAY * .2f) > calm(Hero.PIM, Sim.DAY * .2f) + 2)
        assertTrue("the dark", calm(Hero.SUNNY, Sim.DAY * .8f) < calm(Hero.PIM, Sim.DAY * .8f) - 5)
    }

    @Test fun peopleUnlockAndTheJournalRemembers() {
        val j = Journal(); assertEquals(listOf(Hero.PIM, Hero.SUNNY), Hero.entries.filter { j.unlocked(it) })
        RECIPES.filter { it.at == Station.POT }.take(5).forEach { j.made += it.makes }; assertTrue(j.unlocked(Hero.OLLA))
        j.caved = true; assertTrue(j.unlocked(Hero.MARROW)); RECIPES.take(26).forEach { j.made += it.makes }; assertTrue(j.unlocked(Hero.FENN))
        j.slain[Beast.EEL] = 3; j.met += Beast.TOLLER; j.seasons += Season.FOG; j.bestDay = 12; j.found += Item.ROT
        assertEquals(j.write(), Journal.read(j.write()).write())
        assertEquals(12, Journal.read("nonsense here\nbest 12\nmade NOT_A_THING HATCHET").bestDay)
    }

    // ---- the first release's saves ----

    /** A game saved by version 1, exactly as it was written to a phone. */
    @Test fun oldGamesCarryOver() {
        val s = Save.read(GZIPInputStream(javaClass.getResourceAsStream("/save_v1.sav.gz")!!))!!
        assertEquals(42L, s.seed); assertEquals(3647.8328f, s.x, .01f); assertEquals(1, s.stage); assertEquals(640f, s.time, 0f); assertEquals(64f, s.belly, .1f)
        assertEquals(31, s.slots.first { it.item == Item.HATCHET }.dur); assertEquals(11, s.count(Item.TIMBER))
        assertTrue(s.using(Item.LANTERN)); assertTrue(s.using(Item.OILSKIN))
        assertTrue("4 stone handed back", s.mended.isEmpty() && s.world.things.any { it.item == Item.STONE && it.count == 4 })
        assertTrue(s.world.built.any { it.kind == Kind.POT }); assertTrue(s.world.things.any { it.item == Item.PEARL && it.count == 2 })
        for (k in listOf(Kind.CLAY_BED, Kind.CAVE_MOUTH, Kind.WHALE, Kind.SATCHEL)) assertTrue("$k", s.world.things.any { it.kind == k })
        s.run(10f); assertFalse(s.dead)
        val again = Save.read(ByteArrayInputStream(ByteArrayOutputStream().also { Save.write(s, it) }.toByteArray()))!!
        assertEquals(s.world.things.size, again.world.things.size)
    }

    // ---- fixes & polish ----

    @Test fun rotMergesIntoOneStack() {
        val s = bare()
        s.give(Item.MEAT, 2, fresh = .01f)
        s.give(Item.FISH, 3, fresh = .01f)
        s.give(Item.ROT, 4)
        s.run(20f) { s.belly = 100f }
        assertEquals(9, s.count(Item.ROT))
        assertEquals(1, s.slots.count { it.item == Item.ROT })
    }

    @Test fun eatSomethingPicksSoonestToSpoil() {
        val s = bare()
        s.belly = 40f
        s.give(Item.JERKY, 1, fresh = .9f)   // ~18 days left
        s.give(Item.ROAST, 1, fresh = .95f)  // ~2.85 days left
        s.give(Item.RATION, 1, fresh = 1f)   // keeps forever
        s.eatSomething()
        assertFalse("roast eaten first", s.has(Item.ROAST))
        assertTrue("jerky saved", s.has(Item.JERKY))
        assertTrue("ration saved", s.has(Item.RATION))
    }

    @Test fun dropsNeverLandInTheTrench() {
        val s = bare()
        s.world.biomes.fill(Biome.TRENCH.ordinal.toByte())
        // Put one safe cell under the player
        val cx = World.cell(s.x); val cy = World.cell(s.y)
        s.world.biomes[cy * World.SIZE + cx] = Biome.SAND.ordinal.toByte()
        s.give(Item.BELL_HEART, 1)
        s.faceX = 1f; s.faceY = 0f
        s.dropSlot(0)
        val drop = s.world.things.single { it.kind == Kind.DROP }
        assertNotEquals(Biome.TRENCH, s.world.biomeAt(drop.x, drop.y))
    }

    @Test fun takingDownLoadedRackAndBarrelRefundsContents() {
        val s = bare()
        s.give(Item.FISH, 2)
        val rack = s.put(Kind.RACK, 20f)
        s.hold(1f)
        assertEquals(Item.FISH, rack.item); assertEquals(2, rack.count)
        s.takeDown()
        assertTrue(s.has(Item.RACK)); assertEquals(2, s.lying(Item.FISH))

        s.world.things.toList().forEach { s.world.remove(it) }
        s.slots.clear()
        s.give(Item.MEAT, 2); s.give(Item.SALT, 2)
        val barrel = s.put(Kind.BARREL, 20f)
        s.hold(1f)
        s.takeDown()
        assertTrue(s.has(Item.BARREL)); assertEquals(2, s.lying(Item.MEAT)); assertEquals(2, s.lying(Item.SALT))
    }

    @Test fun tollerSlamHitsNearbyMobs() {
        val s = bare()
        val toller = s.beast(Beast.TOLLER, 260f, 0f).apply { windup = .1f }
        val crab = s.beast(Beast.PINCHER, 320f, 0f)
        val before = crab.hp
        s.run(.5f) { s.health = 100f }
        assertTrue("toller damaged nearby pincher", crab.hp < before && toller.hp > 0f)
    }

    /** Beasts eat each other without the player feeling it, being blamed for it or getting the credit. */
    @Test fun beastsHuntEachOtherOnTheirOwnAccount() {
        for (hunter in listOf(Beast.PINCHER, Beast.EEL)) for (far in listOf(300f, 1000f)) {
            val s = bare()
            s.beast(hunter, far); val prey = s.beast(Beast.SKITTER, far + 30f)
            var shook = 0f; var marks = 0
            s.run(.5f) { shook = maxOf(shook, s.shake); marks = maxOf(marks, s.pops.size) }
            assertTrue("$hunter bit it", prey.hp < prey.beast.hp)
            assertEquals("no jolt from $hunter at $far", 0f, shook, 0f)
            assertEquals("numbers only on screen", far < 700f, marks > 0)
            assertEquals("no grudge", 0f, prey.angry, 0f)
            prey.hp = 1f
            s.run(3f) { prey.x = s.world.mobs[0].x + 30f; prey.y = s.world.mobs[0].y }
            assertFalse(prey in s.world.mobs); assertNull("no credit", s.log.slain[Beast.SKITTER])
        }
        // The Toller's slam sets nobody against the player either, but the player's own blows still do.
        val s = bare()
        s.beast(Beast.TOLLER, 260f).windup = .1f; val shell = s.beast(Beast.BOATBACK, 320f)
        s.run(.3f) { s.health = 100f }
        assertTrue(shell.hp < shell.beast.hp); assertEquals(0f, shell.angry, 0f)
    }

    /** A version 2 save is a version 3 one without the nerve, so one can be cut down to make the other. */
    @Test fun versionTwoSavesOpen() {
        val s = bare(); s.give(Item.ROPE, 5); s.stage = 3; s.belly = 44f; s.nerve = 31f
        val now = ByteArrayOutputStream().also { Save.write(s, it) }.toByteArray()
        val at = 4 + 8 + 2 + s.hero.name.length + 5 * 4
        assertEquals(31f, java.nio.ByteBuffer.wrap(now).getFloat(at), 0f)
        val old = now.copyOfRange(0, at) + now.copyOfRange(at + 4, now.size); old[3] = 2
        val r = Save.read(ByteArrayInputStream(old))!!
        assertEquals(100f, r.nerve, 0f); assertEquals(5, r.count(Item.ROPE)); assertEquals(3, r.stage); assertEquals(44f, r.belly, 0f)
        assertEquals(s.world.things.size, r.world.things.size)
    }

    @Test fun inspectUsesCharacterVoices() {
        val olla = bare(Hero.OLLA)
        val pim = bare(Hero.PIM)
        assertNotEquals(olla.inspect(Item.POT), pim.inspect(Item.POT))
    }

    // ---- wave 2 ----

    @Test fun nerveDrainsInDarkRecoversByFireAndPersists() {
        val s = bare(at = Sim.DAY * .8f)
        s.run(6f) { s.world.mobs.clear() }
        assertTrue("nerve drained in dark: ${s.nerve}", s.nerve < 90f)
        val low = s.nerve
        s.put(Kind.HEARTH, 40f).fuel = 200f
        s.run(6f) { s.world.mobs.clear() }
        assertTrue("nerve recovered by hearth: ${s.nerve}", s.nerve > low)
        val out = ByteArrayOutputStream().also { Save.write(s, it) }.toByteArray()
        val loaded = Save.read(ByteArrayInputStream(out))!!
        assertEquals(s.nerve, loaded.nerve, .01f)
    }

    @Test fun wraithSpawnsAtLowNerveAndDissolvesWhenSafe() {
        val s = bare()
        s.nerve = 15f
        s.run(14f)
        assertTrue("wraith manifested", s.wraiths.isNotEmpty())
        s.nerve = 70f
        s.run(.5f)
        assertTrue("wraith dissolved when nerve recovered", s.wraiths.isEmpty())
    }

    @Test fun dodgeGrantsInvulnerabilityAndCooldown() {
        val s = bare()
        val startX = s.x
        s.faceX = 1f; s.faceY = 0f
        assertTrue(s.dodge())
        assertFalse("on cooldown", s.dodge())
        val hp = s.health
        s.hurt(20f)
        assertEquals("iFrames negated hit", hp, s.health, .01f)
        s.run(.25f)
        assertTrue("dashed forward", s.x > startX + 60f)
    }

    @Test fun boatbacksDefendTheirHerd() {
        val s = bare()
        val a = s.beast(Beast.BOATBACK, 120f, 0f)
        val b = s.beast(Beast.BOATBACK, 260f, 0f)
        s.striking = true
        s.run(.2f)
        assertTrue("b should rally to defend a", b.angry > 0f && a.hp < a.beast.hp)
    }

    @Test fun stokeNearbyWorksWhileCarryingRawFood() {
        val s = bare()
        val fire = s.put(Kind.FIRE, 40f).apply { fuel = 80f }
        s.give(Item.MEAT, 2); s.give(Item.TIMBER, 2)
        s.step(1 / 30f)
        assertEquals("Cook", s.target?.label)
        assertNotNull(s.stokeable)
        s.stokeNearby()
        assertEquals(120f, fire.fuel, 1f)
        assertEquals(1, s.count(Item.TIMBER))
    }
}
