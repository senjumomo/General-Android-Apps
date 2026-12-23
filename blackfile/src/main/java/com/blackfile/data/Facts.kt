package com.blackfile.data

/** The parts most files share, lifted out of the article so they can be shown first. */
data class Facts(
    /** Short labelled values from the top of the file, such as an assigned site. */
    val fields: List<Pair<String, String>>,
    val description: List<Run>,
    val containment: List<Run>,
    /** Addenda, logs, interviews and tests: the title and what is under it, in the order they appear. */
    val incidents: List<Block.Collapsible>,
    val minutes: Int,
) {
    val isEmpty get() = description.isEmpty() && containment.isEmpty()

    companion object {
        private val containmentLabel = Regex("""^(special\s+)?containment\s+proc.*|^special\s+containment\b.*""")
        private val descriptionLabel = Regex("""^(scp-\S+\s+)?description\b.*""")
        // Descriptions often define parts as "SCP-0000-1:"; those belong to the description.
        private val partLabel = Regex("""^scp-\S+$""")
        private const val WORDS_PER_MINUTE = 230
        private val incidentTitle = Regex(
            """\b(addend(um|a)|incidents?|interviews?|experiments?|explorations?|test(s|ing)?|logs?|transcripts?|recovery|discovery|history|updates?|recordings?|journals?|diary|letters?|reports?|events?|timeline|mission|expedition)\b""",
            RegexOption.IGNORE_CASE,
        )

        /** A line of text, or a boundary (null) that ends whatever section is being read. */
        private class Line(val runs: List<Run>?, val newParagraph: Boolean)

        fun of(article: Article): Facts {
            val lines = ArrayList<Line>()
            linearize(article.blocks, lines)
            val description = section(lines, descriptionLabel)
            val containment = section(lines, containmentLabel)
            return Facts(fields(lines), description, containment, incidents(article.blocks), minutes(article.blocks))
        }

        private fun linearize(blocks: List<Block>, out: MutableList<Line>) {
            for (b in blocks) when (b) {
                is Block.Para -> split(b.runs).forEachIndexed { i, l -> out += Line(l, i == 0) }
                // A heading is a label on a line of its own.
                is Block.Heading -> out += Line(b.runs.map { it.copy(style = it.style.copy(bold = true)) } + Run(":", Style(bold = true)), true)
                is Block.Bullets -> b.items.forEach { item ->
                    val inner = ArrayList<Line>().also { linearize(item, it) }
                    inner.forEachIndexed { i, l -> out += if (i == 0 && l.runs != null) Line(listOf(Run("• ")) + l.runs, false) else l }
                }
                is Block.Quote -> { out += Line(null, true); linearize(b.children, out); out += Line(null, true) }
                is Block.Collapsible -> { out += Line(null, true); linearize(b.children, out); out += Line(null, true) }
                is Block.Tabs -> b.bodies.forEach { out += Line(null, true); linearize(it, out); out += Line(null, true) }
                is Block.Table, is Block.Code -> out += Line(null, true)
                is Block.Image, is Block.ClassBar, Block.Rule -> Unit
            }
        }

        /** Some articles put several labels in one paragraph, separated by line breaks. */
        private fun split(runs: List<Run>): List<List<Run>> {
            val lines = arrayListOf(ArrayList<Run>())
            for (r in runs) r.text.split('\n').forEachIndexed { i, part ->
                if (i > 0) lines += ArrayList<Run>()
                if (part.isNotEmpty()) lines.last() += r.copy(text = part)
            }
            return lines.filter { l -> l.any { it.text.isNotBlank() } }
        }

        /** Splits "Label: value" where the label is bold; null when the line has no label. */
        private fun label(runs: List<Run>): Pair<String, List<Run>>? {
            val start = runs.dropWhile { it.text.isBlank() }
            val bold = start.takeWhile { it.style.bold || it.text.isBlank() }
            if (bold.isEmpty()) return null
            var rest = start.drop(bold.size)
            var text = bold.plain()
            val colon = text.indexOf(':')
            when {
                colon >= 0 -> {
                    // The bold can run on past the colon; what follows is part of the value.
                    val after = text.substring(colon + 1).trim()
                    text = text.substring(0, colon)
                    if (after.isNotEmpty()) rest = listOf(Run("$after ", Style(bold = true))) + rest
                }
                rest.firstOrNull()?.text?.trimStart()?.startsWith(":") == true ->
                    rest = listOf(rest[0].copy(text = rest[0].text.trimStart().removePrefix(":"))) + rest.drop(1)
                rest.isNotEmpty() && !isSection(text) -> return null // only emphasis
                rest.isEmpty() && text.length > 60 -> return null
            }
            text = text.trim().trim('[', ']', '.', '-', '–', '—').trim()
            if (text.isEmpty() || text.length > 80) return null
            return text to trimStart(rest)
        }

        private fun isSection(label: String) = label.trim().lowercase().let { containmentLabel.matches(it) || descriptionLabel.matches(it) }

        private fun trimStart(runs: List<Run>): List<Run> {
            val r = runs.dropWhile { it.text.isBlank() }
            return if (r.isEmpty()) r else listOf(r[0].copy(text = r[0].text.trimStart(' ', ':', '\u00A0'))) + r.drop(1)
        }

        private fun section(lines: List<Line>, wanted: Regex): List<Run> {
            for (at in lines.indices) {
                val head = lines[at].runs?.let(::label) ?: continue
                if (!wanted.matches(head.first.lowercase())) continue
                val out = ArrayList(head.second)
                for (l in lines.drop(at + 1)) {
                    val runs = l.runs
                    if (runs == null) { if (out.isEmpty()) continue else break }
                    val next = label(runs)
                    if (next != null && !partLabel.matches(next.first.lowercase())) break
                    if (out.isNotEmpty()) out += Run(if (l.newParagraph) "\n\n" else "\n")
                    out += runs
                }
                // A bare label with nothing usable under it: keep looking further down.
                if (out.plain().trim().length >= 20) return out
            }
            return emptyList()
        }

        private fun fields(lines: List<Line>): List<Pair<String, String>> {
            val out = ArrayList<Pair<String, String>>()
            for (l in lines) {
                val (name, value) = l.runs?.let(::label) ?: continue
                if (isSection(name)) break
                val v = value.plain().trim()
                val n = name.lowercase()
                if (n.startsWith("item") || n.matches(partLabel) || name.length > 28 || v.isEmpty() || v.length > 60) continue
                if (out.none { it.first == name }) out += name to v
                if (out.size == 4) break
            }
            // Without a containment or description section, labels at the top could be anything.
            return if (lines.any { l -> l.runs?.let(::label)?.let { isSection(it.first) } == true }) out else emptyList()
        }

        // "Begin log" and "End log" mark a place inside a log; they do not name one.
        private val marker = Regex("""^\W*(begin|end)\b""", RegexOption.IGNORE_CASE)

        /** Closed sections count when their title reads like a log; open ones run until the next label or heading. */
        private fun incidents(blocks: List<Block>): List<Block.Collapsible> {
            val out = ArrayList<Block.Collapsible>()
            fun add(title: String, body: List<Block>) { if (text(body).length >= 40 && !marker.containsMatchIn(title)) out += Block.Collapsible(tidy(title), body) }
            fun walk(list: List<Block>) {
                var i = 0
                while (i < list.size) {
                    val b = list[i]
                    val head = heading(b)
                    if (head != null && incidentTitle.containsMatchIn(head.first) && !marker.containsMatchIn(head.first)) {
                        // The label's own paragraph goes with it, then everything up to the next label.
                        val body = ArrayList<Block>()
                        if (head.second.plain().isNotBlank()) body += Block.Para(head.second)
                        i++
                        while (i < list.size) {
                            val next = heading(list[i])
                            if (next != null && (list[i] is Block.Heading || isSection(next.first) || incidentTitle.containsMatchIn(next.first) && !marker.containsMatchIn(next.first))) break
                            if (list[i] is Block.Collapsible && body.isNotEmpty() && incidentTitle.containsMatchIn((list[i] as Block.Collapsible).title)) break
                            body += list[i++]
                        }
                        add(head.first, body)
                        continue
                    }
                    when (b) {
                        is Block.Collapsible -> if (incidentTitle.containsMatchIn(b.title)) add(b.title, b.children) else walk(b.children)
                        is Block.Tabs -> b.bodies.forEachIndexed { n, body ->
                            val title = b.titles.getOrElse(n) { "" }
                            if (incidentTitle.containsMatchIn(title)) add(title, body) else walk(body)
                        }
                        is Block.Quote -> walk(b.children)
                        else -> Unit
                    }
                    i++
                }
            }
            walk(blocks)
            return out
        }

        /** The label or heading a block opens with, and the rest of that block. */
        private fun heading(b: Block): Pair<String, List<Run>>? = when (b) {
            is Block.Heading -> b.runs.plain().trim().takeIf { it.length in 1..120 }?.let { it to emptyList() }
            is Block.Para -> split(b.runs).firstOrNull()?.let(::label)?.let { (title, rest) ->
                val more = split(b.runs).drop(1).flatMap { listOf(Run("\n")) + it }
                title to if (rest.isEmpty()) more.drop(1) else rest + more
            }
            else -> null
        }

        private val opener = Regex("""^[\s+\-–—>▸▼►\[(]*(?:(?:open|show|view|access|display|click (?:here )?(?:to|for)|reveal|read)\s+(?:the\s+)?)?""", RegexOption.IGNORE_CASE)
        private fun tidy(title: String): String {
            val t = title.replace(opener, "").dropWhile { !it.isLetterOrDigit() && it !in "\"“'(#" }.dropLastWhile { !it.isLetterOrDigit() && it !in "\"”')?!%" }
            return t.ifEmpty { title.trim() }.replaceFirstChar { it.uppercase() }
        }

        private fun text(blocks: List<Block>): String = buildString {
            for (b in blocks) when (b) {
                is Block.Para -> append(b.runs.plain())
                is Block.Heading -> append(b.runs.plain())
                is Block.Quote -> append(text(b.children))
                is Block.Collapsible -> append(text(b.children))
                is Block.Tabs -> b.bodies.forEach { append(text(it)) }
                is Block.Bullets -> b.items.forEach { append(text(it)) }
                is Block.Table -> b.rows.forEach { row -> row.forEach { append(it.runs.plain()) } }
                is Block.Code -> append(b.text)
                else -> Unit
            }
        }

        private fun minutes(blocks: List<Block>): Int {
            var words = 0
            fun count(runs: List<Run>) { words += runs.plain().split(Regex("\\s+")).count { it.isNotEmpty() } }
            fun walk(list: List<Block>) {
                for (b in list) when (b) {
                    is Block.Para -> count(b.runs)
                    is Block.Heading -> count(b.runs)
                    is Block.Quote -> walk(b.children)
                    is Block.Collapsible -> walk(b.children)
                    is Block.Tabs -> b.bodies.forEach { walk(it) }
                    is Block.Bullets -> b.items.forEach { walk(it) }
                    is Block.Table -> b.rows.forEach { r -> r.forEach { count(it.runs) } }
                    else -> Unit
                }
            }
            walk(blocks)
            return ((words + WORDS_PER_MINUTE / 2) / WORDS_PER_MINUTE).coerceAtLeast(1)
        }
    }
}
