package com.longebb

import com.longebb.game.*
import com.longebb.ui.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Draws every sheet and menu into longebb/screenshots. */
class PanelShots : Studio() {
    @Test fun crafting() {
        fun s() = camp().apply { give(Item.SCRAP, 6); give(Item.HIDE, 2); gains.clear() }
        play("09_craft", s(), Mode.CRAFT) { ui.tab = 2; ui.recipe = Item.BRASS_PICK }
        play("09b_craft_ready", s(), Mode.CRAFT) { ui.tab = 0; ui.recipe = Item.ROPE }
        play("09c_craft_odd", s().apply { learned += Item.TIDE_GLASS }, Mode.CRAFT) { ui.tab = 7; ui.recipe = Item.TIDE_GLASS; ui.hint = Item.GLASS.from }
        play("09d_craft_food", s(), Mode.CRAFT) { ui.tab = 4; ui.recipe = Item.CAPTAINS_CAKE }
        play("09e_chest", s(), Mode.CHEST) { ui.chest = sim.world.built.first { it.kind == Kind.CHEST } }
    }

    @Test fun placing() { play("19_placing", at(Biome.SAND, 8).apply { clear(200f); give(Item.WALL, 6); put(Kind.WALL, 50f, 60f); put(Kind.WALL, 100f, 60f) }) { ui.placing = Item.WALL } }

    @Test fun selecting() { play("20_selected", at(Biome.SAND, 8).apply { give(Item.JAM, 2); pinned = Item.HEARTH; boons[Boon.QUICK] = 44f; belly = 50f; give(Item.TORCH, 1); world.mobs += Mob(Beast.SKITTER, x + 90, y + 40); gain(Item.TIMBER, 2); gain(Item.SHELL, 1) }) { ui.selected = 5 } }

    @Test fun map() {
        play("21_map", at(Biome.SAND, 8).apply { for (i in world.seen.indices) if (kotlin.math.hypot(i % 72 - 36f, i / 72 - 34f) < 25) world.seen[i] = 1; put(Kind.BENCH, 60f, 0f); time = Sim.DAY * 6.3f }, Mode.PLAY) { press("map") }
    }

    private fun Journal.some() = apply {
        found += Item.entries.take(48); made += RECIPES.take(24).map { it.makes }; made += listOf(Item.STEW, Item.JAM, Item.BROTH, Item.CAKES, Item.CHOWDER)
        met += Beast.entries.take(8); slain[Beast.SKITTER] = 14; slain[Beast.ANGLER] = 5; bestDay = 11; games = 4; caved = true
    }

    @Test fun menus() {
        val v = view().also { it.sim = Sim(5).apply { time = 60f; stage = 3 }; it.journal.some() }
        for (m in listOf(Mode.PAUSE, Mode.HELP, Mode.NEW, Mode.SETTINGS, Mode.OVER, Mode.WON)) { v.mode = m; shoot(v, "menu_${m.name.lowercase()}") }
        v.ui.helpPage = 2; v.mode = Mode.HELP; shoot(v, "menu_help_nerve"); v.ui.helpPage = 0
        v.mode = Mode.JOURNAL
        for (k in 0..3) { v.ui.journalTab = k; v.ui.entry = if (k < 2) 4 else -1; shoot(v, "journal_$k") }
    }

    /** Squarer screens: a tablet, and an old 16:9 phone. */
    @Test fun otherShapes() {
        play("shape_tablet", camp(), w = 1280, h = 960).also { File("screenshots/shape_tablet.jpg").renameTo(File("build/shape_tablet.jpg")) }
        play("shape_tablet_craft", camp(), Mode.CRAFT, w = 1280, h = 960) { ui.tab = 2; ui.recipe = Item.HATCHET }.also { File("screenshots/shape_tablet_craft.jpg").renameTo(File("build/shape_tablet_craft.jpg")) }
        play("shape_old", camp(), w = 1280, h = 720) { ui.selected = 3 }.also { File("screenshots/shape_old.jpg").renameTo(File("build/shape_old.jpg")) }
    }
}
