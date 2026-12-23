package com.blackfile.data

/** An article as native building blocks, so it can be laid out without a WebView. */
data class Article(
    val blocks: List<Block>,
    /** Author, attribution and image-licence notes from the page. */
    val credits: List<Block>,
    val footnotes: Map<String, List<Run>>,
) {
    val images: List<Block.Image> by lazy { ArrayList<Block.Image>().also { collect(blocks, it) }.distinctBy { it.url } }

    private fun collect(from: List<Block>, into: MutableList<Block.Image>) {
        for (b in from) when (b) {
            is Block.Image -> into += b
            is Block.Quote -> collect(b.children, into)
            is Block.Collapsible -> collect(b.children, into)
            is Block.Tabs -> b.bodies.forEach { collect(it, into) }
            is Block.Bullets -> b.items.forEach { collect(it, into) }
            else -> Unit
        }
    }
}

data class Style(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val strike: Boolean = false,
    val underline: Boolean = false,
    val mono: Boolean = false,
    val sup: Boolean = false,
    val sub: Boolean = false,
    val href: String? = null,
    /** Footnote number this run points at. */
    val note: String? = null,
)

data class Run(val text: String, val style: Style = Style())

fun List<Run>.plain() = joinToString("") { it.text }

enum class Align { Start, Center, End }

sealed interface Block {
    data class Para(val runs: List<Run>, val align: Align = Align.Start) : Block
    data class Heading(val level: Int, val runs: List<Run>, val align: Align = Align.Start) : Block
    data class Image(val url: String, val caption: String) : Block
    data class Quote(val children: List<Block>) : Block
    data class Collapsible(val title: String, val children: List<Block>) : Block
    data class Tabs(val titles: List<String>, val bodies: List<List<Block>>) : Block
    data class Bullets(val ordered: Boolean, val items: List<List<Block>>) : Block
    data class Table(val rows: List<List<Cell>>) : Block
    data class Code(val text: String) : Block
    data class ClassBar(val fields: List<Pair<String, String>>) : Block
    data object Rule : Block
}

data class Cell(val runs: List<Run>, val header: Boolean)

/** One lazily rendered row of an article. */
data class Row(
    val key: String,
    val block: Block,
    /** Nesting from the outside in: true draws a quote bar, false only indents. */
    val rails: List<Boolean>,
    val marker: String? = null,
    val expanded: Boolean = false,
    val tab: Int = 0,
)

/** Flattens nested blocks into rows, leaving out whatever sits in closed collapsibles and unselected tabs. */
fun flatten(blocks: List<Block>, open: Set<String>, tabs: Map<String, Int>): List<Row> {
    val out = ArrayList<Row>()
    fun walk(list: List<Block>, path: String, rails: List<Boolean>, firstMarker: String?) {
        list.forEachIndexed { i, b ->
            val key = "$path$i"
            val marker = if (i == 0) firstMarker else null
            when (b) {
                is Block.Quote -> walk(b.children, "$key.", rails + true, marker)
                is Block.Collapsible -> {
                    val isOpen = key in open
                    out += Row(key, b, rails, marker, expanded = isOpen)
                    if (isOpen) walk(b.children, "$key.", rails + false, null)
                }
                is Block.Tabs -> {
                    val sel = (tabs[key] ?: 0).coerceIn(0, (b.bodies.size - 1).coerceAtLeast(0))
                    out += Row(key, b, rails, marker, tab = sel)
                    b.bodies.getOrNull(sel)?.let { walk(it, "$key.$sel.", rails, null) }
                }
                is Block.Bullets -> b.items.forEachIndexed { n, item ->
                    walk(item, "$key.$n.", rails + false, if (b.ordered) "${n + 1}." else "•")
                }
                else -> out += Row(key, b, rails, marker)
            }
        }
    }
    walk(blocks, "", emptyList(), null)
    return out
}
