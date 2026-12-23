package com.blackfile.ui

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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blackfile.data.Brief
import com.blackfile.data.Entry
import com.blackfile.data.Kind

/** Most numbers are short; a few files go by a long name instead. */
private fun numberStyle(id: String): TextStyle = when {
    id.length <= 8 -> Type.number
    id.length <= 13 -> Type.number.copy(fontSize = 52.sp, lineHeight = 52.sp)
    else -> Type.screen.copy(fontSize = 34.sp, lineHeight = 36.sp)
}

/** Class, number and name over the file's picture. */
@Composable
fun CoverWithTitle(entry: Entry, kind: Kind, modifier: Modifier = Modifier, above: Dp = 0.dp, hidden: Boolean = false, onPicture: (() -> Unit)? = null) {
    val click = if (onPicture != null && entry.cover != null && !hidden) Modifier.clickable(onClickLabel = "View picture", role = Role.Image, onClick = onPicture) else Modifier
    Box(modifier.then(click)) {
        Cover(entry, Modifier.fillMaxSize(), above, below = 128.dp, hidden)
        if (above > 0.dp) Box(Modifier.fillMaxWidth().height(130.dp).background(Brush.verticalGradient(listOf(Color(0xB3080A09), Color.Transparent))))
        Box(Modifier.fillMaxSize().background(photoScrim))
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ClassMark(entry.objectClass, color = LocalDark.of(entry.objectClass))
                if (kind != Kind.Unknown) Text(kind.label, Modifier.padding(start = 16.dp), color = OnPhoto.copy(alpha = 0.8f), style = Type.small, maxLines = 1)
            }
            Text(entry.id, Modifier.padding(top = 5.dp), color = OnPhoto, style = numberStyle(entry.id), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (entry.name.isNotEmpty()) Text(entry.name, Modifier.padding(top = 1.dp), color = OnPhoto, style = Type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(palette.ground).background(palette.of(entry.objectClass)))
    }
}

/**
 * A file at a glance: the picture takes whatever height the words leave free, but never less than [least].
 * [words] goes where the summary would when there is none to show yet.
 */
@Composable
fun CardFace(
    entry: Entry, brief: Brief, height: Dp, modifier: Modifier = Modifier, least: Dp = 200.dp, above: Dp = 0.dp, hidden: Boolean = false,
    onPicture: (() -> Unit)? = null, words: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Layout(
        {
            CoverWithTitle(entry, brief.kind, Modifier, above, hidden, onPicture)
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)) {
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
                Column(Modifier.padding(top = 12.dp)) { brief.lines.forEach { (k, v) -> Line(k, v) } }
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
private fun Line(label: String, value: String) {
    val p = palette
    Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
        Text(label, Modifier.width(112.dp).padding(end = 12.dp).alignByBaseline(), color = p.dim, style = Type.small)
        Text(value, Modifier.weight(1f).alignByBaseline(), color = p.ink, style = Type.label)
    }
}
