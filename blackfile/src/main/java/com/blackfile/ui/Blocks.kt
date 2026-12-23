package com.blackfile.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.blackfile.data.Align
import com.blackfile.data.Block
import com.blackfile.data.Cell
import com.blackfile.data.plain
import com.blackfile.data.Row as ArticleRow
import com.blackfile.data.Run as TextRun

data class Reader(
    val scale: Float,
    val onLink: (String) -> Unit,
    val onNote: (String) -> Unit,
    val onImage: (String) -> Unit,
    val onToggle: (String) -> Unit,
    val onTab: (String, Int) -> Unit,
)

private fun styled(runs: List<TextRun>, reader: Reader, linkLine: Color): AnnotatedString = buildAnnotatedString {
    for (r in runs) {
        val s = r.style
        val lines = listOfNotNull(
            TextDecoration.LineThrough.takeIf { s.strike },
            TextDecoration.Underline.takeIf { s.underline },
        )
        val span = SpanStyle(
            fontWeight = if (s.bold) FontWeight.SemiBold else null,
            fontStyle = if (s.italic) FontStyle.Italic else null,
            fontFamily = if (s.mono) Mono else null,
            textDecoration = if (lines.isEmpty()) null else TextDecoration.combine(lines),
            baselineShift = if (s.sup) BaselineShift.Superscript else if (s.sub) BaselineShift.Subscript else null,
            fontSize = if (s.sup || s.sub) 0.72.em else if (s.mono) 0.93.em else androidx.compose.ui.unit.TextUnit.Unspecified,
        )
        val note = s.note
        val href = s.href
        val link = when {
            note != null -> LinkAnnotation.Clickable("note", TextLinkStyles(SpanStyle(fontWeight = FontWeight.SemiBold, background = linkLine.copy(alpha = 0.35f)))) { reader.onNote(note) }
            href != null -> LinkAnnotation.Clickable("link", TextLinkStyles(SpanStyle(textDecoration = TextDecoration.combine(lines + TextDecoration.Underline)))) { reader.onLink(href) }
            else -> null
        }
        pushStyle(span)
        // Footnote marks get side bearings, so a single digit is still easy to hit.
        val text = if (note != null) "\u2009$note\u2009" else r.text
        if (link != null) { pushLink(link); append(text); pop() } else append(text)
        pop()
    }
}

@Composable
fun RichText(runs: List<TextRun>, reader: Reader, modifier: Modifier = Modifier, style: TextStyle = Type.body, align: Align = Align.Start, maxLines: Int = Int.MAX_VALUE, onCut: ((Boolean) -> Unit)? = null) {
    val p = palette
    val text = remember(runs, p, reader.scale) { styled(runs, reader, p.dim) }
    Text(
        text, modifier.fillMaxWidth(), color = p.ink,
        style = style.copy(fontSize = style.fontSize * reader.scale, lineHeight = style.lineHeight * reader.scale),
        maxLines = maxLines, overflow = TextOverflow.Ellipsis, onTextLayout = { onCut?.invoke(it.hasVisualOverflow) },
        textAlign = when (align) { Align.Start -> TextAlign.Start; Align.Center -> TextAlign.Center; Align.End -> TextAlign.End },
    )
}

/** Draws one row of an article, with the quote bars and indents it sits inside. */
@Composable
fun BlockRow(row: ArticleRow, reader: Reader) {
    val p = palette
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 20.dp)) {
        val deep = row.rails.size > 5
        row.rails.forEachIndexed { i, quote ->
            if (quote) {
                Box(Modifier.fillMaxHeight().width(3.dp).background(p.line))
                Box(Modifier.width(if (deep) 6.dp else 14.dp))
            } else {
                Box(Modifier.width(if (deep) 6.dp else 18.dp), Alignment.TopEnd) {
                    if (i == row.rails.lastIndex && row.marker == "•") Text("•", Modifier.padding(top = 6.dp, end = 7.dp), color = p.dim, style = Type.body)
                }
            }
        }
        if (row.marker != null && row.marker != "•") Text(row.marker, Modifier.padding(top = 6.dp, end = 8.dp), color = p.dim, style = Type.body)
        Box(Modifier.weight(1f)) { BlockBody(row, reader) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlockBody(row: ArticleRow, reader: Reader) {
    val p = palette
    when (val b = row.block) {
        is Block.Para -> RichText(b.runs, reader, Modifier.padding(vertical = 7.dp), align = b.align)
        is Block.Heading -> RichText(b.runs, reader, Modifier.padding(top = 20.dp, bottom = 6.dp), if (b.level <= 2) Type.section.copy(fontSize = 28.sp, lineHeight = 32.sp) else Type.section, b.align)
        is Block.Image -> Picture(b) { reader.onImage(b.url) }
        is Block.Collapsible -> {
            val turn by animateFloatAsState(if (row.expanded) 180f else 0f, label = "chevron")
            Row(
                Modifier.padding(vertical = 5.dp).fillMaxWidth().heightIn(min = 48.dp).clip(CardShape).background(p.raised)
                    .clickable(role = Role.Button, onClickLabel = if (row.expanded) "Close" else "Open") { reader.onToggle(row.key) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(b.title, Modifier.weight(1f), color = p.ink, style = Type.label)
                Glyph(Icons.Down, p.dim, Modifier.padding(start = 10.dp).rotate(turn), 20.dp)
            }
        }
        is Block.Tabs -> Row(Modifier.padding(vertical = 8.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            b.titles.forEachIndexed { i, t -> Chip(t, i == row.tab) { reader.onTab(row.key, i) } }
        }
        is Block.Table -> Table(b.rows, reader)
        is Block.Code -> Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().clip(CardShape).background(p.raised).horizontalScroll(rememberScrollState()).padding(14.dp)) {
            Text(b.text, color = p.ink, style = TextStyle(fontFamily = Mono, fontSize = 13.sp * reader.scale, lineHeight = 19.sp * reader.scale))
        }
        is Block.ClassBar -> FlowRow(
            Modifier.padding(vertical = 10.dp).fillMaxWidth().border(1.dp, p.line, CardShape).padding(16.dp),
            Arrangement.spacedBy(28.dp), Arrangement.spacedBy(12.dp),
        ) {
            b.fields.forEach { (k, v) ->
                Column {
                    Text(k, color = p.dim, style = Type.small)
                    Text(v, color = p.ink, style = Type.section)
                }
            }
        }
        Block.Rule -> Box(Modifier.padding(vertical = 18.dp).fillMaxWidth().height(1.dp).background(p.line))
        is Block.Quote, is Block.Bullets -> Unit // flattened away
    }
}

/** Width over height, kept within shapes that can be laid out. */
fun ratioOf(s: AsyncImagePainter.State.Success): Float =
    (s.result.image.width.toFloat() / s.result.image.height.coerceAtLeast(1)).coerceIn(0.1f, 12f)

@Composable
private fun Picture(image: Block.Image, onClick: () -> Unit) {
    val p = palette
    var failed by remember(image.url) { mutableStateOf(false) }
    var ratio by rememberSaveable(image.url) { mutableStateOf<Float?>(null) }
    Column(Modifier.padding(vertical = 12.dp).fillMaxWidth()) {
        if (failed) {
            Box(Modifier.fillMaxWidth().clip(CardShape).background(p.raised).padding(20.dp)) { Text("This picture is no longer available.", color = p.dim, style = Type.small) }
        } else {
            Box(Modifier.fillMaxWidth(), Alignment.Center) {
                AsyncImage(
                    image.url, image.caption.ifEmpty { "Picture from the file" },
                    Modifier.heightIn(max = 560.dp).then(ratio?.let { Modifier.aspectRatio(it) } ?: Modifier.fillMaxWidth().height(220.dp))
                        // Light backing, because transparent diagrams are drawn in black.
                        .clip(CardShape).background(if (ratio == null) p.raised else OnPhoto)
                        .clickable(role = Role.Image, onClickLabel = "View picture", onClick = onClick),
                    contentScale = ContentScale.Fit,
                    onSuccess = { ratio = ratioOf(it) }, onError = { failed = true },
                )
            }
        }
        if (image.caption.isNotEmpty()) Text(image.caption, Modifier.padding(top = 8.dp), color = p.dim, style = Type.small)
    }
}

@Composable
private fun Table(rows: List<List<Cell>>, reader: Reader) {
    val p = palette
    val columns = rows.maxOf { it.size }
    // Each column is as wide as its longest cell needs, within reason; wide tables scroll sideways.
    val widths = remember(rows) {
        List(columns) { c -> (rows.mapNotNull { it.getOrNull(c) }.maxOfOrNull { cell -> cell.runs.plain().split('\n').maxOf { it.length } } ?: 0).times(8.5f).plus(28f).coerceIn(72f, 240f) }
    }
    Column(Modifier.padding(vertical = 10.dp).horizontalScroll(rememberScrollState()).clip(CardShape).border(1.dp, p.line, CardShape)) {
        rows.forEachIndexed { i, r ->
            if (i > 0) Box(Modifier.width(widths.sum().times(reader.scale).dp).height(1.dp).background(p.line))
            Row {
                r.forEachIndexed { c, cell ->
                    val w = if (r.size == 1) widths.sum() else widths[c]
                    Box(Modifier.width((w * reader.scale).dp).padding(horizontal = 12.dp, vertical = 10.dp)) {
                        RichText(cell.runs, reader, style = if (cell.header) Type.small.copy(fontWeight = FontWeight.SemiBold) else Type.body.copy(fontSize = 14.sp, lineHeight = 21.sp))
                    }
                }
            }
        }
    }
}

@Composable
fun PictureStrip(pictures: List<Block.Image>, onClick: (String) -> Unit) =
    LazyRow(Modifier.padding(bottom = 14.dp), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(pictures, key = { it.url }) { i ->
            AsyncImage(
                i.url, i.caption.ifEmpty { "Picture from the file" },
                Modifier.size(92.dp).clip(CardShape).background(palette.raised).clickable(role = Role.Image, onClickLabel = "View picture") { onClick(i.url) },
                contentScale = ContentScale.Crop,
            )
        }
    }
