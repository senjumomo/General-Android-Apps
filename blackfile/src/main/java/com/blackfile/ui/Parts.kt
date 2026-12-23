package com.blackfile.ui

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.rememberVectorPainter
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

val CardShape = RoundedCornerShape(10.dp)

/** How to tell what kind of thing a file is about; the app swaps in one that knows the hand-written briefs. */
val LocalKind = staticCompositionLocalOf<(Entry) -> Kind> { { Kind.of(it.tags) } }

/**
 * The picture for files that have none: a symbol for the kind of thing it is, with contour lines around it
 * grown from the file number. [above] and [below] keep the symbol clear of whatever is laid over the plate.
 */
@Composable
fun Plate(entry: Entry, modifier: Modifier = Modifier, above: Dp = 0.dp, below: Dp = 0.dp) {
    val art = rememberVectorPainter(symbol(LocalKind.current(entry)))
    val color = palette.of(entry.objectClass)
    val ground = lerp(Color(0xFF0F1211), color, 0.16f)
    val line = if (palette.dark) color else lerp(color, Color.White, 0.45f)
    val tint = ColorFilter.tint(line)
    Box(modifier.clipToBounds().background(ground).drawWithCache {
        val rnd = Random(entry.link.hashCode() * 31L + 7)
        val room = (size.height - above.toPx() - below.toPx()).coerceAtLeast(size.height * 0.3f)
        val c = Offset(size.width / 2, above.toPx() + room / 2)
        val side = minOf(size.width * 0.44f, room * 0.62f, 190.dp.toPx())
        val waves = List(3) { Triple(2 + rnd.nextInt(5), 0.03f + 0.08f * rnd.nextFloat(), rnd.nextFloat() * 2 * PI.toFloat()) }
        val twist = (rnd.nextFloat() - 0.5f) * 1.6f
        val gap = 11.dp.toPx()
        val rings = (hypot(size.width, size.height) / gap).toInt().coerceIn(4, 60)
        val paths = List(rings) { i ->
            val base = side * 0.8f + gap * i
            Path().apply {
                val steps = 72
                for (s in 0..steps) {
                    val a = 2 * PI.toFloat() * s / steps
                    val k = 1 + waves.sumOf { (n, amp, ph) -> (amp * sin(n * a + ph + twist * i / 8f)).toDouble() }.toFloat()
                    val x = c.x + base * k * cos(a); val y = c.y + base * k * sin(a)
                    if (s == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
        }
        onDrawBehind {
            paths.forEachIndexed { i, p -> drawPath(p, line.copy(alpha = if (i % 5 == 0) 0.4f else 0.17f), style = Stroke(1.dp.toPx())) }
            translate(c.x - side / 2, c.y - side / 2) { with(art) { draw(Size(side, side), colorFilter = tint) } }
        }
    })
}

/** The file's picture over its plate, so there is always something there while it loads or if it is gone. */
@Composable
fun Cover(entry: Entry, modifier: Modifier = Modifier, above: Dp = 0.dp, below: Dp = 0.dp, hidden: Boolean = false) {
    Box(modifier) {
        Plate(entry, Modifier.fillMaxSize(), above, below)
        entry.cover?.takeIf { !hidden }?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

@Composable
fun ClassMark(c: ObjectClass, modifier: Modifier = Modifier, color: Color = palette.of(c)) =
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Text(c.label, Modifier.padding(start = 7.dp), color = color, style = Type.small, maxLines = 1)
    }

val photoScrim = Brush.verticalGradient(0f to Color(0x00000000), 0.35f to Color(0x22000000), 1f to Color(0xE6080A09))

@Composable
fun FileCard(entry: Entry, modifier: Modifier = Modifier, width: Dp = 168.dp, height: Dp = 224.dp, onClick: () -> Unit) {
    Box(modifier.size(width, height).clip(CardShape).clickable(role = Role.Button, onClick = onClick)) {
        Cover(entry, Modifier.fillMaxSize(), below = 84.dp)
        Box(Modifier.fillMaxSize().background(photoScrim))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            ClassMark(entry.objectClass, color = LocalDark.of(entry.objectClass))
            Text(entry.id, Modifier.padding(top = 4.dp), color = OnPhoto, style = Type.cardNumber, maxLines = 1)
            if (entry.name.isNotEmpty()) {
                Text(entry.name, color = OnPhoto.copy(alpha = 0.85f), style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Class colours tuned for dark ground, for use over photographs in either theme. */
val LocalDark = Palette(true, Color.Black, Color.Black, Color.Black, Color.White, Color.White)

@Composable
fun FileRow(entry: Entry, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = palette
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(entry, Modifier.size(76.dp).clip(RoundedCornerShape(8.dp)))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(entry.name.ifEmpty { entry.id }, color = p.ink, style = Type.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(entry.id, color = p.dim, style = Type.small, maxLines = 1)
                Spacer(Modifier.width(12.dp))
                ClassMark(entry.objectClass)
            }
        }
        Text(signed(entry.rating), Modifier.padding(start = 10.dp), color = p.dim, style = Type.small)
    }
}

@Composable
fun Chip(text: String, on: Boolean, modifier: Modifier = Modifier, color: Color = palette.ink, onClick: () -> Unit) {
    val p = palette
    Box(
        modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp))
            .background(if (on) color else Color.Transparent)
            .border(1.dp, if (on) color else p.line, RoundedCornerShape(8.dp))
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        Alignment.Center,
    ) { Text(text, color = if (on) p.ground else p.ink, style = Type.small, maxLines = 1) }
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
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 30.dp, bottom = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(title, color = palette.ink, style = Type.section)
        if (action != null) {
            Text(action, Modifier.clip(CardShape).clickable(role = Role.Button, onClick = onAction).padding(12.dp), color = palette.dim, style = Type.small)
        } else Spacer(Modifier.height(42.dp))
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
