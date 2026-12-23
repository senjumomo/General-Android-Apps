package com.blackfile.data

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/** Turns a wiki page's HTML into [Block]s. */
object ArticleParser {
    const val BASE = "https://scp-wiki.wikidot.com/"

    fun parse(html: String): Article {
        val doc = Jsoup.parse(html, BASE)
        val root = doc.selectFirst("#page-content") ?: doc.body()

        root.select("script, style, noscript, form, .page-rate-widget-box, .footer-wikiwalk-nav, .preview, #u-adult-warning, img[src*=avatar.php]").remove() // The app asks about adult files itself.

        // Credits are moved to the end rather than dropped: the licence asks for them to stay with the text.
        val credits = ArrayList<Block>()
        val warnings = ArrayList<Block>()
        for (el in root.select(".content-warning")) {
            if (el.parents().any { it.hasClass("content-warning") }) continue
            warnings += Walker().run(el)
            el.remove()
        }
        for (el in root.select(".info-container, .creditRate, .authorlink-wrapper, .licensebox")) {
            if (el.root() !== doc) continue // already removed along with its parent
            val inner = el.selectFirst(".credit")?.parent() ?: el.selectFirst(".collapsible-block-content")
                ?: el.selectFirst(".authorcontent") ?: el
            credits += Walker().run(inner)
            el.remove()
        }

        val notes = LinkedHashMap<String, List<Run>>()
        for (n in root.select(".footnote-footer")) {
            val number = n.id().removePrefix("footnote-")
            if (number.isEmpty()) continue
            n.selectFirst("a")?.remove()
            val runs = asRuns(Walker().run(n))
            notes[number] = trimLeading(runs, '.', ' ')
        }
        root.select(".footnotes-footer").remove()

        val body = Walker().run(root)
        val all = if (warnings.isEmpty()) body else listOf(Block.Collapsible("Content warning", warnings)) + body
        return Article(all, credits, notes)
    }

    private fun trimLeading(runs: List<Run>, vararg c: Char): List<Run> =
        if (runs.isEmpty()) runs else listOf(runs[0].copy(text = runs[0].text.trimStart(*c))) + runs.drop(1)

    /** Collapses blocks to a single run list, for table cells and footnotes. */
    private fun asRuns(blocks: List<Block>): List<Run> {
        val out = ArrayList<Run>()
        fun add(runs: List<Run>) {
            if (out.isNotEmpty() && runs.isNotEmpty()) out += Run("\n")
            out += runs
        }
        fun walk(list: List<Block>) {
            for (b in list) when (b) {
                is Block.Para -> add(b.runs)
                is Block.Heading -> add(b.runs.map { it.copy(style = it.style.copy(bold = true)) })
                is Block.Quote -> walk(b.children)
                is Block.Collapsible -> walk(b.children)
                is Block.Bullets -> b.items.forEach { item -> add(listOf(Run("• "))); val at = out.size; walk(item); if (out.size > at && out[at].text == "\n") out.removeAt(at) }
                is Block.Tabs -> b.bodies.forEach { walk(it) }
                is Block.Table -> b.rows.forEach { r -> r.forEach { add(it.runs) } }
                is Block.Code -> add(listOf(Run(b.text, Style(mono = true))))
                else -> Unit
            }
        }
        walk(blocks)
        return out
    }

    private class Walker {
        private val out = ArrayList<Block>()
        private var runs = ArrayList<Run>()
        private var align = Align.Start

        fun run(el: Element): List<Block> {
            children(el, Style())
            flush()
            return out
        }

        private fun nested(el: Element) = Walker().also { it.align = align }.run(el)

        private fun children(el: Element, style: Style) = el.childNodes().toList().forEach { node(it, style) }

        private fun node(n: Node, style: Style) {
            when (n) {
                is TextNode -> text(n.wholeText, style)
                is Element -> element(n, style)
            }
        }

        private fun text(raw: String, style: Style) {
            var t = raw.replace(Regex("[ \\t\\r\\n\\u000C]+"), " ")
            val last = runs.lastOrNull()?.text?.lastOrNull()
            if (last == null || last == ' ' || last == '\n') t = t.trimStart(' ')
            if (t.isEmpty()) return
            append(t, style)
        }

        private fun append(t: String, style: Style) {
            val prev = runs.lastOrNull()
            if (prev != null && prev.style == style) runs[runs.size - 1] = prev.copy(text = prev.text + t) else runs += Run(t, style)
        }

        private fun lineBreak() {
            if (runs.isEmpty()) return
            // Three or more breaks in a row are only spacing.
            if (runs.plain().endsWith("\n\n")) return
            append("\n", Style())
        }

        private fun takeRuns(): List<Run> {
            var r: List<Run> = runs
            runs = ArrayList()
            r = r.dropWhile { it.text.isBlank() }.dropLastWhile { it.text.isBlank() }
            if (r.isEmpty()) return r
            r = listOf(r[0].copy(text = r[0].text.trimStart())) + r.drop(1)
            r = r.dropLast(1) + r.last().let { it.copy(text = it.text.trimEnd()) }
            // Unfilled template variables, e.g. "{$custom-2}".
            return if (r.plain().matches(Regex("""(\s*\{\$[^}]*\}\s*)+"""))) emptyList() else r
        }

        private fun flush() {
            val r = takeRuns()
            if (r.isNotEmpty()) out += Block.Para(r, align)
        }

        private inline fun aligned(el: Element, body: () -> Unit) {
            val css = el.attr("style").replace(" ", "").lowercase()
            val before = align
            align = when {
                "text-align:center" in css || el.tagName() == "center" -> Align.Center
                "text-align:right" in css -> Align.End
                "text-align:left" in css || "text-align:justify" in css -> Align.Start
                else -> align
            }
            body()
            align = before
        }

        private fun hidden(el: Element): Boolean {
            val css = el.attr("style").replace(" ", "").lowercase()
            return "display:none" in css
        }

        private fun element(el: Element, style: Style) {
            if (hidden(el)) return
            when (el.tagName()) {
                "br" -> lineBreak()
                "hr" -> { flush(); if (out.lastOrNull() != Block.Rule) out += Block.Rule }
                "strong", "b" -> children(el, style.copy(bold = true))
                "em", "i", "cite" -> children(el, style.copy(italic = true))
                "u", "ins" -> children(el, style.copy(underline = true))
                "s", "del", "strike" -> children(el, style.copy(strike = true))
                "tt", "code", "kbd" -> children(el, style.copy(mono = true))
                "sub" -> children(el, style.copy(sub = true))
                "sup" -> if (el.hasClass("footnoteref")) {
                    val n = el.text().trim()
                    append(n, Style(sup = true, note = n))
                } else children(el, style.copy(sup = true))
                "a" -> children(el, link(el)?.let { style.copy(href = it) } ?: style)
                "span" -> children(el, spanStyle(el, style))
                "img" -> image(el, "")
                "iframe", "object", "embed", "audio", "video", "input", "button", "select", "textarea" -> Unit
                "h1", "h2", "h3", "h4", "h5", "h6" -> {
                    flush()
                    aligned(el) {
                        children(el, Style())
                        val r = takeRuns()
                        if (r.isNotEmpty()) out += Block.Heading(el.tagName()[1].digitToInt(), r, align)
                    }
                }
                "p", "center" -> { flush(); aligned(el) { children(el, style); flush() } }
                "blockquote" -> { flush(); quote(el) }
                "pre" -> { flush(); el.wholeText().trim('\n').let { if (it.isNotBlank()) out += Block.Code(it) } }
                "ul", "ol" -> { flush(); list(el) }
                "table" -> { flush(); table(el) }
                "div", "section", "article", "aside", "figure", "details", "summary", "dl", "dt", "dd" -> { flush(); div(el, style); flush() }
                else -> children(el, style)
            }
        }

        private fun link(el: Element): String? {
            val href = el.attr("href")
            if (href.isEmpty() || href.startsWith("javascript") || href.startsWith("#")) return null
            return el.absUrl("href").ifEmpty { null }
        }

        private fun spanStyle(el: Element, s: Style): Style {
            val css = el.attr("style").replace(" ", "").lowercase()
            if (css.isEmpty()) return s
            return s.copy(
                strike = s.strike || "line-through" in css,
                underline = s.underline || "text-decoration:underline" in css,
                bold = s.bold || "font-weight:bold" in css || "font-weight:700" in css,
                italic = s.italic || "font-style:italic" in css,
            )
        }

        private fun image(el: Element, caption: String) {
            val src = el.absUrl("src").ifEmpty { return }
            val url = ImageUrls.normalize(src)
            if (!ImageUrls.isPicture(url)) return
            flush()
            out += Block.Image(url, caption)
        }

        private fun quote(el: Element) {
            val kids = nested(el)
            if (kids.isNotEmpty()) out += Block.Quote(kids)
        }

        private fun list(el: Element) {
            val items = el.children().filter { !hidden(it) }.map { nested(it) }.filter { it.isNotEmpty() }
            if (items.isNotEmpty()) out += Block.Bullets(el.tagName() == "ol", items)
        }

        private fun table(el: Element) {
            val rows = el.select("tr").filter { it.closest("table") === el }.map { tr ->
                tr.children().filter { it.tagName() == "td" || it.tagName() == "th" }
            }.filter { it.isNotEmpty() }
            val parsed = rows.map { r -> r.map { it to nested(it) } }
            // Tables that hold pictures or whole sections are page layout, so their contents just stack.
            val layout = parsed.any { r -> r.any { (_, b) -> b.any { it is Block.Image || it is Block.Quote || it is Block.Collapsible || it is Block.Tabs || it is Block.Table } } }
            if (layout || rows.all { it.size == 1 }) {
                parsed.forEach { r -> r.forEach { (_, b) -> out += b } }
            } else {
                val t = parsed.map { r -> r.map { (td, b) -> Cell(asRuns(b), td.tagName() == "th") } }.filter { r -> r.any { it.runs.isNotEmpty() } }
                if (t.isNotEmpty()) out += Block.Table(t)
            }
        }

        private fun div(el: Element, style: Style) {
            val cls = el.classNames()
            when {
                "collapsible-block" in cls -> {
                    val title = el.selectFirst(".collapsible-block-folded .collapsible-block-link")?.text().orEmpty()
                        .trim().trimStart('+', '►', '▶', '>', ' ').ifEmpty { "Show more" }
                    val content = el.selectFirst(".collapsible-block-content") ?: return
                    val kids = nested(content)
                    if (kids.isNotEmpty()) out += Block.Collapsible(title, kids)
                }
                "yui-navset" in cls -> {
                    val titles = el.selectFirst(".yui-nav")?.children()?.map { it.text() }.orEmpty()
                    val content = el.selectFirst(".yui-content")
                    val bodies = content?.children()?.map { it.removeAttr("style"); nested(it) }.orEmpty()
                    val n = minOf(titles.size, bodies.size)
                    if (n > 0) out += Block.Tabs(titles.take(n), bodies.take(n))
                }
                "scp-image-block" in cls || el.tagName() == "figure" -> {
                    val caption = el.selectFirst(".scp-image-caption, figcaption")
                    val text = caption?.let { asRuns(Walker().run(it)).plain() }.orEmpty()
                    val imgs = el.select("img")
                    imgs.forEachIndexed { i, img -> image(img, if (i == imgs.size - 1) text else "") }
                    // A caption can hold more than text, and can outlive an image we skipped.
                    if (imgs.isEmpty()) children(el, style)
                }
                "anom-bar-container" in cls -> classBar(el)
                "blockquote" in cls || Regex("""border(-left)?:(?!0|none)""").containsMatchIn(el.attr("style").replace(" ", "")) -> quote(el)
                else -> aligned(el) { children(el, style); flush() }
            }
        }

        private fun classBar(el: Element) {
            fun value(sel: String) = el.selectFirst(sel)?.text()?.trim()
                ?.takeIf { it.isNotEmpty() && it.lowercase() != "none" && "{$" !in it }?.replaceFirstChar { it.uppercase() }
            val fields = listOf(
                "Containment" to value(".contain-class .class-text"),
                "Secondary" to value(".second-class .class-text"),
                "Disruption" to value(".disrupt-class .class-text"),
                "Risk" to value(".risk-class .class-text"),
                "Clearance" to value(".top-right-box .level")?.replace(Regex("(?i)level\\s*"), "Level "),
            ).mapNotNull { (k, v) -> v?.let { k to it } }
            if (fields.isNotEmpty()) out += Block.ClassBar(fields)
        }
    }
}
