package com.longebb.game

/** What the player has ever found, made and faced. Outlives any one game. */
class Journal {
    val found = HashSet<Item>()
    val made = HashSet<Item>()
    val slain = HashMap<Beast, Int>()
    val met = HashSet<Beast>()
    val seasons = HashSet<Season>()
    var bestDay = 0
    var games = 0
    var lampsLit = 0
    var caved = false

    fun meals() = RECIPES.count { it.at == Station.POT && it.makes in made }

    fun unlocked(h: Hero) = when (h) {
        Hero.PIM, Hero.SUNNY -> true
        Hero.OLLA -> meals() >= 5
        Hero.MARROW -> caved
        Hero.FENN -> made.size >= 25
    }

    fun progress(h: Hero) = when (h) {
        Hero.PIM, Hero.SUNNY -> ""
        Hero.OLLA -> "${meals()} of 5"
        Hero.MARROW -> "not yet"
        Hero.FENN -> "${made.size} of 25"
    }

    fun write() = listOf(
        "found " + found.joinToString(" ") { it.name }, "made " + made.joinToString(" ") { it.name },
        "slain " + slain.entries.joinToString(" ") { "${it.key.name}=${it.value}" }, "met " + met.joinToString(" ") { it.name },
        "seasons " + seasons.joinToString(" ") { it.name }, "best $bestDay", "games $games", "lamps $lampsLit", "caved $caved",
    ).joinToString("\n")

    companion object {
        /** Reads what it recognises and quietly skips the rest. */
        fun read(text: String) = Journal().apply {
            for (l in text.lines()) {
                val w = l.trim().split(' ').filter { it.isNotEmpty() }
                val rest = w.drop(1)
                when (w.firstOrNull()) {
                    "found" -> rest.forEach { n -> Item.entries.find { it.name == n }?.let { found += it } }
                    "made" -> rest.forEach { n -> Item.entries.find { it.name == n }?.let { made += it } }
                    "met" -> rest.forEach { n -> Beast.entries.find { it.name == n }?.let { met += it } }
                    "seasons" -> rest.forEach { n -> Season.entries.find { it.name == n }?.let { seasons += it } }
                    "slain" -> rest.forEach { p -> Beast.entries.find { it.name == p.substringBefore('=') }?.let { slain[it] = p.substringAfter('=').toIntOrNull() ?: 0 } }
                    "best" -> bestDay = rest.firstOrNull()?.toIntOrNull() ?: 0
                    "games" -> games = rest.firstOrNull()?.toIntOrNull() ?: 0
                    "lamps" -> lampsLit = rest.firstOrNull()?.toIntOrNull() ?: 0
                    "caved" -> caved = rest.firstOrNull() == "true"
                }
            }
        }
    }
}
