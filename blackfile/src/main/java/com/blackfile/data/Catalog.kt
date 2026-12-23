package com.blackfile.data

import java.util.Random

/** Containment classes, read from an article's tags. Order is the order of precedence. */
enum class ObjectClass(val label: String, private val tags: List<String>) {
    Explained("Explained", listOf("explained")),
    Decommissioned("Decommissioned", listOf("decommissioned")),
    Neutralized("Neutralized", listOf("neutralized")),
    Thaumiel("Thaumiel", listOf("thaumiel")),
    Apollyon("Apollyon", listOf("apollyon")),
    Archon("Archon", listOf("archon")),
    Keter("Keter", listOf("keter")),
    Euclid("Euclid", listOf("euclid")),
    Safe("Safe", listOf("safe")),
    Esoteric("Esoteric", listOf("esoteric-class", "cernunnos", "ticonderoga")),
    Pending("Pending", listOf("pending")),
    Unclassified("Unclassified", emptyList());

    companion object {
        fun of(tags: Collection<String>) = entries.first { c -> c == Unclassified || c.tags.any { it in tags } }

        /** The classes worth offering as filters, most familiar first. */
        val browsable = listOf(Safe, Euclid, Keter, Thaumiel, Apollyon, Archon, Neutralized, Esoteric, Pending)
    }
}

data class Entry(
    /** Display label, e.g. "SCP-173". */
    val id: String,
    /** Page name on the wiki, e.g. "scp-173". Unique. */
    val link: String,
    val number: Int,
    val series: String,
    val name: String,
    val rating: Int,
    val tags: List<String>,
    val images: List<String>,
    val author: String,
    /** yyyy-MM-dd */
    val created: String,
    /** The content file this article ships in, used for offline packs. */
    val pack: String,
    val url: String,
    /** Page names of the files this one mentions. */
    val refs: List<String> = emptyList(),
) {
    val objectClass = ObjectClass.of(tags)
    val cover: String? get() = images.firstOrNull()
    val mature: Boolean get() = "_adult" in tags
    /** Tags starting with "_" are wiki housekeeping. */
    val topics: List<String> get() = tags.filter { !it.startsWith("_") && it != "scp" && it != objectClass.label.lowercase() }
}

enum class Sort(val label: String) { Number("Number"), Rating("Top rated"), Newest("Newest"), Name("Name") }

data class Query(
    val text: String = "",
    val classes: Set<ObjectClass> = emptySet(),
    val series: String? = null,
    val tag: String? = null,
    val withImages: Boolean = false,
    val sort: Sort = Sort.Number,
) {
    val filterCount get() = classes.size + (if (series != null) 1 else 0) + (if (tag != null) 1 else 0) + (if (withImages) 1 else 0)
}

data class SeriesInfo(val key: String, val label: String, val range: String?, val count: Int)

/** Every file's metadata, held in memory. Ten thousand small rows filter in a few milliseconds. */
class Catalog(all: List<Entry>) {
    val entries: List<Entry> = all.sortedWith(compareBy<Entry> { it.number }.thenBy { it.id })
    private val byLink = entries.associateBy { it.link }

    fun byLink(link: String): Entry? = byLink[link.lowercase().removePrefix("adult:")]

    val connections by lazy { Connections(this) }

    val classCounts: Map<ObjectClass, Int> by lazy { entries.groupingBy { it.objectClass }.eachCount() }

    val series: List<SeriesInfo> by lazy {
        entries.groupingBy { it.series }.eachCount()
            .map { (key, n) -> SeriesInfo(key, seriesLabel(key), seriesRange(key), n) }
            .sortedWith(compareBy({ seriesIndex(it.key) ?: 99 }, { it.label }))
    }

    /** Content files with their article counts, for offline downloads. */
    val packs: List<Pair<String, Int>> by lazy {
        entries.filter { it.pack.isNotEmpty() }.groupingBy { it.pack }.eachCount().toList().sortedBy { packOrder(it.first) }
    }

    fun topRated(mature: Boolean) = entries.filter { mature || !it.mature }.sortedByDescending { it.rating }

    fun illustrated(mature: Boolean) = topRated(mature).filter { "illustrated" in it.tags && it.cover != null }

    /** The home deck: files with a hand-written brief, in a new order each day, led by one with a picture. */
    fun deck(epochDay: Long, written: Set<String>, mature: Boolean): List<Entry> {
        val pool = topRated(mature)
        val cards = pool.filter { it.link in written }.ifEmpty { pool.take(200) }.sortedBy { it.link }.shuffled(Random(epochDay * 7919))
        val first = cards.firstOrNull { it.cover != null } ?: return cards
        return listOf(first) + (cards - first)
    }

    fun shuffled(seed: Long, mature: Boolean): List<Entry> = entries.filter { mature || !it.mature }.shuffled(Random(seed))

    fun search(q: Query, mature: Boolean = true): List<Entry> {
        val text = q.text.trim().lowercase()
        val number = Regex("""^(?:scp)?[\s-]*0*(\d+)$""").find(text)?.groupValues?.get(1)
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val hits = ArrayList<Pair<Entry, Int>>()
        for (e in entries) {
            if (!mature && e.mature) continue
            if (q.classes.isNotEmpty() && e.objectClass !in q.classes) continue
            if (q.series != null && e.series != q.series) continue
            if (q.tag != null && q.tag !in e.tags) continue
            if (q.withImages && e.cover == null) continue
            val score = if (text.isEmpty()) 0 else score(e, text, words, number)
            if (score >= 0) hits += e to score
        }
        val order: Comparator<Entry> = when (q.sort) {
            Sort.Number -> compareBy { it.number }
            Sort.Rating -> compareByDescending { it.rating }
            Sort.Newest -> compareByDescending { it.created }
            Sort.Name -> compareBy({ it.name.isEmpty() }, { it.name.lowercase() })
        }
        return hits.sortedWith(compareBy<Pair<Entry, Int>> { it.second }.then { a, b -> order.compare(a.first, b.first) }).map { it.first }
    }

    /** Lower is better; -1 is no match. */
    private fun score(e: Entry, text: String, words: List<String>, number: String?): Int {
        if (number != null) {
            val n = e.number.toString()
            return if (n == number) 0 else if (n.startsWith(number)) 1 else if (e.name.lowercase().contains(text)) 2 else -1
        }
        val name = e.name.lowercase()
        if (name == text) return 0
        if (name.startsWith(text)) return 1
        if (words.all { it in name }) return 2
        if (words.all { w -> w in name || e.id.lowercase().contains(w) || e.tags.any { it.startsWith(w) } || e.author.lowercase().startsWith(w) }) return 3
        return -1
    }

    companion object {
        private fun seriesIndex(key: String) = key.removePrefix("series-").toIntOrNull()

        fun seriesLabel(key: String): String = seriesIndex(key)?.let { "Series $it" }
            ?: if (key == "scp-001") "001 proposals" else key.replaceFirstChar { it.uppercase() }

        fun seriesRange(key: String): String? = seriesIndex(key)?.let { n ->
            if (n == 1) "001–999" else "${(n - 1) * 1000}–${n * 1000 - 1}"
        }

        private fun packOrder(file: String) =
            Regex("""series-([\d.]+)\.json""").find(file)?.groupValues?.get(1)?.toDoubleOrNull() ?: 99.0

        /** "content_series-6.5.json" is the second half of series 6. */
        fun packLabel(file: String): String {
            val key = file.removePrefix("content_").removeSuffix(".json")
            val m = Regex("""series-(\d+)\.(\d)""").matchEntire(key) ?: return seriesLabel(key)
            val n = m.groupValues[1].toInt()
            val from = (n - 1) * 1000 + if (m.groupValues[2] == "5") 500 else 0
            return "Series $n, $from–${from + 499}"
        }
    }
}
