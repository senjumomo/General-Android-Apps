package com.blackfile.ui

import coil3.BitmapImage
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.drawscope.translate
import com.blackfile.data.Kind
import coil3.compose.AsyncImage
import com.blackfile.data.Entry
import com.blackfile.data.ObjectClass
import java.text.NumberFormat
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

fun Int.grouped(): String = NumberFormat.getIntegerInstance().format(this)
fun signed(n: Int) = if (n < 0) "−${(-n).grouped()}" else "+${n.grouped()}"
fun files(n: Int) = if (n == 1) "1 file" else "${n.grouped()} files"

val CardShape = RoundedCornerShape(14.dp)

/** How to tell what kind of thing a file is about; the app swaps in one that knows the hand-written briefs. */
val LocalKind = staticCompositionLocalOf<(Entry) -> Kind> { { Kind.of(it.tags) } }

/** The uneven outline of a file, grown from its number, so that no two are quite alike. */
class Outline(link: String) {
    private val rnd = Random(link.hashCode() * 31L + 7)
    private val waves = List(3) { Triple(2 + rnd.nextInt(5), 0.03f + 0.07f * rnd.nextFloat(), rnd.nextFloat() * 2 * PI.toFloat()) }
    private val twist = (rnd.nextFloat() - 0.5f) * 1.8f

    /** One closed ring. Higher [layer]s are turned a little further, so the rings never run parallel. */
    fun ring(centre: Offset, radius: Float, layer: Int, steps: Int = 96) = Path().apply {
        for (s in 0 until steps) {
            val a = 2 * PI.toFloat() * s / steps
            var k = 1f
            for ((n, amp, ph) in waves) k += amp * sin(n * a + ph + twist * layer / 2f)
            val x = centre.x + radius * k * cos(a); val y = centre.y + radius * k * sin(a)
            if (s == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

/**
 * The picture for files that have none: sheets of cut paper in the class colour, each one deeper and brighter than the
 * last, with a symbol for the kind of thing at the bottom. [above] and [below] keep the symbol clear of whatever is laid over it.
 */
@Composable
fun Plate(entry: Entry, modifier: Modifier = Modifier, above: Dp = 0.dp, below: Dp = 0.dp, marked: Boolean = true) {
    val art = symbol(LocalKind.current(entry))
    val color = LocalDark.of(entry.objectClass)
    val deep = lerp(Color(0xFF070808), color, 0.10f)
    // Kept as a texture once drawn, so that scrolling moves it and does not paint it again.
    Box(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; clip = true }.background(deep).drawWithCache {
        val room = (size.height - above.toPx() - below.toPx()).coerceAtLeast(size.height * 0.36f)
        val c = Offset(size.width / 2, above.toPx() + room / 2)
        val side = minOf(size.width * 0.46f, room * 0.6f, 210.dp.toPx())
        val outline = Outline(entry.link)
        // A thumbnail has no room to show more than a few.
        val small = size.maxDimension < 130.dp.toPx()
        val sheets = if (small) 5 else 7
        val core = side * 0.74f
        val reach = maxOf(hypot(size.width, size.height) * 0.62f, core * 1.6f)
        // Widest first. The step between sheets grows outwards, which reads as depth.
        val rings = List(sheets) { n ->
            val t = 1f - n / (sheets - 1f)
            val fill = if (t < 0.02f) lerp(color, Color.White, 0.10f) else lerp(color, deep, (0.16f + 0.84f * t).coerceAtMost(0.95f))
            outline.ring(c, core + (reach - core) * t * (0.55f + 0.45f * t), sheets - n, if (small) 40 else 96) to fill
        }
        val drop = (side * 0.035f).coerceIn(1.5f, 7.dp.toPx())
        onDrawBehind {
            for ((path, fill) in rings) {
                // Each sheet is set a little lower than its shadow, which then shows along the upper edge.
                drawPath(path, lerp(fill, Color.Black, 0.5f))
                translate(0f, drop) { drawPath(path, fill) }
            }
            if (marked) translate(c.x - side / 2, c.y - side / 2) {
                scale(side / SYMBOL, Offset.Zero) { drawPath(art, deep, style = symbolStroke) }
            }
        }
    })
}

/** The file's picture over its plate, so there is always something there while it loads or if it is gone. */
@Composable
fun Cover(entry: Entry, modifier: Modifier = Modifier, above: Dp = 0.dp, below: Dp = 0.dp, hidden: Boolean = false) {
    Box(modifier) {
        // Some pictures are see-through; the symbol steps aside for them, and the paper stays.
        var loaded by remember(entry.cover, hidden) { mutableStateOf(false) }
        // Solid ones cover the plate completely, so once they have faded in it is not drawn at all.
        var solid by remember(entry.cover, hidden) { mutableStateOf(false) }
        var covered by remember(entry.cover, hidden) { mutableStateOf(false) }
        if (solid) LaunchedEffect(Unit) { delay(400); covered = true }
        if (!covered) Plate(entry, Modifier.fillMaxSize(), above, below, marked = !loaded)
        entry.cover?.takeIf { !hidden }?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onSuccess = { loaded = true; solid = (it.result.image as? BitmapImage)?.bitmap?.hasAlpha() == false }) }
    }
}

@Composable
fun ClassPill(c: ObjectClass, modifier: Modifier = Modifier) =
    Text(
        c.label, modifier.clip(RoundedCornerShape(6.dp)).background(LocalDark.of(c)).padding(horizontal = 9.dp, vertical = 3.dp),
        color = Color(0xFF0B0C0C), style = Type.small.copy(fontWeight = FontWeight.SemiBold), maxLines = 1,
    )

@Composable
fun ClassMark(c: ObjectClass, modifier: Modifier = Modifier, color: Color = palette.of(c)) =
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Text(c.label, Modifier.padding(start = 7.dp), color = color, style = Type.small, maxLines = 1)
    }

/** Fades a picture into [floor], so whatever comes under it has no edge to sit against. */
fun fadeTo(floor: Color) = Brush.verticalGradient(0.25f to floor.copy(alpha = 0f), 0.62f to floor.copy(alpha = 0.72f), 0.9f to floor.copy(alpha = 0.97f), 1f to floor)

/** A file's number set as large as the width allows, up to [most]. Long names that are not numbers wrap instead. */
@Composable
fun BigNumber(entry: Entry, most: Dp, modifier: Modifier = Modifier, width: Dp? = null) {
    val numbered = entry.id.startsWith("SCP-")
    val digits = entry.id.removePrefix("SCP-")
    val marked = modifier.clearAndSetSemantics { contentDescription = entry.id }
    // Measuring first costs a second pass, so places that know their width say so.
    if (width != null) Box(marked) { Digits(entry, numbered, digits, most, width) }
    else BoxWithConstraints(marked) { Digits(entry, numbered, digits, most, maxWidth) }
}

@Composable
private fun Digits(entry: Entry, numbered: Boolean, digits: String, most: Dp, width: Dp) {
    run {
        val density = LocalDensity.current
        // Sized in dp: it already fills the line, so a larger text setting has nowhere to take it.
        fun size(d: Dp) = with(density) { d.toSp() }
        if (numbered && digits.length <= 9) {
            // The digits are about half as wide as they are tall, and the prefix takes the room of one more.
            val big = minOf(most, width / (digits.length * 0.5f + 0.42f))
            // Trimmed to the digits themselves, which have no tails, so that the lines around them can sit close.
            Row(Modifier.layout { m, c ->
                val row = m.measure(c)
                val tall = big.toPx() * 0.8f
                val base = row[FirstBaseline]
                layout(row.width, (tall + big.toPx() * 0.1f).toInt()) { row.place(0, (tall - base).toInt()) }
            }) {
                Text("SCP", Modifier.padding(end = big * 0.05f).alignByBaseline(), color = LocalDark.of(entry.objectClass), style = Type.screen.copy(fontSize = size(big * 0.27f), lineHeight = size(big * 0.27f)), maxLines = 1)
                Text(digits, Modifier.alignByBaseline(), color = OnPhoto, style = Type.screen.copy(fontSize = size(big), lineHeight = size(big * 0.9f)), maxLines = 1, softWrap = false)
            }
        } else {
            val big = most * 0.38f
            Text(entry.id, color = OnPhoto, style = Type.screen.copy(fontSize = size(big), lineHeight = size(big)), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun FileCard(entry: Entry, modifier: Modifier = Modifier, width: Dp = 168.dp, height: Dp = 224.dp, read: Boolean = false, onClick: () -> Unit) {
    val floor = lerp(Color(0xFF090A0A), LocalDark.of(entry.objectClass), 0.09f)
    Box(modifier.size(width, height).clip(CardShape).clickable(role = Role.Button, onClick = onClick)) {
        Cover(entry, Modifier.fillMaxSize(), below = 88.dp)
        Box(Modifier.fillMaxSize().background(fadeTo(floor)))
        if (read) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp).clip(CircleShape).background(Color(0xCC090A0A)), Alignment.Center) {
            Glyph(Icons.Check, OnPhoto, size = 16.dp, label = "Read")
        }
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 14.dp, vertical = 13.dp)) {
            BigNumber(entry, 62.dp, width = width - 28.dp)
            if (entry.name.isNotEmpty()) {
                Text(entry.name, Modifier.padding(top = 2.dp), color = OnPhoto.copy(alpha = 0.88f), style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Class colours tuned for dark ground, for use over photographs in either theme. */
val LocalDark = DarkPalette

@Composable
fun FileRow(entry: Entry, modifier: Modifier = Modifier, read: Boolean = false, onClick: () -> Unit) {
    val p = palette
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(entry, Modifier.size(80.dp).clip(CardShape))
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Row {
                Text(entry.id.removePrefix("SCP-"), Modifier.weight(1f, fill = false).alignByBaseline().semantics { contentDescription = entry.id }, color = p.ink, style = Type.rowNumber, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(entry.objectClass.label, Modifier.padding(start = 9.dp).alignByBaseline(), color = p.of(entry.objectClass), style = Type.small.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
            }
            if (entry.name.isNotEmpty()) Text(entry.name, Modifier.padding(top = 2.dp), color = p.ink.copy(alpha = 0.82f), style = Type.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.padding(start = 12.dp), horizontalAlignment = Alignment.End) {
            Text(signed(entry.rating), color = p.dim, style = Type.small)
            if (read) Glyph(Icons.Check, p.of(entry.objectClass), Modifier.padding(top = 4.dp), 16.dp, label = "Read")
        }
    }
}

@Composable
fun Chip(text: String, on: Boolean, modifier: Modifier = Modifier, color: Color = palette.ink, onClick: () -> Unit) {
    val p = palette
    Box(
        modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp))
            .background(if (on) color else Color.Transparent)
            .border(1.dp, if (on || color == p.ink) (if (on) color else p.line) else color.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        Alignment.Center,
    ) { Text(text, color = if (on) p.ground else color, style = Type.small, maxLines = 1) }
}

@Composable
fun ActionButton(text: String, modifier: Modifier = Modifier, quiet: Boolean = false, onClick: () -> Unit) {
    val p = palette
    Box(
        modifier.heightIn(min = 48.dp).clip(CardShape)
            .background(if (quiet) Color.Transparent else p.ink)
            .border(1.dp, if (quiet) p.line else p.ink, CardShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        Alignment.Center,
    ) { Text(text, color = if (quiet) p.ink else p.ground, style = Type.label) }
}

@Composable
fun Section(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 32.dp, bottom = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(title, color = palette.ink, style = Type.section)
        if (action != null) {
            Text(action, Modifier.clip(CardShape).clickable(role = Role.Button, onClick = onAction).padding(12.dp), color = palette.dim, style = Type.small)
        } else Spacer(Modifier.height(40.dp))
    }
}

@Composable
fun Message(title: String, body: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Column(modifier.padding(horizontal = 28.dp, vertical = 40.dp), Arrangement.spacedBy(10.dp)) {
        Text(title, color = palette.ink, style = Type.section)
        Text(body, color = palette.dim, style = Type.label)
        Spacer(Modifier.height(6.dp))
        actions()
    }
}

/** Rings like a plate's with one symbol in the middle, for screens with nothing else to show. */
@Composable
fun Emblem(icon: ImageVector, color: Color, ground: Color, modifier: Modifier = Modifier) =
    Box(modifier.size(160.dp).drawWithCache {
        val outline = Outline(icon.name)
        val centre = Offset(size.width / 2, size.height / 2)
        val rings = (4 downTo 1).map { i -> outline.ring(centre, size.width * (0.14f + 0.08f * i), i) to lerp(ground, color, 0.34f - 0.065f * i) }
        onDrawBehind { for ((path, fill) in rings) drawPath(path, fill) }
    }, Alignment.Center) { Glyph(icon, color, size = 48.dp) }
