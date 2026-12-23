package com.blackfile.data

/** The broad sort of thing a file describes. Decides the symbol shown when there is no picture. */
enum class Kind(val label: String, private val tags: List<String> = emptyList()) {
    // Matched top to bottom, so the more telling tags come first.
    Recording("Recording", listOf("video", "cinema", "audio", "transmission")),
    Document("Document", listOf("document", "book")),
    Humanoid("Humanoid", listOf("humanoid", "human", "mister", "ghost", "deity")),
    Creature(
        "Creature",
        listOf(
            "animal", "species", "insect", "bird", "fish", "feline", "canine", "reptile", "arachnid", "cephalopod", "worm", "snake", "rodent", "equine",
            "dinosaur", "cetacean", "crustacean", "bovine", "bear", "amphibian", "primate", "swarm", "murder-monster", "alien", "faerie", "demon",
        ),
    ),
    Plant("Plant", listOf("plant", "tree", "fungus")),
    Place("Place", listOf("location", "building", "city", "island", "forest", "portal", "structure", "planet", "restaurant", "factory", "school", "afterlife")),
    Machine("Machine", listOf("computer", "robotic", "vehicle", "appliance", "electronic", "mechanical", "clockwork", "satellite", "artificial-intelligence")),
    Substance("Substance", listOf("liquid", "chemical", "gaseous", "virus", "contagion", "blood", "food", "alcohol")),
    Object("Object", listOf("artifact", "tool", "toy", "sculpture", "weapon", "clothing", "jewelry", "currency", "sphere", "game", "musical", "medical")),
    Idea("Idea", listOf("concept", "infohazard", "antimemetic", "memetic", "knowledge", "language", "mathematical", "narrative", "meta", "metafiction")),
    Phenomenon("Phenomenon", listOf("phenomenon", "ritual", "loop", "meteorological", "probability", "light", "dream", "temporal", "sleep", "media", "online", "extradimensional")),
    Unknown("Unknown");

    companion object {
        fun of(tags: Collection<String>): Kind {
            // A living thing that is also an artwork, a film or a robot is still first of all alive.
            if ("alive" in tags || "sapient" in tags) for (k in listOf(Humanoid, Creature, Plant)) if (k.tags.any { it in tags }) return k
            return entries.first { k -> k == Unknown || k.tags.any { it in tags } }
        }
    }
}

/** What a card says about a file: a sentence or two, then a few labelled lines. */
data class Brief(val kind: Kind, val hook: String, val lines: List<Pair<String, String>>, /** True when written by hand for this app. */ val written: Boolean)

object Briefs {
    /**
     * Reads the hand-written briefs. "= link kind" starts one; the first line after it is the summary
     * and the rest are "Label: value". Lines starting with # are comments.
     */
    fun parse(text: String): Map<String, Brief> {
        val out = LinkedHashMap<String, Brief>()
        for (part in text.split(Regex("(?m)^= ")).drop(1)) {
            val lines = part.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
            val (link, kind) = lines[0].split(' ')
            out[link] = Brief(
                Kind.entries.first { it.name.equals(kind, true) },
                lines[1],
                lines.drop(2).map { l -> l.substringBefore(": ") to l.substringAfter(": ") },
                written = true,
            )
        }
        return out
    }

    /** A plainer brief for every other file, from its tags and, once the article is at hand, its opening words. */
    fun auto(entry: Entry, facts: Facts?): Brief {
        val tags = entry.tags.toSet()
        fun pick(from: List<Pair<String, String>>, most: Int) = from.filter { it.first in tags }.map { it.second }.distinct().take(most)
        val lines = ArrayList<Pair<String, String>>()
        pick(effects, 2).takeIf { it.isNotEmpty() }?.let { lines += "What it does" to sentence(it) }
        pick(tempers, 2).takeIf { it.isNotEmpty() }?.let { lines += "Nature" to sentence(it) }
        pick(places, 1).takeIf { it.isNotEmpty() }?.let { lines += "Where" to sentence(it) }
        pick(dangers, 1).takeIf { it.isNotEmpty() }?.let { lines += "Danger" to sentence(it) }
        pick(endurance, 1).takeIf { it.isNotEmpty() }?.let { lines += "Can you stop it?" to sentence(it) }
        val shown = lines.take(3).toMutableList()
        if (shown.size < 3) holding[entry.objectClass]?.let { shown += "Containment" to it }
        return Brief(Kind.of(entry.tags), facts?.description?.filter { it.style.note == null }?.plain()?.let(::opening).orEmpty(), shown, written = false)
    }

    private fun sentence(parts: List<String>) = parts.joinToString(", ").replaceFirstChar { it.uppercase() }

    private val effects = listOf(
        "reality-bending" to "bends reality", "compulsion" to "compels people to act", "memory-affecting" to "alters memories", "transfiguration" to "turns things into something else",
        "hallucination" to "makes people see things", "reanimation" to "raises the dead", "teleportation" to "moves things instantly", "portal" to "opens a way elsewhere",
        "contagion" to "spreads by infection", "parasitic" to "lives inside a host", "memetic" to "spreads from mind to mind", "antimemetic" to "makes itself hard to remember",
        "cognitohazard" to "harms through the senses", "mind-affecting" to "affects minds", "metamorphic" to "changes shape", "telekinetic" to "moves things by thought",
        "telepathic" to "speaks mind to mind", "temporal" to "plays with time", "spatial" to "distorts space", "predictive" to "foretells the future", "probability" to "bends the odds",
        "ectoentropic" to "makes something out of nothing", "self-replicating" to "makes copies of itself", "infohazard" to "acts on those who know of it", "empathic" to "stirs up feelings",
        "sensory" to "changes what people sense", "gravity" to "alters gravity", "fire" to "burns", "electromagnetic" to "disturbs magnetic fields", "autonomous" to "moves by itself",
        "intangible" to "passes through solid things", "mimetic" to "imitates other things",
    )
    private val tempers = listOf(
        "predatory" to "hunts", "hostile" to "hostile", "sapient" to "thinks as we do", "sentient" to "aware", "deity" to "worshipped as a god", "ghost" to "a ghost",
        "artificial-intelligence" to "an artificial mind", "hive-mind" to "many bodies, one mind", "nocturnal" to "active at night", "child" to "a child",
    )
    private val places = listOf(
        "extradimensional" to "outside our universe", "extraterrestrial" to "beyond Earth", "subterranean" to "underground", "aquatic" to "in water",
        "online" to "on the internet", "dream" to "in dreams", "mobile" to "never in one place for long",
    )
    private val dangers = listOf(
        "k-class-scenario" to "could end the world as we know it", "uncontained" to "still loose", "radioactive" to "radioactive", "biohazard" to "a biological hazard",
        "toxic" to "poisonous", "corrosive" to "eats through what it touches",
    )
    private val endurance = listOf(
        "indestructible" to "nothing is known to damage it", "self-repairing" to "it mends itself", "adaptive" to "it adapts to what it meets",
    )
    /** What each class means for keeping hold of a thing, in plain words. */
    val holding = mapOf(
        ObjectClass.Safe to "Easy, as long as the rules are kept",
        ObjectClass.Euclid to "Works, but it can't be fully predicted",
        ObjectClass.Keter to "Very hard to keep hold of",
        ObjectClass.Thaumiel to "Used to contain other anomalies",
        ObjectClass.Apollyon to "Can't be contained",
        ObjectClass.Archon to "Could be contained, but shouldn't be",
        ObjectClass.Neutralized to "No longer needed",
        ObjectClass.Explained to "Turned out to have an ordinary cause",
        ObjectClass.Decommissioned to "Destroyed on purpose",
        ObjectClass.Pending to "Not classified yet",
    )

    private const val LONGEST = 230
    // A full stop after one of these does not end the sentence.
    private val shortForms = Regex("""(?:\b(?:dr|mr|mrs|ms|prof|sgt|lt|capt|col|gen|st|no|vs|approx|ca|c|fig|jr|sr|inc|co|al|e\.g|i\.e|u\.s|u\.k|[a-z]))\.$""", RegexOption.IGNORE_CASE)

    /** The first sentence of a description, or two when they are short. Cut at a word if even one runs long. */
    fun opening(text: String): String {
        val flat = text.replace(Regex("""\s+"""), " ").trim()
        var end = 0
        var at = 0
        while (at < flat.length) {
            val c = flat[at]
            if (c in ".!?…") {
                var stop = at + 1
                while (stop < flat.length && flat[stop] in ".!?…\"”’')") stop++
                val ends = stop >= flat.length || flat[stop] == ' ' && flat.getOrNull(stop + 1)?.let { it.isUpperCase() || !it.isLetterOrDigit() } != false
                if (ends && !shortForms.containsMatchIn(flat.substring(0, at + 1))) {
                    if (stop > LONGEST) break
                    end = stop
                    if (end > 110) break
                }
                at = stop
            } else at++
        }
        if (end > 0) return flat.substring(0, end)
        if (flat.length <= LONGEST) return flat
        return flat.take(LONGEST).substringBeforeLast(' ').trimEnd(',', ';', ':', ' ', '-', '–', '—') + "…"
    }
}
