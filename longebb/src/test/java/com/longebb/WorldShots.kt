package com.longebb

import com.longebb.game.*
import com.longebb.ui.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Draws real frames of the seabed into longebb/screenshots. */
class WorldShots : Studio() {
    @Test fun title() { shoot(view(), "01_title") }

    @Test fun firstMorning() { play("02_morning", Sim(5).apply { time = 2f; y += 60 }, quiet = false) }

    @Test fun kelp() { play("03_kelp", at(Biome.KELP).apply { world.mobs += Mob(Beast.JELLY, x + 170, y + 60) }) }

    @Test fun coral() { play("04_coral", at(Biome.CORAL).apply { world.mobs += Mob(Beast.PINCHER, x + 180, y + 70); world.mobs += Mob(Beast.MIMIC, x - 210, y + 60).also { it.awake = true } }) }

    @Test fun wrecks() { play("05_wrecks", at(Biome.WRECKS).apply { world.mobs += Mob(Beast.BOATBACK, x + 230, y + 60) }) }

    @Test fun salt() { play("06_salt", at(Biome.SALT).apply { world.mobs += Mob(Beast.URCHIN, x - 160, y + 60) }) }

    @Test fun night() {
        play("07_tide", at(Biome.SAND).apply {
            time = Sim.DAY * .8f; put(Kind.FIRE, 70f, -10f) { fuel = 90f }
            world.mobs += Mob(Beast.ANGLER, x + 380, y + 60).also { it.faceLeft = true }; world.mobs += Mob(Beast.ANGLER, x - 370, y - 90)
        })
    }

    @Test fun camps() { play("08_camp", camp()); play("08b_camp_night", camp(5, .8f)) }

    @Test fun lampMended() {
        play("10_lamp", Sim(5).apply { stage = 7; won = true; time = Sim.DAY * .8f; y += 90 })
        for (k in 0..6) play("lamp$k", Sim(5).apply { stage = k; time = 60f; y += 40 }, w = 800, h = 720).let { File("screenshots/lamp$k.jpg").renameTo(File("build/lamp$k.jpg")) }
    }

    @Test fun kingTide() {
        play("11_king_tide", at(Biome.SALT).apply {
            time = Sim.DAY * 4.8f; give(Item.LANTERN, 1); useSlot(slots.indexOfFirst { it.item == Item.LANTERN }); health = 41f; belly = 33f; dry = 70f
            world.mobs += Mob(Beast.ANGLER, x + 225, y + 20).also { it.faceLeft = true }; world.mobs += Mob(Beast.HOLLOW, x - 150, y + 60)
        })
    }

    @Test fun seasons() {
        play("12_fog", at(Biome.KELP).apply { time = Sim.DAY * 5.3f })
        play("13_winds", at(Biome.WRECKS).apply { time = Sim.DAY * 9 + 52f + 0f; while (gust < 1f) time += 1f })
        play("14_bloom", at(Biome.CORAL).apply { time = Sim.DAY * 13.3f; for (k in 0..4) world.mobs += Mob(Beast.MITE, x + 140 + k * 26, y + 50 + k * 17 % 40) })
        play("15_cold", at(Biome.SAND).apply { time = Sim.DAY * 17.3f; put(Kind.HEARTH, 110f, 30f) { fuel = 200f } })
    }

    @Test fun caves() {
        play("16_cave", below().apply { give(Item.TORCH, 1); useSlot(slots.indexOfFirst { it.item == Item.TORCH }); y += 70; world.mobs += Mob(Beast.EEL, x + 120, y + 30) })
        play("17_widow", below().apply { val w = world.mobs.first { it.beast == Beast.WIDOW }; x = w.x - 190; y = w.y + 20; give(Item.BRASS_LANTERN, 1); useSlot(slots.indexOfFirst { it.item == Item.BRASS_LANTERN }); w.hp = 300f; w.faceLeft = true })
        play("18_toller", at(Biome.SAND, 9).apply { time = Sim.DAY * 9.4f; clear(300f); world.mobs += Mob(Beast.TOLLER, x + 210, y + 10).also { it.windup = .3f; it.angry = 9f; it.hp = 400f; it.faceLeft = true; it.ring = .5f }; give(Item.TRIDENT, 1) })
    }

    @Test fun dread() {
        play("22_dread", at(Biome.SAND).apply {
            time = Sim.DAY * .8f; nerve = 18f
            put(Kind.FIRE, 70f, -10f) { fuel = 90f }
            wraiths += Wraith(x - 140f, y + 20f, hp = 24f, windup = .25f)
            give(Item.TRIDENT, 1)
        })
        play("23_wraiths", at(Biome.SAND, 8).apply {
            clear(300f); time = Sim.DAY * .8f; nerve = 12f; give(Item.CLUB, 1); put(Kind.FIRE, 60f, -10f) { fuel = 120f }
            wraiths += Wraith(x - 120f, y + 30f, hp = 20f, hurt = .4f); wraiths += Wraith(x - 400f, y - 150f)
            pop("-28", x - 120f, y + 30f, 0xFFB8A2D4.toInt()); pop("Dodged", x, y, 0xFFD6CBAE.toInt())
        })
    }
}
