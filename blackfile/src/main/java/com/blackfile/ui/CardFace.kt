package com.blackfile.ui

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blackfile.data.Brief
import com.blackfile.data.Entry
import com.blackfile.data.Kind

/**
 * Class, number and name over the file's picture, which sinks into [floor].
 * [drift] moves the picture against a swipe, as a share of its width. [foot] goes under the name.
 */
@Composable
fun CoverWithTitle(
    entry: Entry, kind: Kind, modifier: Modifier = Modifier, above: Dp = 0.dp, below: Dp = 190.dp, hidden: Boolean = false, floor: Color = floorOf(entry),
    most: Dp = 128.dp, drift: () -> Float = { 0f }, onPicture: (() -> Unit)? = null, foot: @Composable ColumnScope.() -> Unit = {},
) {
    val click = if (onPicture != null && entry.cover != null && !hidden) Modifier.clickable(onClickLabel = "View picture", role = Role.Image, onClick = onPicture) else Modifier
    Box(modifier.clipToBounds().then(click)) {
        Cover(entry, Modifier.fillMaxSize().graphicsLayer { translationX = drift() * size.width * 0.35f }, above, below, hidden)
        if (above > 0.dp) Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(Color(0x99080A09), Color.Transparent))))
        Box(Modifier.fillMaxSize().background(fadeTo(floor)))
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ClassPill(entry.objectClass)
                if (kind != Kind.Unknown) Text(kind.label, Modifier.padding(start = 10.dp), color = OnPhoto, style = Type.small, maxLines = 1)
            }
            BigNumber(entry, most, Modifier.padding(top = 12.dp, bottom = 6.dp))
            if (entry.name.isNotEmpty()) Text(entry.name, color = OnPhoto, style = Type.title.copy(fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            foot()
        }
    }
}

/** What pictures sink into: the file's own ground in the dark theme, and the same dark one on paper. */
@Composable
fun floorOf(entry: Entry): Color = LocalDark.within(entry.objectClass).ground

/**
 * A file at a glance: the picture takes whatever height the words leave free, but never less than [least].
 * [words] goes where the summary would when there is none to show yet.
 */
@Composable
fun CardFace(
    entry: Entry, brief: Brief, height: Dp, modifier: Modifier = Modifier, least: Dp = 200.dp, above: Dp = 0.dp, hidden: Boolean = false,
    drift: () -> Float = { 0f }, onPicture: (() -> Unit)? = null, words: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Layout(
        {
            CoverWithTitle(entry, brief.kind, Modifier, above, hidden = hidden, most = (height * 0.2f).coerceIn(80.dp, 128.dp), drift = drift, onPicture = onPicture) { Spacer(Modifier.height(if (palette.dark) 0.dp else 16.dp)) }
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = if (palette.dark) 10.dp else 18.dp, bottom = 8.dp)) {
                if (words != null) words()
                else {
                    if (brief.hook.isNotEmpty()) Text(brief.hook, color = palette.ink, style = Type.hook)
                    if (!brief.written && brief.hook.isNotEmpty()) {
                        Text(
                            if (entry.author.isEmpty()) "Opening words of the article" else "Opening words of the article by ${entry.author}",
                            Modifier.padding(top = 6.dp), color = palette.dim, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp)) { brief.lines.forEach { (k, v) -> Line(k, v, palette.of(entry.objectClass)) } }
            }
        },
        modifier,
    ) { (picture, text), c ->
        val t = text.measure(Constraints.fixedWidth(c.maxWidth))
        val p = picture.measure(Constraints.fixed(c.maxWidth, (height.roundToPx() - t.height).coerceAtLeast(least.roundToPx())))
        layout(c.maxWidth, p.height + t.height) { p.place(0, 0); t.place(0, p.height) }
    }
}

@Composable
private fun Line(label: String, value: String, color: Color) =
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.width(112.dp).padding(end = 12.dp).alignByBaseline(), color = color, style = Type.small)
        Text(value, Modifier.weight(1f).alignByBaseline(), color = palette.ink, style = Type.label)
    }
