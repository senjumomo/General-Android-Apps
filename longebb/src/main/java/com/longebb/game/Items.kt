package com.longebb.game

enum class Item(
    val title: String,
    val blurb: String,
    val stack: Int = 20,
    val food: Int = 0,
    val heal: Int = 0,
    /** Uses for tools and wear, seconds of light for the lantern; 0 for plain materials. */
    val durability: Int = 0,
    val cooksTo: String? = null,
    val places: Kind? = null,
) {
    TIMBER("Driftwood", "Burns well. Builds better."),
    FIBRE("Eelgrass", "Twists into good rope."),
    SHELL("Razor shell", "Sharp enough for a blade."),
    STONE("Saltstone", "Heavy, and tastes awful."),
    SCRAP("Ship's scrap", "Brass and bolts from the wrecks."),
    JELLY("Moon jelly", "Still glowing. Still wobbling."),
    HIDE("Tarred hide", "Waterproof, reluctantly."),
    PEARL("Clam pearl", "It hums if you hold it."),
    LENS("Pearl lens", "The Dead Lamp's missing eye."),
    GRAPES("Sea grapes", "Salty little pops.", food = 9, cooksTo = "TOASTED"),
    MEAT("Raw crab", "Better with fire.", food = 10, heal = -4, cooksTo = "ROAST"),
    TOASTED("Toasted grapes", "Crisp and sweet.", food = 14, heal = 2),
    ROAST("Roast crab", "Smells like home.", food = 28, heal = 6),
    CHOWDER("Chowder", "A whole meal in a bowl.", food = 65, heal = 25),
    HATCHET("Shell hatchet", "Fells mast kelp and wrecks.", 1, durability = 60),
    PICK("Shell pick", "Cracks saltstone and clams.", 1, durability = 50),
    HARPOON("Harpoon", "Keeps the hungry at a distance.", 1, durability = 70),
    LANTERN("Jelly lantern", "Tap to light. Holds back the tide.", 1, durability = 150),
    OILSKIN("Oilskin", "Tap to wear. Softens blows, sheds the tide.", 1, durability = 40),
    DRIFTFIRE("Driftfire", "Tap to set down. Feed it wood.", 5, places = Kind.FIRE),
    POT("Chowder pot", "Tap to set down. Crab and grapes in.", 5, places = Kind.POT),
    TENT("Bell tent", "Tap to set down. Sleep the tide away.", 5, places = Kind.TENT);

    val cooked: Item? get() = cooksTo?.let { valueOf(it) }
}

class Recipe(val makes: Item, vararg val needs: Pair<Item, Int>)

val RECIPES = listOf(
    Recipe(Item.HATCHET, Item.TIMBER to 1, Item.SHELL to 2, Item.FIBRE to 1),
    Recipe(Item.PICK, Item.TIMBER to 2, Item.SHELL to 2, Item.FIBRE to 1),
    Recipe(Item.DRIFTFIRE, Item.TIMBER to 4, Item.FIBRE to 2),
    Recipe(Item.HARPOON, Item.TIMBER to 2, Item.SHELL to 2, Item.FIBRE to 3),
    Recipe(Item.LANTERN, Item.JELLY to 2, Item.SHELL to 1, Item.FIBRE to 2),
    Recipe(Item.POT, Item.SCRAP to 3, Item.STONE to 4),
    Recipe(Item.OILSKIN, Item.HIDE to 3, Item.FIBRE to 4),
    Recipe(Item.TENT, Item.TIMBER to 6, Item.HIDE to 2, Item.FIBRE to 6),
    Recipe(Item.LENS, Item.PEARL to 3, Item.SCRAP to 2),
)

/** What each repair of the Dead Lamp costs. */
val REPAIRS = listOf(
    listOf(Item.TIMBER to 12, Item.STONE to 10),
    listOf(Item.SCRAP to 10, Item.HIDE to 2),
    listOf(Item.LENS to 1, Item.JELLY to 6),
)

/** Everything that stands still. [radius] blocks walking; 0 can be walked over. */
enum class Kind(val radius: Float) {
    MAST_KELP(20f), EELGRASS(0f), DRIFTWOOD(0f), SHELLS(0f), SCRAP_HEAP(0f), GRAPES(16f),
    BOULDER(32f), WRECK(44f), CLAM(28f), FIRE(20f), POT(22f), TENT(46f), LIGHTHOUSE(66f), DROP(0f),
}

enum class Beast(val hp: Float, val speed: Float, val damage: Float, val radius: Float) {
    SKITTER(12f, 190f, 0f, 14f),
    PINCHER(45f, 155f, 9f, 24f),
    BOATBACK(120f, 130f, 16f, 40f),
    JELLY(10f, 28f, 3f, 18f),
    ANGLER(60f, 150f, 13f, 30f),
}

enum class Biome { TRENCH, SAND, KELP, CORAL, WRECKS, SALT }
