package com.longebb

import com.longebb.game.*
import com.longebb.ui.*
import org.junit.Test

/** The same game with the phone held upright. */
class TallShots : Studio() {
    private val w = 720
    private val h = 1600

    @Test fun playing() {
        play("tall_day", camp(), w = w, h = h)
        play("tall_busy", at(Biome.SAND, 8).apply {
            give(Item.JAM, 2); pinned = Item.HEARTH; boons[Boon.QUICK] = 44f; boons[Boon.STRONG] = 20f; belly = 50f; give(Item.TORCH, 1)
            world.mobs += Mob(Beast.SKITTER, x + 90, y + 40); gain(Item.TIMBER, 2); gain(Item.SHELL, 1); say("Your lamp gutters and goes out in the wind")
        }, w = w, h = h) { ui.selected = 5 }
        play("tall_boss", at(Biome.SAND, 12).apply { world.mobs += Mob(Beast.TOLLER, x + 60, y - 330); announce("A bell is tolling", "Something very large is out on the seabed") }, w = w, h = h)
        play("tall_placing", at(Biome.SAND, 8).apply { clear(200f); give(Item.WALL, 6); put(Kind.WALL, 50f, 60f) }, w = w, h = h) { ui.placing = Item.WALL }
        play("tall_lefty", camp(), w = w, h = h) { ui.lefty = true }
    }

    @Test fun night() {
        play("tall_night", camp(3, .82f), w = w, h = h)
        play("tall_fog", at(Biome.KELP, 5).apply { time = Sim.DAY * 5.3f }, w = w, h = h)
        play("tall_cave", below().apply { nerve = 12f; give(Item.LANTERN, 1); useSlot(slots.indexOfFirst { it.item == Item.LANTERN }) }, w = w, h = h)
        play("tall_tablet", camp(), w = 960, h = 1280).also { java.io.File("screenshots/tall_tablet.jpg").renameTo(java.io.File("build/tall_tablet.jpg")) }
    }

    @Test fun sheets() {
        fun s() = camp().apply { give(Item.SCRAP, 6); give(Item.HIDE, 2); gains.clear() }
        play("tall_craft", s(), Mode.CRAFT, w = w, h = h) { ui.tab = 2; ui.recipe = Item.BRASS_PICK }
        play("tall_craft_food", s(), Mode.CRAFT, w = w, h = h) { ui.tab = 4; ui.recipe = Item.CAPTAINS_CAKE }
        play("tall_craft_ready", s(), Mode.CRAFT, w = w, h = h) { ui.tab = 0; ui.recipe = Item.ROPE }
        play("tall_chest", s(), Mode.CHEST, w = w, h = h) { ui.chest = sim.world.built.first { it.kind == Kind.CHEST } }
        play("tall_map", at(Biome.SAND, 8).apply { for (i in world.seen.indices) if (kotlin.math.hypot(i % 72 - 36f, i / 72 - 34f) < 25) world.seen[i] = 1; time = Sim.DAY * 6.3f }, Mode.PLAY, w = w, h = h) { press("map") }
    }

    @Test fun menus() {
        val v = view(w, h).also { it.sim = Sim(5).apply { time = 60f; stage = 3 }; it.journal.apply {
            found += Item.entries.take(48); made += RECIPES.take(24).map { r -> r.makes }; met += Beast.entries.take(8); slain[Beast.SKITTER] = 14; bestDay = 11; games = 4
        } }
        for (m in listOf(Mode.PAUSE, Mode.HELP, Mode.NEW, Mode.SETTINGS, Mode.OVER, Mode.WON)) { v.mode = m; shoot(v, "tall_${m.name.lowercase()}") }
        v.ui.helpPage = 2; v.mode = Mode.HELP; shoot(v, "tall_help_nerve"); v.ui.helpPage = 0
        v.mode = Mode.JOURNAL
        for (k in 0..3) { v.ui.journalTab = k; v.ui.entry = if (k < 2) 4 else -1; shoot(v, "tall_journal_$k") }
        shoot(view(w, h), "tall_title")
    }
}
