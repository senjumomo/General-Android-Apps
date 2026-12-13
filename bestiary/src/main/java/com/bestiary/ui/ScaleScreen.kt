package com.bestiary.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.bestiary.model.Bestiary
import com.bestiary.model.Entity
import com.bestiary.model.Reference
import com.bestiary.model.References
import com.bestiary.render.drawSprite
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.random.Random

private class ScaleItem(val name: String, val diameter: Double, val entity: Entity?, val ref: Reference?) {
    val logD = log10(diameter)
}

private val items: List<ScaleItem> by lazy {
    (Bestiary.all.filter { it.inScale }.map { ScaleItem(it.name, it.diameterM, it, null) } +
        References.ladder.map { ScaleItem(it.name, it.diameterM, null, it) })
        .sortedBy { it.diameter }
}

private const val Z_MIN = -15.6
private const val Z_MAX = 27.3

/** Placement of each item on screen for view scale [z] (log10 of the view's width in metres). */
private class Placed(val item: ScaleItem, val x: Float, val r: Float, val alpha: Float)

private fun layout(z: Double, w: Float, focus: Entity? = null): List<Placed> {
    val out = ArrayList<Placed>(items.size)
    var prevX = -1e9f
    var prevR = 0f
    for (it in items) {
        val r = (it.diameter / 10.0.pow(z)).toFloat() * w / 2
        val logX = w * 0.5f + ((it.logD - z + 0.1) * w * 0.42).toFloat()
        // Things too big to show have faded out; they shouldn't shove their neighbours.
        val rc = minOf(r, 0.62f * w)
        val x = max(logX, prevX + prevR + rc + 0.25f * (prevR + rc))
        val alpha = smooth(0.6f, 3f, r) * (1 - smooth(0.34f * w, 0.62f * w, r))
        out += Placed(it, x, r, alpha)
        prevX = x
        prevR = rc
    }
    // Re-centre: whatever is at the current scale sits near its natural place, even when
    // its neighbours have pushed it along. Interpolated so the view never jumps.
    val target = z - 0.35
    val offsets = out.map { p -> p.x - (w * 0.5f + ((p.item.logD - z + 0.1) * w * 0.42).toFloat()) }
    val i = items.indexOfLast { it.logD <= target }
    val shift = when {
        i < 0 -> offsets.first()
        i >= items.size - 1 -> offsets.last()
        else -> {
            val span = items[i + 1].logD - items[i].logD
            val f = if (span <= 1e-9) 0f else ((target - items[i].logD) / span).toFloat().coerceIn(0f, 1f)
            offsets[i] + (offsets[i + 1] - offsets[i]) * f
        }
    }.let { s ->
        // Near the scale of the thing we came to see, hold that thing in the middle.
        val fi = focus?.let { f -> items.indexOfFirst { it.entity?.id == f.id } } ?: -1
        if (fi < 0) s else {
            val pull = 1f - smooth(0.12f, 0.6f, abs(target - items[fi].logD).toFloat())
            s + (offsets[fi] - s) * pull
        }
    }
    return out.map { Placed(it.item, it.x - shift, it.r, it.alpha) }
}

@Composable
fun ScaleScreen(focus: Entity?, time: () -> Float, onBack: () -> Unit, onOpen: (Entity) -> Unit) {
    val start = focus?.let { log10(it.diameterM) + 0.35 } ?: (log10(1.7) + 0.7)
    val z = remember { Animatable(start.toFloat()) }
    var diving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    val zv = z.value.toDouble()

    // The thing that best fills the view right now.
    val nearest = items.minByOrNull { abs(it.logD - (zv - 0.35)) }!!
    val featured = items.firstOrNull { focus != null && it.entity?.id == focus.id && abs(it.logD - (zv - 0.35)) < 0.15 } ?: nearest

    Box(Modifier.fillMaxSize().background(Void)) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        diving = false
                        scope.launch {
                            z.stop()
                            val next = z.value - log10(zoom) - pan.x / size.width * 2.2f
                            z.snapTo(next.coerceIn(Z_MIN.toFloat(), Z_MAX.toFloat()))
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { tap ->
                        val placed = layout(z.value.toDouble(), size.width.toFloat(), focus)
                        val base = size.height * 0.62f
                        placed.filter { it.alpha > 0.3f && it.item.entity != null }
                            .firstOrNull { p ->
                                val c = Offset(p.x, base - p.r)
                                (tap - c).getDistance() < max(p.r, 24.dp.toPx())
                            }
                            ?.let { onOpen(it.item.entity!!) }
                    }
                }
        ) {
            drawScale(zv, time(), measurer, focus)
        }

        Column(Modifier.statusBarsPadding().padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("WIDTH OF VIEW", style = Type.overline)
                    Text(formatLength(10.0.pow(zv)), style = Type.title)
                }
            }
            Column(Modifier.padding(top = 22.dp, start = 4.dp)) {
                Text(featured.name, style = Type.display.copy(fontSize = Type.title.fontSize * 1.4f, lineHeight = Type.title.lineHeight * 1.3f))
                Text(
                    featured.entity?.let { "${it.kind} · ${formatLength(it.diameterM)} across" }
                        ?: "${formatLength(featured.diameter)} across",
                    style = Type.small.copy(color = featured.entity?.accent ?: Dim),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Pill(if (diving) "Pause" else "Dive outward") {
                if (diving) {
                    diving = false
                    scope.launch { z.stop() }
                } else {
                    diving = true
                    scope.launch {
                        val remaining = Z_MAX - z.value
                        z.animateTo(Z_MAX.toFloat(), tween((remaining * 1400).toInt().coerceAtLeast(400), easing = LinearEasing))
                        diving = false
                    }
                }
            }
            Pill("Back to you") {
                diving = false
                scope.launch { z.animateTo((log10(1.7) + 0.7).toFloat(), tween(1800)) }
            }
        }
    }
}

@Composable
private fun Pill(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .glass(RoundedCornerShape(50), 0.08f)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) { Text(label, style = Type.label) }
}

private val dust: List<Triple<Float, Float, Float>> by lazy {
    val rnd = Random(2)
    List(160) { Triple(rnd.nextFloat(), rnd.nextFloat(), rnd.nextFloat()) }
}

private fun DrawScope.drawScale(z: Double, t: Float, measurer: TextMeasurer, focus: Entity?) {
    val w = size.width
    val h = size.height
    val base = h * 0.62f

    // Drifting dust gives a sense of travel as the scale changes.
    for ((x0, y0, d) in dust) {
        val x = ((x0 - (z * 0.12 * (0.4 + d)).toFloat()) % 1f + 1f) % 1f
        drawCircle(Color.White.copy(alpha = 0.08f + 0.25f * d * d), radius = (0.5f + d) * density * 0.6f, center = Offset(x * w, y0 * h))
    }
    drawLine(
        Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.2f), Color.Transparent)),
        Offset(0f, base + 1), Offset(w, base + 1), 1f,
    )

    val placed = layout(z, w, focus)
    // Large things first, so smaller ones sit in front.
    for (p in placed.sortedByDescending { it.r }) {
        if (p.alpha < 0.01f || p.x - p.r > w || p.x + p.r < 0) continue
        val c = Offset(p.x, base - p.r)
        val e = p.item.entity
        if (e != null) {
            drawSprite(e, c, p.r, t)
        } else {
            drawReference(p.item.ref!!, c, p.r, p.alpha)
        }
    }

    // Labels on two staggered rows, skipped where they would collide.
    val rowRight = floatArrayOf(-1e9f, -1e9f)
    var row = 0
    for (p in placed) {
        if (p.alpha < 0.35f || p.r < 2.5f * density || p.x < 0 || p.x > w) continue
        val name = p.item.name
        val style = Type.small.copy(color = (p.item.entity?.accent ?: Dim).copy(alpha = p.alpha))
        val layout = measurer.measure(name, style)
        val lx = (p.x - layout.size.width / 2f).coerceIn(8 * density, w - layout.size.width - 8 * density)
        val r0 = if (lx > rowRight[row]) row else 1 - row
        if (lx <= rowRight[r0]) continue
        val ly = base + 18 * density + r0 * 26 * density
        drawLine(Color.White.copy(alpha = 0.18f * p.alpha), Offset(p.x, base + 4 * density), Offset(p.x, ly - 3 * density), 1f)
        drawText(layout, topLeft = Offset(lx, ly))
        rowRight[r0] = lx + layout.size.width + 10 * density
        row = 1 - r0
    }

    drawRuler(z, measurer)
}

private fun DrawScope.drawReference(ref: Reference, c: Offset, r: Float, alpha: Float) {
    when (ref.name) {
        "Earth" -> drawCircle(
            Brush.radialGradient(listOf(Color(0xFF9FD3FF), Color(0xFF2B6FB8), Color(0xFF0B2240)), center = c - Offset(r * 0.35f, r * 0.35f), radius = r * 1.5f),
            radius = r, center = c, alpha = alpha,
        )
        "Jupiter" -> drawCircle(
            Brush.verticalGradient(
                listOf(Color(0xFFE8D2B0), Color(0xFFC49A6C), Color(0xFFE9D9BE), Color(0xFFB0805A), Color(0xFFE2C9A4)),
                startY = c.y - r, endY = c.y + r,
            ),
            radius = r, center = c, alpha = alpha,
        )
        "The Sun" -> {
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFFFE9A8).copy(alpha = 0.5f * alpha), Color.Transparent), center = c, radius = r * 2f),
                radius = r * 2f, center = c,
            )
            drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFFFD36B), Color(0xFFFF9A2E)), center = c, radius = r), radius = r, center = c, alpha = alpha)
        }
        "A person" -> {
            val s = r * 2
            val ink = Ink.copy(alpha = 0.85f * alpha)
            drawCircle(ink, radius = s * 0.07f, center = Offset(c.x, c.y - r + s * 0.08f))
            drawLine(ink, Offset(c.x, c.y - r + s * 0.16f), Offset(c.x, c.y + r * 0.2f), s * 0.05f)
            drawLine(ink, Offset(c.x, c.y + r * 0.2f), Offset(c.x - s * 0.12f, c.y + r), s * 0.05f)
            drawLine(ink, Offset(c.x, c.y + r * 0.2f), Offset(c.x + s * 0.12f, c.y + r), s * 0.05f)
            drawLine(ink, Offset(c.x - s * 0.15f, c.y - r * 0.4f), Offset(c.x + s * 0.15f, c.y - r * 0.4f), s * 0.05f)
        }
        else -> drawCircle(
            Ink.copy(alpha = 0.45f * alpha), radius = r, center = c,
            style = Stroke(
                1.dp.toPx(),
                pathEffect = if (ref.isOrbit || ref.diameterM > 1e16) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())) else null,
            ),
        )
    }
}

/** A logarithmic ruler: each tick is ten times the last. */
private fun DrawScope.drawRuler(z: Double, measurer: TextMeasurer) {
    val w = size.width
    val y = size.height * 0.80f
    val perDecade = w * 0.16f
    drawLine(Color.White.copy(alpha = 0.15f), Offset(0f, y), Offset(w, y), 1f)
    val lo = floor(z - 3.5).toInt()
    val hi = ceil(z + 3.5).toInt()
    for (d in lo..hi) {
        val x = w / 2 + ((d - z) * perDecade).toFloat()
        if (x < -40 || x > w + 40) continue
        val fade = 1f - (abs(x - w / 2) / (w / 2)).coerceIn(0f, 1f)
        drawLine(Color.White.copy(alpha = 0.5f * fade), Offset(x, y - 5 * density), Offset(x, y + 5 * density), 1f)
        val label = rulerLabel(d)
        if (label.length <= 6 || d % 3 == 0) {
            val text = measurer.measure(label, Type.small.copy(color = Dim.copy(alpha = fade)))
            drawText(text, topLeft = Offset(x - text.size.width / 2f, y + 10 * density))
        }
    }
    drawCircle(Color(0xFFFFC46B), radius = 3.5f * density, center = Offset(w / 2, y))
}

private fun smooth(e0: Float, e1: Float, x: Float): Float {
    val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

/** Ruler marks: one significant figure, in the friendliest unit. */
private fun rulerLabel(d: Int): String {
    val m = 10.0.pow(d)
    fun one(v: Double): String {
        val mag = 10.0.pow(floor(log10(v)))
        val n = Math.round(v / mag) * mag
        return when {
            n >= 1e9 -> "${(n / 1e9).toLong()} billion"
            n >= 1e6 -> "${(n / 1e6).toLong()} million"
            n >= 1 -> String.format(java.util.Locale.US, "%,d", n.toLong())
            else -> String.format(java.util.Locale.US, "%.1f", n).removeSuffix(".0")
        }
    }
    return when {
        d >= 16 -> "${one(m / 9.4607e15)} ly"
        d >= 11 -> "${one(m / 1.496e11)} AU"
        d >= 3 -> "${one(m / 1e3)} km"
        d >= 0 -> "${one(m)} m"
        d >= -3 -> "${one(m * 1e3)} mm"
        d >= -6 -> "${one(m * 1e6)} µm"
        d >= -9 -> "${one(m * 1e9)} nm"
        d >= -12 -> "${one(m * 1e12)} pm"
        else -> "${one(m * 1e15)} fm"
    }
}
