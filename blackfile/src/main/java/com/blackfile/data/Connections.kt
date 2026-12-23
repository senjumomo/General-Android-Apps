package com.blackfile.data

import kotlin.math.ln

enum class Direction(val label: String) { Both("Mention each other"), Out("Mentioned here"), In("Mentions this file") }

data class Connection(val entry: Entry, val direction: Direction)

/** Which files mention which. Built from the wiki's own page links. */
class Connections(private val catalog: Catalog) {
    private val mentionedBy: Map<String, List<String>> = HashMap<String, MutableList<String>>().also { m ->
        for (e in catalog.entries) for (r in e.refs) m.getOrPut(r) { ArrayList() } += e.link
    }

    /** [body] adds links found in the opened article, which can point at a next-door file. */
    fun of(e: Entry, body: Collection<String> = emptyList(), mature: Boolean = true): List<Connection> {
        val out = (e.refs + body).toSet() - e.link
        val back = mentionedBy[e.link].orEmpty().toSet()
        return (out + back).mapNotNull { link ->
            val other = catalog.byLink(link) ?: return@mapNotNull null
            if (other.mature && !mature) return@mapNotNull null
            Connection(other, if (link in out && link in back) Direction.Both else if (link in out) Direction.Out else Direction.In)
        }.distinctBy { it.entry.link }.sortedWith(compareBy<Connection> { it.direction != Direction.Both }.thenByDescending { it.entry.rating })
    }

    fun linked(a: Entry, b: Entry) = b.link in a.refs || a.link in b.refs

    private val tagWeight: Map<String, Double> by lazy {
        val counts = catalog.entries.flatMap { it.topics }.groupingBy { it }.eachCount()
        counts.mapValues { (_, n) -> ln(catalog.entries.size.toDouble() / n) }
    }

    /** Files sharing the most telling tags: a rare tag in common counts for more than a common one. */
    fun similar(e: Entry, mature: Boolean = true, limit: Int = 12): List<Entry> {
        val mine = e.topics.toSet()
        return catalog.entries.asSequence()
            .filter { it.link != e.link && (mature || !it.mature) }
            .map { o -> o to o.topics.filter { it in mine } }
            .filter { it.second.isNotEmpty() && it.second.size >= minOf(2, mine.size, it.first.topics.size) }
            .map { (o, shared) -> o to shared.sumOf { tagWeight[it] ?: 0.0 } / ln(4.0 + o.topics.size) }
            .sortedWith(compareByDescending<Pair<Entry, Double>> { it.second }.thenByDescending { it.first.rating })
            .take(limit).map { it.first }.toList()
    }

    companion object {
        private val number = Regex("""^scp-(\d+)$""")

        /** Every page links to the files before and after it in the series; that is navigation, not a mention. */
        fun meaningful(link: String, own: Int, refs: List<String>): List<String> = refs.asSequence().map { it.lowercase() }
            .filter { it.startsWith("scp-") && it != link }
            .filter { r -> number.find(r)?.groupValues?.get(1)?.toIntOrNull()?.let { it != own - 1 && it != own + 1 } ?: true }
            .distinct().toList()

        /** Page names of the wiki files an article's text links to. */
        fun linksIn(article: Article): List<String> {
            val out = LinkedHashSet<String>()
            fun take(runs: List<Run>) = runs.forEach { r -> r.style.href?.let(::page)?.let { out += it } }
            fun walk(list: List<Block>) {
                for (b in list) when (b) {
                    is Block.Para -> take(b.runs)
                    is Block.Heading -> take(b.runs)
                    is Block.Quote -> walk(b.children)
                    is Block.Collapsible -> walk(b.children)
                    is Block.Tabs -> b.bodies.forEach { walk(it) }
                    is Block.Bullets -> b.items.forEach { walk(it) }
                    is Block.Table -> b.rows.forEach { r -> r.forEach { take(it.runs) } }
                    else -> Unit
                }
            }
            walk(article.blocks)
            return out.toList()
        }

        private val wikiPage = Regex("""^https?://(?:[\w-]+\.)?(?:scp-wiki\.wikidot\.com|scpwiki\.com|scp-wiki\.net)/(scp-[^/#?]+)""", RegexOption.IGNORE_CASE)
        private fun page(href: String) = wikiPage.find(href)?.groupValues?.get(1)?.lowercase()
    }
}
