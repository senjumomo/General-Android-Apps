package com.longebb.game

enum class Group(val title: String) {
    PARTS("Parts"), TOOLS("Tools"), LIGHT("Light"), FOOD("Food"), FIGHT("Fight"), CAMP("Camp"), ODD("Oddities")
}

enum class Station(val title: String, val kind: Kind?) {
    HAND("By hand", null), BENCH("Tinker's bench", Kind.BENCH), KILN("Kiln", Kind.KILN), POT("Chowder pot", Kind.POT)
}

/** Things you switch on rather than use up. Only one of each kind works at a time. */
enum class Wear { LIGHT, BODY, ARM, FEET }

/** What a good meal does for you. */
enum class Boon(val title: String, val seconds: Float) {
    QUICK("Quick", 90f), DRYSHOD("Dryshod", 120f), GLOW("Glowing", 90f),
    FULL("Well fed", 180f), STRONG("Strong", 120f), BUSY("Busy", 120f),
}

enum class Item(
    val title: String,
    val blurb: String,
    val group: Group = Group.PARTS,
    val stack: Int = 20,
    val food: Int = 0,
    val heal: Int = 0,
    /** Uses for tools and wear, seconds of light for lights; 0 for plain things. */
    val durability: Int = 0,
    /** Days before it rots; 0 keeps for ever. */
    val keeps: Float = 0f,
    val cooksTo: String? = null,
    val places: Kind? = null,
    val wear: Wear? = null,
    val boon: Boon? = null,
    /** Where to look for it, shown when a recipe is short of it. */
    val from: String = "",
) {
    TIMBER("Driftwood", "Burns well. Builds better.", from = "Lies about everywhere. Fell mast kelp for more."),
    FIBRE("Eelgrass", "Twists into good rope.", from = "Pull up grey-green tufts on the sand and in the kelp."),
    SHELL("Razor shell", "Sharp enough for a blade.", from = "Washed up in pairs. Boulders hide some too."),
    STONE("Saltstone", "Heavy, and tastes awful.", from = "Mine boulders with a pick. The salt flats are full of them."),
    SCRAP("Ship's scrap", "Bolts and plate from the wrecks.", from = "Heaps among the wrecks. Break up hulls for more."),
    JELLY("Moon jelly", "Still glowing. Still wobbling.", from = "Moon jellies drift in the kelp. A hand net takes two at once."),
    HIDE("Tarred hide", "Waterproof, reluctantly.", from = "Boatbacks carry it. So do anglers and hollow divers."),
    PEARL("Clam pearl", "It hums if you hold it.", from = "Prise clams open with a pick. Some clams bite."),
    LENS("Pearl lens", "The Dead Lamp's missing eye.", Group.ODD),
    GRAPES("Sea grapes", "Salty little pops.", Group.FOOD, food = 9, keeps = 3f, cooksTo = "TOASTED", from = "Dark bushes with red fruit, thickest in the dead coral."),
    MEAT("Raw crab", "Better with fire.", Group.FOOD, food = 10, heal = -4, keeps = 1.5f, cooksTo = "ROAST", from = "Skitters and pinchers. A crab trap catches it for you."),
    TOASTED("Toasted grapes", "Crisp and sweet.", Group.FOOD, food = 14, heal = 2, keeps = 3f),
    ROAST("Roast crab", "Smells like home.", Group.FOOD, food = 28, heal = 6, keeps = 3f),
    CHOWDER("Chowder", "A whole meal in a bowl.", Group.FOOD, food = 65, heal = 25, keeps = 5f),
    HATCHET("Shell hatchet", "Fells mast kelp and breaks up wrecks.", Group.TOOLS, 1, durability = 60),
    PICK("Shell pick", "Cracks boulders, clams and dead coral.", Group.TOOLS, 1, durability = 50),
    HARPOON("Harpoon", "Keeps the hungry at a distance.", Group.FIGHT, 1, durability = 70),
    LANTERN("Jelly lantern", "Carry the light with you. Lasts about one night.", Group.LIGHT, 1, durability = 150, wear = Wear.LIGHT),
    OILSKIN("Oilskin", "Softens blows, and you soak half as fast.", Group.FIGHT, 1, durability = 40, wear = Wear.BODY),
    DRIFTFIRE("Driftfire", "A quick fire. Feed it wood and cook on it.", Group.LIGHT, 5, places = Kind.FIRE),
    POT("Chowder pot", "Ten different meals, each good for something.", Group.FOOD, 5, places = Kind.POT),
    TENT("Bell tent", "Sleep the tide away. Good for four nights.", Group.CAMP, 5, places = Kind.TENT),

    // Materials
    CLAY("Grey clay", "Cold, and in no hurry.", from = "Dig wet clay beds with a spade. Look on the salt flats and the sand."),
    SAND("Fine sand", "The kiln turns it to glass.", from = "Comes up with the clay when you dig."),
    BONE("Old bone", "It was somebody's fish once.", from = "Bone piles, and the whale. Beasts leave some too."),
    CORAL("Dead coral", "Brittle branches, still faintly pink.", from = "Break dead coral trees with a pick."),
    SALT("Sea salt", "Keeps food honest.", from = "Scrape the white crusts on the salt flats."),
    ROPE("Eelgrass rope", "Three strands and a lot of spit."),
    BRASS("Brass plate", "Scrap, persuaded to behave."),
    GLASS("Sea glass", "Green, thick and full of bubbles.", from = "Fire it in a kiln, or find shards in the trench caves."),
    OIL("Lamp oil", "Burns slow and smells of regret.", from = "Render it at the bench. Anglers carry it, and it seeps up in the caves."),
    AMBERGRIS("Ambergris", "Worth a ship, if there were ships.", from = "The whale, buried chests, the caves, and some mornings the tide leaves a lump."),
    BELL_HEART("Bell heart", "The Toller's clapper. It is still warm.", stack = 5, from = "The Toller carries it. It walks from day 10."),
    WIDOW_LURE("Widow's lure", "A light that has never once gone out.", stack = 5, from = "The Lantern Widow, deep in the trench caves."),
    SEED("Kale seed", "Plant it in a kelp bed.", from = "Shake loose from sea kale and mast kelp."),
    ROT("Rot", "Feed it to a kelp bed. Do not feed it to yourself.", from = "Leave food too long."),

    // Food
    FISH("Trench fish", "All eyes and teeth.", Group.FOOD, food = 8, heal = -2, keeps = 1.5f, cooksTo = "GRILLED", from = "Fish off the trench edge with a line, or set a trap."),
    KALE("Sea kale", "Chewy. Good for you, allegedly.", Group.FOOD, food = 7, heal = 1, keeps = 3f, from = "Grows wild in the kelp, or in a kelp bed."),
    GRILLED("Grilled fish", "Mostly bones, but hot.", Group.FOOD, food = 24, heal = 6, keeps = 3f),
    JERKY("Dried strips", "Keeps for weeks. So does the taste.", Group.FOOD, food = 24, heal = 3, keeps = 20f, from = "Hang raw crab or fish on a drying rack."),
    RATION("Salt ration", "Never spoils. Never improves.", Group.FOOD, food = 22, heal = 2, from = "Pack raw crab or fish in a salt barrel. One makes two."),
    STEW("Fisher's stew", "Fills most of a hole.", Group.FOOD, food = 60, heal = 18, keeps = 5f),
    JAM("Sea grape jam", "Walk a quarter faster.", Group.FOOD, food = 28, keeps = 20f, boon = Boon.QUICK),
    BROTH("Kale broth", "Soak and chill far slower.", Group.FOOD, food = 24, heal = 6, keeps = 5f, boon = Boon.DRYSHOD),
    PUDDING("Jelly pudding", "You glow. You keep glowing.", Group.FOOD, food = 20, keeps = 5f, boon = Boon.GLOW),
    PICKLED("Pickled fish", "Hunger comes on far slower.", Group.FOOD, food = 35, heal = 4, keeps = 20f, boon = Boon.FULL),
    CAKES("Crab cakes", "Hit half as hard again.", Group.FOOD, food = 55, heal = 8, keeps = 5f, boon = Boon.STRONG),
    BONE_SOUP("Bone soup", "Mends most of what is broken.", Group.FOOD, food = 18, heal = 55, keeps = 5f),
    CORAL_TEA("Coral tea", "Chop, mine and gather much faster.", Group.FOOD, food = 6, heal = 4, keeps = 5f, boon = Boon.BUSY),
    CAPTAINS_CAKE("Captain's cake", "Three tiers. One wish.", Group.FOOD, food = 100, heal = 100, keeps = 20f, boon = Boon.STRONG),
    RACK("Drying rack", "Dries three raw crab or fish at a time.", Group.FOOD, 5, places = Kind.RACK),
    BARREL("Salt barrel", "Turns one raw thing into two that keep for ever.", Group.FOOD, 5, places = Kind.BARREL),
    KELP_BED("Kelp bed", "Plant kale seed. Feed it rot to hurry it.", Group.FOOD, 5, places = Kind.KELP_BED),

    // Tools
    BRASS_HATCHET("Brass hatchet", "Cuts twice as deep and lasts far longer.", Group.TOOLS, 1, durability = 170),
    BRASS_PICK("Brass pick", "Bites twice as deep and lasts far longer.", Group.TOOLS, 1, durability = 150),
    SPADE("Shell spade", "Digs clay, sand and buried chests.", Group.TOOLS, 1, durability = 45),
    TRAP("Crab trap", "Set it and wander off. Catches crab and fish.", Group.TOOLS, 5, places = Kind.TRAP),
    LINE("Fishing line", "Stand at the trench edge and fish. Best at night.", Group.TOOLS, 1, durability = 35),
    HAND_NET("Hand net", "Scoops up skitters and jellies without a fight.", Group.TOOLS, 1, durability = 30),
    SALVAGE_BAR("Salvage bar", "Wrecks give up twice as much, and sometimes treasure.", Group.TOOLS, 1, durability = 60),
    MENDING_KIT("Mending kit", "Repairs whatever you own that is most worn.", Group.TOOLS, 5),

    // Light
    TORCH("Torch", "Cheap, bright and brief.", Group.LIGHT, 1, durability = 80, wear = Wear.LIGHT),
    HEARTH("Stone hearth", "Burns slowly and holds four nights of wood.", Group.LIGHT, 5, places = Kind.HEARTH),
    LAMP_POST("Lamp post", "Lights itself each night while it has oil.", Group.LIGHT, 5, places = Kind.LAMP_POST),
    FLARE("Flare", "A great circle of light, for fifteen seconds.", Group.LIGHT, 10),
    BRASS_LANTERN("Brass lantern", "Bright, and fills itself from your lamp oil.", Group.LIGHT, 1, durability = 300, wear = Wear.LIGHT),
    GLOW_PAINT("Glow paint", "A dab on the ground shines for three nights.", Group.LIGHT, 20, places = Kind.GLOW),

    // Fighting
    CLUB("Bone club", "Heavy and short. Get close.", Group.FIGHT, 1, durability = 60),
    TRIDENT("Brass trident", "Long reach, three opinions.", Group.FIGHT, 1, durability = 150),
    THROW_NET("Throwing net", "Pins the nearest beast for six seconds.", Group.FIGHT, 10),
    SHELL_ARMOUR("Shell armour", "Takes more than half of every blow.", Group.FIGHT, 1, durability = 60, wear = Wear.BODY),
    SHIELD("Shell shield", "Stops one bite completely every few seconds.", Group.FIGHT, 1, durability = 30, wear = Wear.ARM),
    SPIKES("Spike trap", "Hurts every beast that crosses it.", Group.FIGHT, 10, places = Kind.SPIKES),
    DECOY("Decoy lure", "Hunters chase it instead of you, until it breaks.", Group.FIGHT, 10, places = Kind.DECOY),

    // Camp
    BENCH("Tinker's bench", "Opens up brass, armour and everything clever.", Group.CAMP, 5, places = Kind.BENCH),
    KILN("Kiln", "Smelts brass and fires glass.", Group.CAMP, 5, places = Kind.KILN),
    CHEST("Sea chest", "Holds sixteen things. Craft straight from it nearby.", Group.CAMP, 5, places = Kind.CHEST),
    BEDROLL("Bedroll", "Sleep once, beside a light.", Group.CAMP, 5, places = Kind.BEDROLL),
    WALL("Driftwood wall", "Beasts must break it down.", Group.CAMP, 40, places = Kind.WALL),
    GATE("Gate", "Lets you through and nothing else.", Group.CAMP, 10, places = Kind.GATE),
    TIDE_BELL("Tide bell", "Warns you before the tide. Ring it to scare beasts.", Group.CAMP, 5, places = Kind.TIDE_BELL),
    SIGNPOST("Signpost", "An arrow points you back to the nearest one.", Group.CAMP, 10, places = Kind.SIGNPOST),

    // Oddities
    TIDE_GLASS("Tide glass", "Stops the clock for a minute. Three turns.", Group.ODD, 1, durability = 3),
    CLOAK("Angler cloak", "Anglers take you for one of their own.", Group.ODD, 1, durability = 240, wear = Wear.BODY),
    WHISTLE("Bone whistle", "Every beast in earshot runs.", Group.ODD, 1, durability = 10),
    CHARM("Pearl charm", "Carry it. It breaks so that you don't.", Group.ODD, 5),
    BOOTS("Lead boots", "Soak much slower. Walk a little slower.", Group.ODD, 1, durability = 200, wear = Wear.FEET),
    STORM_JAR("Storm jar", "Open it, and stand well back. You can't.", Group.ODD, 10);

    val cooked: Item? get() = cooksTo?.let { valueOf(it) }
    val raw get() = this == MEAT || this == FISH
}

class Recipe(val makes: Item, val at: Station, val count: Int, vararg val needs: Pair<Item, Int>) {
    /** Oddities have to be learned from logbook pages first. */
    val paged get() = makes.group == Group.ODD && makes != Item.LENS
}

private fun hand(i: Item, vararg n: Pair<Item, Int>, makes: Int = 1) = Recipe(i, Station.HAND, makes, *n)
private fun bench(i: Item, vararg n: Pair<Item, Int>, makes: Int = 1) = Recipe(i, Station.BENCH, makes, *n)
private fun kiln(i: Item, vararg n: Pair<Item, Int>) = Recipe(i, Station.KILN, 1, *n)
private fun pot(i: Item, vararg n: Pair<Item, Int>) = Recipe(i, Station.POT, 1, *n)

val RECIPES: List<Recipe> = listOf(
    hand(Item.ROPE, Item.FIBRE to 3),
    kiln(Item.BRASS, Item.SCRAP to 3, Item.TIMBER to 1),
    kiln(Item.GLASS, Item.SAND to 2, Item.TIMBER to 1),
    bench(Item.OIL, Item.JELLY to 2, Item.BONE to 1, makes = 2),

    hand(Item.HATCHET, Item.TIMBER to 1, Item.SHELL to 2, Item.FIBRE to 1),
    hand(Item.PICK, Item.TIMBER to 2, Item.SHELL to 2, Item.FIBRE to 1),
    hand(Item.SPADE, Item.TIMBER to 2, Item.SHELL to 3, Item.ROPE to 1),
    hand(Item.HAND_NET, Item.TIMBER to 2, Item.ROPE to 2),
    hand(Item.LINE, Item.TIMBER to 2, Item.ROPE to 1, Item.BONE to 1),
    hand(Item.TRAP, Item.TIMBER to 3, Item.ROPE to 2),
    bench(Item.BRASS_HATCHET, Item.BRASS to 2, Item.TIMBER to 2, Item.ROPE to 1),
    bench(Item.BRASS_PICK, Item.BRASS to 2, Item.TIMBER to 2, Item.ROPE to 1),
    bench(Item.SALVAGE_BAR, Item.BRASS to 1, Item.SCRAP to 2),
    bench(Item.MENDING_KIT, Item.ROPE to 1, Item.SCRAP to 2, Item.SHELL to 2),

    hand(Item.TORCH, Item.TIMBER to 1, Item.FIBRE to 2),
    hand(Item.DRIFTFIRE, Item.TIMBER to 4, Item.FIBRE to 2),
    hand(Item.LANTERN, Item.JELLY to 2, Item.SHELL to 1, Item.FIBRE to 2),
    hand(Item.GLOW_PAINT, Item.JELLY to 2, Item.CLAY to 1, makes = 3),
    bench(Item.HEARTH, Item.STONE to 8, Item.CLAY to 3),
    bench(Item.LAMP_POST, Item.TIMBER to 3, Item.GLASS to 1, Item.ROPE to 1),
    bench(Item.BRASS_LANTERN, Item.BRASS to 2, Item.GLASS to 1, Item.ROPE to 1),
    bench(Item.FLARE, Item.SCRAP to 1, Item.OIL to 1, Item.FIBRE to 1, makes = 2),

    hand(Item.POT, Item.SCRAP to 3, Item.STONE to 4),
    hand(Item.RACK, Item.TIMBER to 4, Item.ROPE to 2),
    hand(Item.KELP_BED, Item.TIMBER to 4, Item.CLAY to 3),
    bench(Item.BARREL, Item.TIMBER to 5, Item.SCRAP to 2),
    pot(Item.CHOWDER, Item.MEAT to 1, Item.GRAPES to 2),
    pot(Item.STEW, Item.FISH to 2, Item.KALE to 1),
    pot(Item.JAM, Item.GRAPES to 4),
    pot(Item.BROTH, Item.KALE to 2, Item.SALT to 1),
    pot(Item.PUDDING, Item.JELLY to 2, Item.GRAPES to 1),
    pot(Item.PICKLED, Item.FISH to 1, Item.SALT to 1, Item.KALE to 1),
    pot(Item.CAKES, Item.MEAT to 2, Item.KALE to 1),
    pot(Item.BONE_SOUP, Item.BONE to 2, Item.KALE to 1, Item.SALT to 1),
    pot(Item.CORAL_TEA, Item.CORAL to 1, Item.GRAPES to 1),
    pot(Item.CAPTAINS_CAKE, Item.AMBERGRIS to 1, Item.GRAPES to 3, Item.SALT to 1),

    hand(Item.HARPOON, Item.TIMBER to 2, Item.SHELL to 2, Item.FIBRE to 3),
    hand(Item.CLUB, Item.BONE to 2, Item.ROPE to 1),
    hand(Item.THROW_NET, Item.ROPE to 2, Item.STONE to 2),
    hand(Item.OILSKIN, Item.HIDE to 3, Item.FIBRE to 4),
    bench(Item.TRIDENT, Item.BRASS to 2, Item.TIMBER to 2, Item.ROPE to 1),
    bench(Item.SHELL_ARMOUR, Item.SHELL to 8, Item.HIDE to 1, Item.ROPE to 2),
    bench(Item.SHIELD, Item.TIMBER to 3, Item.SHELL to 4, Item.BRASS to 1),
    bench(Item.SPIKES, Item.TIMBER to 2, Item.BONE to 2),
    bench(Item.DECOY, Item.JELLY to 1, Item.BONE to 1, Item.ROPE to 1),

    hand(Item.BENCH, Item.TIMBER to 6, Item.STONE to 4, Item.SCRAP to 2),
    hand(Item.BEDROLL, Item.FIBRE to 8, Item.HIDE to 1),
    hand(Item.TENT, Item.TIMBER to 6, Item.HIDE to 2, Item.FIBRE to 6),
    hand(Item.WALL, Item.TIMBER to 3, makes = 2),
    hand(Item.GATE, Item.TIMBER to 4, Item.ROPE to 1),
    hand(Item.SIGNPOST, Item.TIMBER to 2),
    bench(Item.KILN, Item.STONE to 8, Item.CLAY to 6),
    bench(Item.CHEST, Item.TIMBER to 8, Item.ROPE to 2, Item.SCRAP to 1),
    bench(Item.TIDE_BELL, Item.BRASS to 1, Item.ROPE to 1, Item.TIMBER to 2),

    bench(Item.LENS, Item.PEARL to 3, Item.SCRAP to 2),
    bench(Item.TIDE_GLASS, Item.GLASS to 2, Item.PEARL to 1, Item.SAND to 2),
    bench(Item.CLOAK, Item.HIDE to 4, Item.JELLY to 2, Item.OIL to 1),
    bench(Item.WHISTLE, Item.BONE to 2, Item.PEARL to 1),
    bench(Item.CHARM, Item.PEARL to 2, Item.ROPE to 1, Item.BRASS to 1),
    bench(Item.BOOTS, Item.BRASS to 1, Item.HIDE to 2, Item.SCRAP to 4),
    bench(Item.STORM_JAR, Item.GLASS to 1, Item.SALT to 2, Item.JELLY to 1),
)

fun recipeFor(i: Item): Recipe? = RECIPES.firstOrNull { it.makes == i }

class Repair(val title: String, vararg val needs: Pair<Item, Int>)

/** The seven repairs of the Dead Lamp. Each leans on a different corner of the world. */
val REPAIRS = listOf(
    Repair("the footings", Item.TIMBER to 12, Item.STONE to 10),
    Repair("the stairs", Item.SCRAP to 10, Item.HIDE to 2),
    Repair("the walls", Item.CLAY to 12, Item.SAND to 6, Item.CORAL to 6),
    Repair("the clockwork", Item.BRASS to 6, Item.ROPE to 6),
    Repair("the fog bell", Item.BELL_HEART to 1, Item.OIL to 6),
    Repair("the great lens", Item.LENS to 1, Item.GLASS to 6, Item.JELLY to 6),
    Repair("the light itself", Item.WIDOW_LURE to 1, Item.AMBERGRIS to 3),
)

/** Everything that stands still. [radius] blocks walking; 0 can be walked over. */
enum class Kind(val radius: Float, val title: String, val built: Boolean = false) {
    MAST_KELP(20f, "Mast kelp"), EELGRASS(0f, "Eelgrass"), DRIFTWOOD(0f, "Driftwood"), SHELLS(0f, "Razor shells"),
    SCRAP_HEAP(0f, "Scrap heap"), GRAPES(16f, "Sea grapes"), BOULDER(32f, "Boulder"), WRECK(44f, "Wreck"),
    CLAM(28f, "Clam"), FIRE(20f, "Driftfire", true), POT(22f, "Chowder pot", true), TENT(46f, "Bell tent", true),
    LIGHTHOUSE(66f, "The Dead Lamp"), DROP(0f, ""),

    BONES(0f, "Bone pile"), CORAL_TREE(24f, "Dead coral"), CLAY_BED(0f, "Clay bed"), SALT_CRUST(0f, "Salt crust"),
    SEA_KALE(0f, "Sea kale"), OIL_SEEP(0f, "Oil seep"), SEA_GLASS(0f, "Glass shards"), GLOWCAP(12f, "Glowcaps"),
    CAVE_MOUTH(0f, "Trench cave"), CAVE_ROPE(0f, "Way up"), BURIED_CHEST(0f, "Something buried"),
    SATCHEL(0f, "Old satchel"), WHALE(70f, "Whale bones"),

    HEARTH(30f, "Stone hearth", true), LAMP_POST(12f, "Lamp post", true), GLOW(0f, "Glow paint", true), FLARE(0f, "Flare", true),
    RACK(24f, "Drying rack", true), BARREL(20f, "Salt barrel", true), KELP_BED(30f, "Kelp bed", true), TRAP(18f, "Crab trap", true),
    SPIKES(0f, "Spike trap", true), DECOY(12f, "Decoy lure", true), BENCH(34f, "Tinker's bench", true), KILN(34f, "Kiln", true),
    CHEST(24f, "Sea chest", true), BEDROLL(0f, "Bedroll", true), WALL(25f, "Driftwood wall", true), GATE(25f, "Gate", true),
    TIDE_BELL(16f, "Tide bell", true), SIGNPOST(10f, "Signpost", true);

    /** The item that sets this down, for picking it back up. */
    val item: Item? get() = Item.entries.firstOrNull { it.places == this }
}

enum class Beast(val title: String, val hp: Float, val speed: Float, val damage: Float, val radius: Float, val blurb: String) {
    SKITTER("Skitter", 12f, 190f, 0f, 14f, "Runs from everything. Usually right to."),
    PINCHER("Pincher", 45f, 155f, 9f, 24f, "Guards a patch of ground nobody wants."),
    BOATBACK("Boatback", 120f, 130f, 16f, 40f, "Gentle, until you aren't. The boat was not always empty."),
    JELLY("Moon jelly", 10f, 28f, 3f, 18f, "Stings if you bump it. Glows if you bottle it."),
    ANGLER("Angler", 60f, 150f, 13f, 30f, "Comes in with the tide. Light burns it, so it waits at the edge."),
    EEL("Trench eel", 38f, 230f, 10f, 20f, "Coils, lunges, rests. Hit it while it rests."),
    URCHIN("Tumble urchin", 34f, 210f, 9f, 22f, "Rolls in a straight line. Step aside."),
    HOLLOW("Hollow diver", 90f, 88f, 18f, 24f, "An empty suit, still walking. Light only slows it."),
    MIMIC("Snapjaw", 60f, 0f, 15f, 28f, "A clam with ambitions. Real clams don't blink."),
    MITE("Bloom mite", 7f, 175f, 3f, 9f, "They come with the red bloom, never alone."),
    TOLLER("The Toller", 620f, 74f, 26f, 74f, "It wears the bell of a drowned church, and it walks. Get clear when it rears up."),
    WIDOW("The Lantern Widow", 520f, 128f, 20f, 56f, "The mother of anglers. Light does not hurt her. She puts it out."),
    ;
    val boss get() = this == TOLLER || this == WIDOW
}

enum class Biome(val title: String) {
    TRENCH("The trench"), SAND("Sand"), KELP("Kelp forest"), CORAL("Dead coral"), WRECKS("Wreck yard"), SALT("Salt flats"),
    CAVE("Trench cave"), GLOWBED("Glow bed"),
}

/** Four days of each, round and round. */
enum class Season(val title: String, val blurb: String) {
    CALM("The Calm", "Nothing wants to kill you more than usual."),
    FOG("The Fog", "You can't see far, and anglers hunt by day. Stay near light."),
    WINDS("Salt Winds", "When it gusts, shelter by a wall, wreck or boulder."),
    BLOOM("The Red Bloom", "Food rots fast, plants grow fast, and mites come in swarms."),
    COLD("The Deep Cold", "You chill away from a fire, even by day. Nothing grows."),
}

/** Who is under the helmet. */
enum class Hero(
    val title: String, val trade: String, val good: String, val bad: String, val unlock: String,
    val maxHealth: Float = 100f, val hunger: Float = 1f, val soak: Float = 1f, val hit: Float = 1f,
    val spoil: Float = 1f, val wear: Float = 1f, val feast: Float = 1f,
    /** Nerve that daylight gives back each second, and how hard the dark takes it. */
    val sun: Float = 0f, val dark: Float = 1f,
    /** Wears no helmet, so there is a face to see. */
    val bare: Boolean = false,
) {
    PIM("Pim", "Lamplighter", "Starts with two torches", "No bad habits yet", "From the start"),
    OLLA("Olla", "Ship's cook", "Meals do half as much again, food keeps twice as long", "Hits a quarter softer", "Cook 5 different meals",
        hit = .75f, spoil = .5f, feast = 1.5f),
    MARROW("Marrow", "Old diver", "Soaks at half the speed, hits a fifth harder", "Always hungry", "Climb down into a trench cave",
        hunger = 1.45f, soak = .5f, hit = 1.2f),
    FENN("Fenn", "Tinkerer", "Tools last twice as long, knows two logbook pages", "Frail: 70 health", "Make 25 different things",
        maxHealth = 70f, wear = .5f),
    SUNNY("Sunny", "Beachcomber", "Nerve returns by day, starts with six shells", "Loses Nerve faster in the dark", "From the start",
        sun = .3f, dark = 1.5f, bare = true),
}
